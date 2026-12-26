package dev.glance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceProfileTest {
    private val profile = DeviceProfile("device-id", "Node", "node.example", 443)
    private val wakeProfile = profile.copy(mac = "02:00:5E:10:00:01")

    @Test
    fun acceptsProbeOnlyAndFullyConfiguredProfiles() {
        assertTrue(profile.isValid())
        assertTrue(wakeProfile.isValid())
        assertTrue(
            wakeProfile.copy(
                broadcast = "192.0.2.255",
                metricsUrl = "https://metrics.example:8443/v1/health",
            ).isValid(),
        )
    }

    @Test
    fun rejectsMissingIdentity() {
        assertFalse(profile.copy(id = "  ").isValid())
    }

    @Test
    fun reportsAllInvalidFieldsTogether() {
        val invalid = DeviceProfile(
            id = "test",
            name = "\t",
            host = "bad host",
            port = 0,
            mac = "00:00:00:00:00:00",
            broadcast = "invalid",
            metricsUrl = "http://metrics.example",
        )
        assertEquals(Field.entries.toSet(), invalid.invalidFields())
    }

    @Test
    fun acceptsHostNamesAndCanonicalIpv4Literals() {
        for (host in listOf("node", "n-1.example.", "lab.local", "192.0.2.42")) {
            assertTrue(host, profile.copy(host = host).isValid())
        }
    }

    @Test
    fun rejectsAmbiguousAddressesAndMalformedLabels() {
        for (host in listOf(
            "", "127.1", "192.0.02.1", "192.0.2.256", "192..2.2", "0",
            "node:443", "https://node.example", "a..b", "-node", "node-", "a".repeat(64),
        )) {
            assertEquals(host, setOf(Field.HOST), profile.copy(host = host).invalidFields())
        }
    }

    @Test
    fun checksPortBounds() {
        assertTrue(profile.copy(port = 1).isValid())
        assertTrue(profile.copy(port = 65535).isValid())
        assertFalse(profile.copy(port = -1).isValid())
        assertFalse(profile.copy(port = 65536).isValid())
    }

    @Test
    fun broadcastRequiresAMacAndLiteralIpv4() {
        assertEquals(setOf(Field.BROADCAST), profile.copy(broadcast = "192.0.2.255").invalidFields())
        for (address in listOf("node", "192.0.2.999", "192.0.02.255", "192.0.2.255:9")) {
            assertEquals(address, setOf(Field.BROADCAST), wakeProfile.copy(broadcast = address).invalidFields())
        }
    }

    @Test
    fun rejectsInvalidOrCredentialBearingMetricsEndpoints() {
        for (url in listOf(
            "http://node.example", "https:node", "https:///v1", "not a URL",
            "https://node.example:", "https://node.example:0", "https://node.example:65536",
            "https://user@node.example", "https://node.example/?key=value", "https://node.example/#section",
        )) {
            assertEquals(url, setOf(Field.METRICS_URL), profile.copy(metricsUrl = url).invalidFields())
        }
    }
}
