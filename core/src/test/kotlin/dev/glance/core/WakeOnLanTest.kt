package dev.glance.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WakeOnLanTest {
    @Test
    fun createsSixSyncBytesAndSixteenAddressCopies() {
        val packet = magicPacket("02:00:5E:10:Fe:80")
        assertEquals(102, packet.size)
        assertArrayEquals(ByteArray(6) { -1 }, packet.copyOfRange(0, 6))

        val address = byteArrayOf(2, 0, 94, 16, -2, -128)
        repeat(16) {
            val offset = 6 + it * 6
            assertArrayEquals(address, packet.copyOfRange(offset, offset + 6))
        }
    }

    @Test
    fun acceptsConsistentHyphenAndColonSeparators() {
        assertArrayEquals(
            magicPacket("02-00-5e-10-fe-80"),
            magicPacket("02:00:5E:10:FE:80"),
        )
    }

    @Test
    fun rejectsZeroBroadcastMulticastAndMalformedAddresses() {
        for (mac in listOf(
            "00:00:00:00:00:00", "ff:ff:ff:ff:ff:ff", "01:00:5e:10:00:01",
            "02:00-5E:10:00:01", "02:00:5E:10:00", "02:00:5G:10:00:01", "02005E100001",
        )) {
            assertThrows(IllegalArgumentException::class.java) { magicPacket(mac) }
        }
    }
}
