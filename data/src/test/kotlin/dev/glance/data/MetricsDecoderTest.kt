package dev.glance.data

import dev.glance.core.Metrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MetricsDecoderTest {
    @Test
    fun acceptsPartialSnapshotsAndIgnoresExtensions() {
        val json = """{"sampledAtEpochMs":1000,"memoryPercent":40.5,"cpuPercent":null,"extra":{"a":1}}"""
        assertEquals(Metrics(null, 40.5, null, 1000), parseMetrics(json, 1000))
    }

    @Test
    fun extendedFieldsAreOptionalAndValidateUnits() {
        val payload = """{"sampledAtEpochMs":1,"rxBytesPerSec":55.5,"uptimeSeconds":120,"load1":0.2,"batteryPercent":null}"""
        val result = parseMetrics(payload, 1)
        assertEquals(55.5, result.rxBytesPerSec)
        assertEquals(120.0, result.uptimeSeconds)
        assertEquals(0.2, result.load1)
        assertEquals(null, result.batteryPercent)
        assertThrows(Exception::class.java) { parseMetrics(payload.replace("55.5", "-1"), 1) }
    }

    @Test
    fun rejectsMissingOrMisleadingTime() {
        for (timestamp in listOf("0", "-1", "300002", "0.5", "null", "\"1\"")) {
            assertThrows(Exception::class.java) {
                parseMetrics("""{"sampledAtEpochMs":$timestamp,"cpuPercent":0}""", 1)
            }
        }
        assertThrows(Exception::class.java) { parseMetrics("""{"cpuPercent":1}""", 1) }
    }

    @Test
    fun rejectsInvalidReadingsAndAmbiguousPayloads() {
        listOf(
            """"cpuPercent":101""",
            """"memoryPercent":-1""",
            """"temperatureC":-274""",
            """"cpuPercent":"20"""",
            """"cpuPercent":null""",
            """"cpuPercent":50,"cpuPercent":5""",
            """"cpuPercent":5} {""",
        ).forEach { fields ->
            assertThrows(Exception::class.java) { parseMetrics("""{"sampledAtEpochMs":1,$fields}""", 1) }
        }
    }
}
