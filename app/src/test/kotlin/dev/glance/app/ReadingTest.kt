package dev.glance.app

import dev.glance.core.Metrics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTest {
    @Test
    fun repeatedSamplesBecomeStaleWhenTheSourceStopsUpdating() {
        val fixed = Metrics(8.0, null, null, sampledAtEpochMs = 5_000)
        assertFalse(Reading(fixed, 305_000).isStale())
        assertTrue(Reading(fixed, 305_001).isStale())
    }

    @Test
    fun failedRequestsDoNotMasqueradeAsOldSamples() {
        assertFalse(Reading<Metrics>(null, 999_999).isStale())
    }
}
