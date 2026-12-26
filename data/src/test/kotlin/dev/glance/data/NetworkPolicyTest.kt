package dev.glance.data

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class NetworkPolicyTest {
    private fun ipv4(address: String) = InetAddress.getByName(address) as Inet4Address

    @Test
    fun broadcastRespectsNonOctetPrefixes() {
        val local = ipv4("192.0.2.149")
        assertEquals("192.0.2.255", subnetBroadcast(local, 24)?.hostAddress)
        assertEquals("192.0.2.159", subnetBroadcast(local, 27)?.hostAddress)
        assertEquals("192.0.2.151", subnetBroadcast(local, 30)?.hostAddress)
        assertEquals("192.0.2.149", local.hostAddress)
    }

    @Test
    fun excludesLoopbackAndNetworksWithoutDirectedBroadcast() {
        assertNull(subnetBroadcast(ipv4("127.0.0.1"), 8))
        for (prefix in listOf(-1, 0, 31, 32, 33)) {
            assertNull(subnetBroadcast(ipv4("192.0.2.1"), prefix))
        }
    }

    @Test
    fun acceptsExactLimitAndRejectsOversizeStream() {
        val body = ByteArray(MAX_METRICS_BYTES) { it.toByte() }
        assertArrayEquals(body, body.inputStream().readBounded())
        assertThrows(IOException::class.java) {
            (body + 1.toByte()).inputStream().readBounded()
        }
    }

    @Test
    fun metricsEndpointsExcludeCredentialsAndCleartext() {
        val endpoint = "https://metrics.example.org:8443/v1/metrics"
        assertEquals(endpoint, metricsEndpoint(endpoint).toExternalForm())
        for (invalid in listOf(
            "http://example.org",
            "https://user@example.org",
            "https://example.org/?key=value",
            "https://example.org/#token",
            "https://example.org:65536",
        )) {
            assertThrows(IllegalArgumentException::class.java) { metricsEndpoint(invalid) }
        }
    }
}
