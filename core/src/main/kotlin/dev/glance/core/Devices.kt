package dev.glance.core

import kotlinx.coroutines.flow.Flow

/** The TCP probe uses [host] and [port]. Wake-on-LAN is optional and uses [mac]. */
data class DeviceProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val mac: String? = null,
    val broadcast: String? = null,
    val metricsUrl: String? = null,
    val protectedLogin: ProtectedLogin? = null,
)

data class DeviceHealth(
    val batteryPercent: Int?,
    val charging: Boolean?,
    val batteryTempC: Double?,
    val memoryAvailableBytes: Long,
    val memoryTotalBytes: Long,
    val storageFreeBytes: Long,
    val storageTotalBytes: Long,
    val externallyPowered: Boolean,
)

data class Metrics(
    val cpuPercent: Double?,
    val memoryPercent: Double?,
    val temperatureC: Double?,
    val sampledAtEpochMs: Long,
    val diskPercent: Double? = null,
    val swapPercent: Double? = null,
    val batteryPercent: Double? = null,
    val rxBytesPerSec: Double? = null,
    val txBytesPerSec: Double? = null,
    val load1: Double? = null,
    val uptimeSeconds: Double? = null,
    val gpuTemperatureC: Double? = null,
    val nvme0TemperatureC: Double? = null,
    val nvme1TemperatureC: Double? = null,
)

interface ProfileStore {
    val profiles: Flow<List<DeviceProfile>>

    suspend fun upsert(profile: DeviceProfile, login: LoginChange = LoginChange.Keep)

    suspend fun remove(id: String)
}

interface DeviceMonitor {
    val health: Flow<DeviceHealth>

    /** Returns the elapsed time in milliseconds for a TCP connection attempt that succeeded. */
    suspend fun probe(profile: DeviceProfile): Result<Long>

    suspend fun metrics(profile: DeviceProfile): Result<Metrics>

    /** Success confirms packet transmission only. Use [probe] to check reachability later. */
    suspend fun wake(profile: DeviceProfile): Result<Unit>
}
