package dev.glance.data

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import dev.glance.core.Metrics

internal fun parseMetrics(content: String, nowMs: Long): Metrics {
    val fields = mutableSetOf<String>()
    var sampledAt: Long? = null
    var cpu: Double? = null
    var memory: Double? = null
    var temperature: Double? = null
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
                "cpuPercent" -> cpu = reader.measurement(0.0..100.0)
                "memoryPercent" -> memory = reader.measurement(0.0..100.0)
                "temperatureC" -> temperature = reader.measurement(-273.15..1_000.0)
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        require(reader.peek() == JsonToken.END_DOCUMENT)
    }
    val timestamp = requireNotNull(sampledAt)
    require(timestamp > 0 && timestamp <= nowMs + 300_000L)
    require(cpu != null || memory != null || temperature != null)
    return Metrics(cpu, memory, temperature, timestamp)
}

private fun JsonReader.measurement(range: ClosedFloatingPointRange<Double>): Double? {
    if (peek() == JsonToken.NULL) {
        nextNull()
        return null
    }
    require(peek() == JsonToken.NUMBER)
    return nextDouble().also { require(it in range) }
}
