package dev.glance.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.URL

internal const val MAX_METRICS_BYTES = 64 * 1024

internal fun metricsEndpoint(raw: String): URL {
    val endpoint = URI(raw)
    require(endpoint.scheme.equals("https", ignoreCase = true) && !endpoint.host.isNullOrBlank())
    require(endpoint.rawUserInfo == null && endpoint.rawQuery == null && endpoint.rawFragment == null)
    require(endpoint.port == -1 || endpoint.port in 1..65535)
    return endpoint.toURL()
}

internal fun InputStream.readBounded(limit: Int = MAX_METRICS_BYTES): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(4096)
    while (true) {
        val count = read(buffer, 0, minOf(buffer.size, limit - output.size() + 1))
        if (count < 0) return output.toByteArray()
        if (output.size() + count > limit) throw IOException("Metrics response exceeds size limit")
        output.write(buffer, 0, count)
    }
}

internal fun subnetBroadcast(address: Inet4Address, prefix: Int): Inet4Address? {
    if (prefix !in 1..30 || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isMulticastAddress || address.isAnyLocalAddress
    ) return null
    val bytes = address.address
    for (index in bytes.indices) {
        val hostBits = ((index + 1) * 8 - prefix).coerceIn(0, 8)
        bytes[index] = (bytes[index].toInt() or ((1 shl hostBits) - 1)).toByte()
    }
    return InetAddress.getByAddress(bytes) as Inet4Address
}
