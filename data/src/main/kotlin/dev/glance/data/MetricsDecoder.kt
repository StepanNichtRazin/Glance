package dev.glance.data

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import dev.glance.core.Metrics

internal fun parseMetrics(content: String, nowMs: Long): Metrics {
    val fields = mutableSetOf<String>()
    var sampledAt: Long? = null
    val values = mutableMapOf<String, Double?>()
    JsonReader(content.reader()).use { reader ->
        reader.strictness = Strictness.STRICT
        reader.beginObject()
        while (reader.hasNext()) {
            val name = reader.nextName()
            require(fields.add(name)) { "Duplicate metric" }
            when (name) {
                "sampledAtEpochMs" -> {
                    require(reader.peek() == JsonToken.NUMBER)
                    sampledAt = reader.nextString().toLong()
                }
                "cpuPercent", "memoryPercent", "batteryPercent", "diskPercent", "swapPercent" ->
                    values[name] = reader.measurement(0.0..100.0)
                "temperatureC", "gpuTemperatureC", "nvme0TemperatureC", "nvme1TemperatureC" ->
                    values[name] = reader.measurement(-273.15..1_000.0)
                "load1", "uptimeSeconds", "rxBytesPerSec", "txBytesPerSec" ->
                    values[name] = reader.measurement(0.0..Long.MAX_VALUE.toDouble())
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        require(reader.peek() == JsonToken.END_DOCUMENT)
    }
    val timestamp = requireNotNull(sampledAt)
    require(timestamp > 0 && timestamp <= nowMs + 300_000L)
    require(values.values.any { it != null })
    return Metrics(
        sampledAtEpochMs = timestamp,
        cpuPercent = values["cpuPercent"],
        memoryPercent = values["memoryPercent"],
        temperatureC = values["temperatureC"],
        diskPercent = values["diskPercent"],
        swapPercent = values["swapPercent"],
        batteryPercent = values["batteryPercent"],
        rxBytesPerSec = values["rxBytesPerSec"],
        txBytesPerSec = values["txBytesPerSec"],
        load1 = values["load1"],
        uptimeSeconds = values["uptimeSeconds"],
        gpuTemperatureC = values["gpuTemperatureC"],
        nvme0TemperatureC = values["nvme0TemperatureC"],
        nvme1TemperatureC = values["nvme1TemperatureC"],
    )
}

private fun JsonReader.measurement(range: ClosedFloatingPointRange<Double>): Double? {
    if (peek() == JsonToken.NULL) {
        nextNull()
        return null
    }
    require(peek() == JsonToken.NUMBER)
    return nextDouble().also { require(it in range) }
}
