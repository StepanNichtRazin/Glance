package dev.glance.protocol

const val REMOTE_PORT = 41473
const val MAX_FRAME = 1_048_576
const val MAX_REQUEST_LINE = 70 // Five-letter verb, separator and 64 hexadecimal digits, excluding LF.

enum class Capability { PAIRING, WAKE, CAMERA }

enum class Command(val capability: Capability) {
    PAIR(Capability.PAIRING),
    WAKE(Capability.WAKE),
    PROBE(Capability.WAKE),
    FRONT(Capability.CAMERA),
    BACK(Capability.CAMERA),
    STOP(Capability.CAMERA),
}

enum class Failure { AUTH, BUSY, DISABLED, CAMERA, NETWORK, RATE, REQUEST }

/** Never include credentials in debug output. The transport consumes the terminating LF. */
class Request private constructor(val command: Command, val credential: String) {
    override fun toString() = "Request($command)"

    companion object {
        fun parseLine(line: String): Request? {
            if (line.length !in 13..MAX_REQUEST_LINE) return null
            val split = line.indexOf(' ')
            if (split !in 4..5) return null
            val verb = line.substring(0, split)
            val command = Command.entries.firstOrNull { it.name == verb } ?: return null
            val value = line.substring(split + 1)
            val valid = when (command.capability) {
                Capability.PAIRING -> value.length == 8 && value.all { it in '0'..'9' }
                else -> value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }
            }
            return if (valid) Request(command, value) else null
        }
    }
}

/** Shared IPv4 address space. A platform adapter must also verify VPN transport and peer identity. */
fun isOverlayAddress(address: ByteArray): Boolean =
    address.size == 4 && address[0].toInt() == 100 && (address[1].toInt() and 0xc0) == 0x40

fun responseHeader(size: Int, failure: Failure? = null): ByteArray {
    require(size in 0..MAX_FRAME)
    return (if (failure == null) "OK $size\n" else "ERR ${failure.name}\n").encodeToByteArray()
}
