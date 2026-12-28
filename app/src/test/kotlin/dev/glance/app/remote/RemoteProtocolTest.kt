package dev.glance.app.remote

import dev.glance.protocol.Command
import dev.glance.protocol.Request
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.security.SecureRandom
import org.junit.Assert.*
import org.junit.Test

class RemoteProtocolTest {
    @Test fun strictFraming() {
        val secret = "1".repeat(64)
        val good = "FRONT $secret\n".byteInputStream().request()!!
        assertEquals(Command.FRONT, good.command)
        for (invalid in listOf("PAIR 123\n", "BACK $secret", "WAKE $secret 1\n",
            "STOP  $secret\n", "RUN $secret\n", "PAIR 12345678\r\n", "Z".repeat(5000))) {
            assertNull(invalid.byteInputStream().request())
        }
    }

    @Test fun separatesRightsAndVerifiesPeer() {
        val ip = "100.78.1.1"
        val wake = "a".repeat(64)
        val camera = "b".repeat(64)
        val grant = Grant(ip, wake.toByteArray().sha256Hex(), camera.toByteArray().sha256Hex())
        for (op in Command.entries) {
            fun request(secret: String) = requireNotNull(Request.parseLine(
                "$op " + if (op == Command.PAIR) "00000000" else secret,
            ))
            assertEquals(op in listOf(Command.WAKE, Command.PROBE), grant.accepts(ip, request(wake)))
            assertEquals(op in listOf(Command.STOP, Command.FRONT, Command.BACK), grant.accepts(ip, request(camera)))
            assertFalse(grant.accepts("100.78.1.2", request(camera)))
        }
    }

    @Test fun oneUseTimeLimitAndAttemptLimit() {
        val window = PairingWindow(10, SecureRandom())
        assertTrue(window.consume(window.code, 11))
        assertFalse(window.consume(window.code, 12))
        val expired = PairingWindow(0, SecureRandom())
        assertFalse(expired.consume(expired.code, 120_000))
        val locked = PairingWindow(0, SecureRandom())
        repeat(5) { assertFalse(locked.consume("bad", 10)) }
        assertFalse(locked.consume(locked.code, 11))
    }

    @Test fun overlayOnly() {
        listOf("100.64.0.1", "100.127.255.254").forEach { assertTrue(InetAddress.getByName(it).isOverlay()) }
        listOf("100.63.255.255", "100.128.0.1", "127.0.0.1", "192.168.10.2", "::1").forEach {
            assertFalse(InetAddress.getByName(it).isOverlay())
        }
    }

    @Test fun cancellationSuppressesPendingFrame() {
        val dest = ByteArrayOutputStream()
        Reply("private".toByteArray()) { false }.write(dest)
        assertEquals("ERR DISABLED\n", dest.toString("UTF-8"))
    }
}
