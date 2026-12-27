package dev.glance.data

import dev.glance.core.DeviceProfile
import dev.glance.core.LoginChange
import dev.glance.core.MetricsAccessException
import dev.glance.core.ProtectedLogin
import dev.glance.core.validLogin
import javax.crypto.KeyGenerator
import okhttp3.Credentials
import org.junit.Assert.*
import org.junit.Test

class MetricsLoginTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val vault = MetricsLogin { key }
    private val profile = DeviceProfile("node", "Example", "node.example", 443, metricsUrl = "https://node.example/metrics")
    private val login = LoginChange.Replace("reader", "fixture-:pass")
    private val saved = profile.copy(protectedLogin = vault.updated(null, profile, login))

    @Test
    fun roundTripAndRandomization() {
        assertEquals(Credentials.basic(login.username, login.password), vault.authorization(saved))
        assertNotEquals(saved.protectedLogin?.encoded, vault.updated(null, profile, login)?.encoded)
        assertFalse(saved.toString().contains(login.password))
        assertFalse(login.toString().contains(login.password))
        assertFalse(validLogin("reader:name", "pass"))
        assertFalse(validLogin("reader", ""))
    }

    @Test
    fun changedTargetCannotReuseLogin() {
        val moved = saved.copy(metricsUrl = "https://node.example/other")
        assertNull(vault.updated(saved, moved, LoginChange.Keep))
        assertNull(vault.updated(saved, profile, LoginChange.Remove))
        assertSame(saved.protectedLogin, vault.updated(saved, profile.copy(name = "Renamed"), LoginChange.Keep))
        assertThrows(MetricsAccessException::class.java) { vault.authorization(moved) }
        assertThrows(MetricsAccessException::class.java) { vault.authorization(saved.copy(id = "other")) }
        assertThrows(MetricsAccessException::class.java) {
            vault.authorization(saved.copy(protectedLogin = ProtectedLogin("broken")))
        }
    }
}
