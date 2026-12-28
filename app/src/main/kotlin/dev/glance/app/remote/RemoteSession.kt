package dev.glance.app.remote

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.LifecycleOwner
import dev.glance.core.DeviceProfile
import dev.glance.data.LocalWake
import dev.glance.protocol.Command
import dev.glance.protocol.Failure
import dev.glance.protocol.Request
import java.net.Inet4Address
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** UI state and authorization are serialized on Main. No remote command enables either capability. */
internal class RemoteSession(
    private val context: Context,
    owner: LifecycleOwner,
    private val scope: CoroutineScope,
) {
    private val manager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))
    private val guard = requireNotNull(context.getSystemService(KeyguardManager::class.java))
    private val store = context.getSharedPreferences("remote_v1", Context.MODE_PRIVATE)
    private val random = SecureRandom()
    private val camera = CameraFrames(context, owner)
    private var grant by mutableStateOf(loadGrant())
    val peer get() = grant?.peer
    private var pairing by mutableStateOf<PairingWindow?>(null)
    val code get() = pairing?.code
    var fingerprint by mutableStateOf("")
        private set
    var address by mutableStateOf<String?>(null)
        private set
    var selected by mutableStateOf<DeviceProfile?>(null)
        private set
    var lens by mutableStateOf<Command?>(null)
        private set
    var minutes by mutableStateOf(0)
        private set
    var enabled by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var active = false
    private var server: RemoteTransport? = null
    private var worker: Job? = null
    private var bound: Inet4Address? = null
    private var wake: LocalWake? = null
    private var nextWake = 0L
    private var nextProbe = 0L
    private var nextFrame = 0L
    private var lastFrame = 0L
    private var viewerUntil = 0L
    @Volatile private var generation = 0L
    @Volatile private var cameraUntil = 0L
    private fun now() = SystemClock.elapsedRealtime()

    private fun loadGrant(): Grant? {
        val ip = store.getString("peer", null) ?: return null
        val wake = store.getString("wake", null) ?: return null
        val camera = store.getString("camera", null) ?: return null
        return Grant(ip, wake, camera)
    }

    fun resume() { active = true }
    fun pause() {
        active = false
        disconnect()
    }

    fun enable(value: Boolean) {
        enabled = value
        failed = false
        if (!value) {
            select(null)
            disconnect()
        }
        tick()
    }

    fun select(profile: DeviceProfile?): Boolean {
        wake = profile?.let { LocalWake.select(context, it) }
        selected = profile?.takeIf { wake != null }
        return selected != null
    }

    fun tick() {
        if (!active || !enabled) return
        val current = if (guard.isDeviceLocked || !guard.isDeviceSecure) null else manager.overlay()
        if (bound != current) {
            if (bound != null) disconnect()
            if (current != null) connect(current)
        }
        if (current == null && (minutes > 0 || pairing != null)) {
            disarm()
            cancelPairing()
        }
        if (pairing?.active(now()) == false) pairing = null
        if (cameraUntil > 0) {
            if (now() >= cameraUntil || !cameraAllowed()) disarm()
            else minutes = ((cameraUntil - now() + 59_999) / 60_000).toInt()
        }
        if (lens != null && (now() - lastFrame >= 5_000 || now() >= viewerUntil)) stop()
    }

    private fun connect(local: Inet4Address) {
        bound = local
        val transport = RemoteTransport()
        server = transport
        worker = scope.launch {
            try {
                val keys = withContext(Dispatchers.IO) { Identity.load() }
                transport.serve(local, keys, {
                    if (server === transport) {
                        address = local.hostAddress
                        fingerprint = keys.fingerprint.take(24).chunked(4).joinToString(" ")
                    }
                }) { ip, request ->
                    if (server !== transport) Reply(error = Failure.DISABLED) else handle(ip, request)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (server === transport) {
                    enable(false)
                    failed = true
                }
            }
        }
    }

    private fun disconnect() {
        cancelPairing()
        disarm()
        bound = null
        address = null
        fingerprint = ""
        val old = server
        server = null
        worker?.cancel()
        worker = null
        if (old != null) scope.launch(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { old.close() }
    }

    fun beginPairing() {
        if (grant == null && guard.isDeviceSecure) pairing = PairingWindow(now(), random)
    }

    fun cancelPairing() { pairing = null }

    fun revoke(): Boolean {
        enable(false)
        grant = null
        return store.edit().clear().commit()
    }

    fun arm(hours: Int) {
        if (hours in setOf(1, 8) && grant != null && cameraAllowed()) {
            cameraUntil = now() + hours * 3_600_000L
            minutes = hours * 60
        }
    }

    fun disarm() {
        cameraUntil = 0
        minutes = 0
        stop()
    }

    private fun stop() {
        generation++
        lens = null
        viewerUntil = 0
        camera.stop()
    }

    private fun cameraAllowed() = guard.isDeviceSecure && !guard.isDeviceLocked &&
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun pair(ip: String, pin: String): Reply {
        if (grant != null || pairing?.consume(pin, now()) != true) return Reply(error = Failure.AUTH)
        cancelPairing()
        fun secret() = ByteArray(32).apply(random::nextBytes).hex()
        val a = secret()
        val b = secret()
        val next = Grant(ip, a.toByteArray().sha256Hex(), b.toByteArray().sha256Hex())
        if (!store.edit().putString("peer", next.peer).putString("wake", next.wakeHash)
                .putString("camera", next.cameraHash).commit()
        ) return Reply(error = Failure.DISABLED)
        grant = next
        val version = generation
        return Reply("$a $b".toByteArray()) { version == generation }
    }

    private suspend fun handle(ip: String, request: Request): Reply {
        if (!active || !enabled || address == null || guard.isDeviceLocked || !guard.isDeviceSecure ||
            manager.overlay() != bound
        ) return Reply(error = Failure.DISABLED)
        if (request.command == Command.PAIR) return pair(ip, request.credential)
        if (grant?.accepts(ip, request) != true) return Reply(error = Failure.AUTH)
        return when (request.command) {
            Command.FRONT, Command.BACK -> capture(request.command)
            Command.STOP -> { stop(); Reply() }
            Command.WAKE, Command.PROBE -> wakeRequest(request.command)
            Command.PAIR -> Reply(error = Failure.AUTH)
        }
    }

    private suspend fun wakeRequest(command: Command): Reply {
        val target = wake ?: return Reply(error = Failure.DISABLED)
        return try {
            if (command == Command.WAKE) {
                if (now() < nextWake) return Reply(error = Failure.RATE)
                nextWake = now() + 15_000
                target.send()
                Reply()
            } else {
                if (now() < nextProbe) return Reply(error = Failure.RATE)
                nextProbe = now() + 1_000
                Reply((if (target.online()) "UP" else "DOWN").toByteArray())
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            if (wake === target) select(null)
            Reply(error = Failure.NETWORK)
        }
    }

    private var capturing = false
    private suspend fun capture(command: Command): Reply {
        if (cameraUntil <= now() || !cameraAllowed()) return Reply(error = Failure.DISABLED)
        if (capturing) return Reply(error = Failure.BUSY)
        if (now() < nextFrame) return Reply(error = Failure.RATE)
        if (lens == null) viewerUntil = now() + 300_000
        if (now() >= viewerUntil) { stop(); return Reply(error = Failure.DISABLED) }
        nextFrame = now() + 120
        lens = command
        lastFrame = now()
        val version = generation
        capturing = true
        return try {
            val result = camera.frame(command == Command.FRONT)
            lastFrame = now()
            if (version != generation || !cameraAllowed() || manager.overlay() != bound) {
                Reply(error = Failure.DISABLED)
            } else {
                Reply(result) { generation == version && cameraUntil > now() }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            stop()
            Reply(error = Failure.CAMERA)
        } finally {
            capturing = false
        }
    }
}
