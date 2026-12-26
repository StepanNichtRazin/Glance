package dev.glance.core

private const val ADDRESS_BYTES = 6
private const val REPETITIONS = 16
private const val SYNC_BYTES = 6

private val hardwareAddress = Regex("[0-9a-fA-F]{2}([:-])[0-9a-fA-F]{2}(?:\\1[0-9a-fA-F]{2}){4}")

internal fun String.isUnicastMac(): Boolean =
    hardwareAddress.matches(this) &&
        this[1].digitToInt(16) and 1 == 0 &&
        any { it != '0' && it != ':' && it != '-' }

/** Builds an unencapsulated Wake-on-LAN payload for a nonzero unicast MAC address. */
fun magicPacket(mac: String): ByteArray {
    require(mac.isUnicastMac()) { "Expected a nonzero unicast MAC address" }
    val address = ByteArray(ADDRESS_BYTES) { index ->
        val offset = index * 3
        mac.substring(offset, offset + 2).toInt(16).toByte()
    }
    return ByteArray(SYNC_BYTES + REPETITIONS * ADDRESS_BYTES) { index ->
        if (index < SYNC_BYTES) 0xff.toByte() else address[(index - SYNC_BYTES) % ADDRESS_BYTES]
    }
}
