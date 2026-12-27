package dev.glance.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.glance.core.DeviceProfile
import dev.glance.core.isValid
import dev.glance.core.magicPacket
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** A grant is limited to one literal host on one physical link. Never accept addresses from a peer. */
class LocalWake private constructor(
    private val manager: ConnectivityManager,
    private val network: Network,
    private val source: Inet4Address,
    private val target: Inet4Address,
    private val broadcast: Inet4Address,
    private val profile: DeviceProfile,
) {
    private fun stillLocal() = find(manager, profile)?.let {
        it.network == network && it.source == source && it.broadcast == broadcast
    } == true

    suspend fun send() = runInterruptible(Dispatchers.IO) {
        check(stillLocal())
        val bytes = magicPacket(requireNotNull(profile.mac))
        DatagramSocket(InetSocketAddress(source, 0)).use {
            it.broadcast = true
            val packet = DatagramPacket(bytes, bytes.size, broadcast, 9)
            repeat(3) { _ -> it.send(packet) }
        }
    }

    suspend fun online(): Boolean = runInterruptible(Dispatchers.IO) {
        check(stillLocal())
        try {
            Socket().use {
                it.bind(InetSocketAddress(source, 0))
                it.connect(InetSocketAddress(target, profile.port), 1_800)
            }
            true
        } catch (_: java.io.IOException) {
            false
        }
    }

    companion object {
        fun select(context: Context, profile: DeviceProfile): LocalWake? =
            find(requireNotNull(context.getSystemService(ConnectivityManager::class.java)), profile)

        @Suppress("DEPRECATION")
        private fun find(manager: ConnectivityManager, profile: DeviceProfile): LocalWake? {
            if (!profile.isValid() || profile.mac == null || profile.host.any { it !in "0123456789." }) return null
            val ip = InetAddress.getByName(profile.host) as? Inet4Address ?: return null
            if (!ip.isSiteLocalAddress) return null
            // Respect the active VPN policy. Let the OS route LAN traffic from the physical
            // interface address. Refuse overlapping VPN routes, including full-tunnel VPNs.
            val active = manager.activeNetwork ?: return null
            val vpn = manager.getNetworkCapabilities(active)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ?: return null
            val routes = manager.getLinkProperties(active)?.routes ?: return null
            return manager.allNetworks.mapNotNull { link ->
                if (!vpn && active != link) return@mapNotNull null
                val caps = manager.getNetworkCapabilities(link) ?: return@mapNotNull null
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) ||
                    (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                        !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                ) return@mapNotNull null
                val (source, dest) = manager.getLinkProperties(link)?.linkAddresses.orEmpty().mapNotNull addresses@{ a ->
                    val local = a.address as? Inet4Address ?: return@addresses null
                    if (local == ip) return@addresses null
                    val b = subnetBroadcast(local, a.prefixLength) ?: return@addresses null
                    b.takeIf {
                        b != ip && subnetBroadcast(ip, a.prefixLength) == b &&
                            (profile.broadcast == null || profile.broadcast == b.hostAddress)
                    }?.let { local to it }
                }.distinct().singleOrNull() ?: return@mapNotNull null
                if (vpn && routes.any { it.matches(ip) || it.matches(dest) }) return@mapNotNull null
                LocalWake(manager, link, source, ip, dest, profile)
            }.singleOrNull()
        }
    }
}
