package dev.glance.app.remote

import dev.glance.protocol.Capability
import dev.glance.protocol.Failure
import dev.glance.protocol.MAX_REQUEST_LINE
import dev.glance.protocol.Request
import dev.glance.protocol.isOverlayAddress
import dev.glance.protocol.responseHeader
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.security.MessageDigest
import java.security.SecureRandom

internal fun InetAddress.isOverlay(): Boolean = this is Inet4Address && isOverlayAddress(address)

internal fun ByteArray.sha256Hex(): String = MessageDigest.getInstance("SHA-256").digest(this).hex()
internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

internal fun InputStream.request(): Request? {
    val line = StringBuilder()
    while (line.length <= MAX_REQUEST_LINE) {
        val c = read()
        if (c == 10) return Request.parseLine(line.toString())
        if (c !in 32..126) return null
        line.append(c.toChar())
    }
    return null
}

internal class Reply(
    val bytes: ByteArray = byteArrayOf(),
    val error: Failure? = null,
    val valid: () -> Boolean = { true },
) {
    fun write(out: OutputStream) {
        val problem = if (valid()) error else Failure.DISABLED
        out.write(responseHeader(bytes.size, problem))
        if (problem == null && bytes.isNotEmpty() && valid()) out.write(bytes)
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
        val expected = when (request.command.capability) {
            Capability.WAKE -> wakeHash
            Capability.CAMERA -> cameraHash
            Capability.PAIRING -> return false
        }
        return MessageDigest.isEqual(
            request.credential.toByteArray().sha256Hex().toByteArray(), expected.toByteArray(),
        )
    }
}
