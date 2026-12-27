package dev.glance.app.remote

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import dev.glance.core.DeviceProfile
import dev.glance.data.LocalWake
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

class VirtualWakeTest {
    @Test fun mockLocalNetwork() {
        assumeTrue(Build.HARDWARE.startsWith("ranchu") &&
            InstrumentationRegistry.getArguments().getString("virtualWake") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val profile = DeviceProfile("test", "Fixture", "10.0.2.2", 47484, "02:00:00:01:02:03")
        val wake = requireNotNull(LocalWake.select(context, profile))
        runBlocking { wake.send() }
    }
}
