package dev.glance.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteProtocolTest {
    private val token = "0123456789abcdef".repeat(4)

    @Test fun everyCommandHasOneScopeAndNoCredentialInLogs() {
        for (command in Command.entries) {
            val expected = when (command) {
                Command.PAIR -> Capability.PAIRING
                Command.WAKE, Command.PROBE -> Capability.WAKE
                Command.FRONT, Command.BACK, Command.STOP -> Capability.CAMERA
            }
            val secret = if (command == Command.PAIR) "00123456" else token
            val request = assertNotNull(Request.parseLine("${command.name} $secret"))
            assertEquals(command, request.command)
            assertEquals(expected, request.command.capability)
            assertEquals(secret, request.credential)
            assertFalse(request.toString().contains(secret))
        }
    }

    @Test fun rejectsExtraArgumentsUnicodeAndWrongCredentials() {
        for (line in listOf(
            "PAIR 0000000", "PAIR １２３４５６７８", "PAIR $token", "PROBE 12345678",
            "WAKE  $token", "BACK $token\r", "STOP $token\n", "BACK ${token.uppercase()}",
            "FRONT ${token.take(63)}", "WAKE $token machine", "SHELL $token", "Z".repeat(1024),
        )) assertNull(Request.parseLine(line))
    }

    @Test fun responseFramingIsBounded() {
        assertEquals("OK 0\n", responseHeader(0).decodeToString())
        assertEquals("OK 1048576\n", responseHeader(MAX_FRAME).decodeToString())
        assertEquals("ERR AUTH\n", responseHeader(0, Failure.AUTH).decodeToString())
        assertFailsWith<IllegalArgumentException> { responseHeader(MAX_FRAME + 1) }
        assertFailsWith<IllegalArgumentException> { responseHeader(-1) }
    }

    @Test fun acceptsOnlySharedIpv4Space() {
        for (second in 0..255) {
            assertEquals(second in 64..127, isOverlayAddress(byteArrayOf(100, second.toByte(), 0, 1)))
        }
        assertFalse(isOverlayAddress(byteArrayOf(101, 64, 0, 1)))
        assertFalse(isOverlayAddress(ByteArray(16)))
        assertTrue(isOverlayAddress(byteArrayOf(100, 127, -1, -1)))
    }
}
