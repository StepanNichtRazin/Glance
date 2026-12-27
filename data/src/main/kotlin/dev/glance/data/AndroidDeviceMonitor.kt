package dev.glance.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.StatFs
import android.os.SystemClock
import dev.glance.core.DeviceHealth
import dev.glance.core.DeviceMonitor
import dev.glance.core.DeviceProfile
import dev.glance.core.Metrics
import dev.glance.core.MetricsAccessException
import dev.glance.core.MetricsIssue
import dev.glance.core.isValid
import dev.glance.core.magicPacket
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request

class AndroidDeviceMonitor(context: Context) : DeviceMonitor {
    private val app = context.applicationContext
    private val activity = requireNotNull(app.getSystemService(ActivityManager::class.java))
    private val connectivity = requireNotNull(app.getSystemService(ConnectivityManager::class.java))

    private val loginVault = MetricsLogin()
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    }

    override val health: Flow<DeviceHealth> = flow {
        while (true) {
            emit(readHealth())
            delay(10_000L)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private fun readHealth(): DeviceHealth {
        val battery = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 0) ?: 0
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val memory = ActivityManager.MemoryInfo().also { activity.getMemoryInfo(it) }
        val disk = StatFs(app.filesDir.absolutePath)
        return DeviceHealth(
            batteryPercent = if (scale > 0 && level in 0..scale) level * 100 / scale else null,
            charging = when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL -> true
                BatteryManager.BATTERY_STATUS_DISCHARGING, BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false
                else -> null
            },
            batteryTempC = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                ?.takeUnless { it == Int.MIN_VALUE }?.div(10.0),
            memoryAvailableBytes = memory.availMem,
            memoryTotalBytes = memory.totalMem,
            storageFreeBytes = disk.availableBytes,
            storageTotalBytes = disk.totalBytes,
            externallyPowered = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
        )
    }

    override suspend fun probe(profile: DeviceProfile): Result<Long> = onNetwork {
        require(profile.isValid())
        val target = InetSocketAddress(profile.host, profile.port)
        val start = SystemClock.elapsedRealtime()
        Socket().use { it.connect(target, CONNECT_TIMEOUT_MS) }
        SystemClock.elapsedRealtime() - start
    }

    override suspend fun metrics(profile: DeviceProfile): Result<Metrics> = onNetwork {
        require(profile.isValid())
        val endpoint = metricsEndpoint(requireNotNull(profile.metricsUrl))
        val request = Request.Builder().url(endpoint).header("Accept", "application/json").apply {
            loginVault.authorization(profile)?.let { header("Authorization", it) }
        }.build()
        http.newCall(request).execute().use { response ->
            if (response.code == 401) throw MetricsAccessException(MetricsIssue.SIGN_IN)
            if (response.code == 403) throw MetricsAccessException(MetricsIssue.FORBIDDEN)
            if (response.code != 200) throw IOException("Metrics endpoint returned status ${response.code}")
            val body = response.body ?: throw IOException("Missing response body")
            if (body.contentLength() > MAX_METRICS_BYTES) {
                throw IOException("Metrics response exceeds size limit")
            }
            val content = body.byteStream().readBounded().decodeToString(throwOnInvalidSequence = true)
            parseMetrics(content, System.currentTimeMillis())
        }
    }

    override suspend fun wake(profile: DeviceProfile): Result<Unit> {
        val current = connectivity.activeNetwork
        if (current != null && connectivity.getNetworkCapabilities(current)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        ) {
            return try {
                val local = LocalWake.select(app, profile) ?: throw IOException("No matching local link")
                local.send()
                Result.success(Unit)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                Result.failure(error)
            }
        }
        return wakeWithoutVpn(profile)
    }

    private suspend fun wakeWithoutVpn(profile: DeviceProfile): Result<Unit> = onNetwork {
        require(profile.isValid())
        val payload = magicPacket(requireNotNull(profile.mac))
        val network = connectivity.activeNetwork ?: throw IOException("No active network")
        val capabilities = connectivity.getNetworkCapabilities(network)
            ?: throw IOException("Network unavailable")
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) ||
            (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        ) throw IOException("Wake requires a local Wi-Fi or Ethernet network")

        val target = connectivity.getLinkProperties(network)?.linkAddresses.orEmpty()
            .mapNotNull { link ->
                val address = link.address as? Inet4Address ?: return@mapNotNull null
                subnetBroadcast(address, link.prefixLength)
            }
            .distinct()
            .singleOrNull { profile.broadcast == null || profile.broadcast == it.hostAddress }
            ?: throw IOException("No matching local broadcast address")

        DatagramSocket().use { socket ->
            network.bindSocket(socket)
            socket.broadcast = true
            val packet = DatagramPacket(payload, payload.size, target, 9)
            repeat(3) { socket.send(packet) }
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 3_000
    }
}

private suspend fun <T> onNetwork(operation: () -> T): Result<T> = try {
    Result.success(runInterruptible(Dispatchers.IO, operation))
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Result.failure(error)
}
