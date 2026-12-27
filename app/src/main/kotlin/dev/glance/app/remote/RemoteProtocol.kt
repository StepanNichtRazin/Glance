package dev.glance.app.remote

import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.security.MessageDigest
import java.security.SecureRandom

internal const val REMOTE_PORT = 41473
internal const val MAX_FRAME = 1_048_576
internal enum class Command { PAIR, WAKE, PROBE, FRONT, BACK, STOP }
internal class Request(val command: Command, val credential: String)

internal fun InetAddress.isOverlay(): Boolean = this is Inet4Address &&
    address[0].toInt() == 100 && (address[1].toInt() and 0xc0) == 0x40

internal fun ByteArray.sha256Hex(): String = MessageDigest.getInstance("SHA-256").digest(this).hex()
internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

internal fun InputStream.request(): Request? {
    val line = StringBuilder()
    while (line.length <= 70) {
        val c = read()
        if (c == 10) {
            val (verb, secret) = line.split(' ', limit = 2).takeIf { it.size == 2 } ?: return null
            val cmd = Command.entries.find { it.name == verb } ?: return null
            val format = if (cmd == Command.PAIR) "[0-9]{8}" else "[0-9a-f]{64}"
            return if (secret.matches(Regex(format))) Request(cmd, secret) else null
        }
        if (c !in 32..126) return null
        line.append(c.toChar())
    }
    return null
}

internal class Reply(
    val bytes: ByteArray = byteArrayOf(),
    val error: String? = null,
    val valid: () -> Boolean = { true },
) {
    fun write(out: OutputStream) {
        require(bytes.size <= MAX_FRAME)
        val problem = if (valid()) error else "DISABLED"
        if (problem != null) {
            out.write("ERR $problem\n".toByteArray())
        } else {
            out.write("OK ${bytes.size}\n".toByteArray())
            if (bytes.isNotEmpty() && valid()) out.write(bytes)
        }
        out.flush()
    }
}

internal class PairingWindow(private val start: Long, random: SecureRandom) {
    val code = random.nextInt(100_000_000).toString().padStart(8, '0')
    private var remaining = 5

    fun active(now: Long) = remaining > 0 && now - start in 0L until 120_000L

    fun consume(input: String, now: Long): Boolean {
        if (!active(now)) return false
        remaining--
        if (!MessageDigest.isEqual(input.toByteArray(), code.toByteArray())) return false
        remaining = 0
        return true
    }
}

internal class Grant(val peer: String, val wakeHash: String, val cameraHash: String) {
    fun accepts(address: String, request: Request): Boolean {
        if (address != peer) return false
        val expected = when (request.command) {
            Command.WAKE, Command.PROBE -> wakeHash
            Command.FRONT, Command.BACK, Command.STOP -> cameraHash
            Command.PAIR -> return false
        }
        return MessageDigest.isEqual(
            request.credential.toByteArray().sha256Hex().toByteArray(), expected.toByteArray(),
        )
    }
}
