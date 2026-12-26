package dev.glance.core

import java.net.URI
import java.net.URISyntaxException

enum class Field {
    NAME,
    HOST,
    PORT,
    MAC,
    BROADCAST,
    METRICS_URL,
}

fun DeviceProfile.isValid(): Boolean = id.isNotBlank() && invalidFields().isEmpty()

/** Validates editable fields without resolving hosts or opening connections. */
fun DeviceProfile.invalidFields(): Set<Field> = buildSet {
    if (name.isBlank() || name.any(Char::isISOControl)) add(Field.NAME)
    if (!host.isHost()) add(Field.HOST)
    if (port !in 1..65535) add(Field.PORT)
    if (mac != null && !mac.isUnicastMac()) add(Field.MAC)
    if (broadcast != null && (mac == null || !broadcast.isIpv4())) add(Field.BROADCAST)
    if (metricsUrl != null && !metricsUrl.isMetricsEndpoint()) add(Field.METRICS_URL)
}

private val hostLabel = Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")

private fun String.isHost(): Boolean {
    if (length !in 1..253) return false
    if (all { it in '0'..'9' || it == '.' }) return isIpv4()
    return removeSuffix(".").split('.').all(hostLabel::matches)
}

private fun String.isIpv4(): Boolean {
    if (length !in 7..15) return false
    val octets = split('.')
    return octets.size == 4 && octets.all { octet ->
        octet.length in 1..3 &&
            (octet.length == 1 || octet.first() != '0') &&
            octet.all { it in '0'..'9' } &&
            octet.toInt() <= 255
    }
}

private fun String.isMetricsEndpoint(): Boolean {
    val uri = try {
        URI(this)
    } catch (_: URISyntaxException) {
        return false
    }
    return uri.scheme.equals("https", ignoreCase = true) &&
        uri.host?.isHost() == true &&
        uri.rawUserInfo == null &&
        uri.rawQuery == null &&
        uri.rawFragment == null &&
        !uri.rawAuthority.endsWith(':') &&
        (uri.port == -1 || uri.port in 1..65535)
}
