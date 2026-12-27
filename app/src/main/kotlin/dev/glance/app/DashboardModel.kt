package dev.glance.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.glance.core.DeviceMonitor
import dev.glance.core.DeviceProfile
import dev.glance.core.LoginChange
import dev.glance.core.Metrics
import dev.glance.core.MetricsAccessException
import dev.glance.core.MetricsIssue
import dev.glance.core.ProfileStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

data class Reading<T>(
    val value: T?,
    val checkedAtEpochMs: Long,
    val issue: MetricsIssue? = null,
)

internal fun Reading<Metrics>.isStale(): Boolean =
    value != null && checkedAtEpochMs - value.sampledAtEpochMs > 300_000L

class DashboardModel(
    private val store: ProfileStore,
    private val monitor: DeviceMonitor,
) : ViewModel() {
    val profiles = store.profiles.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val health = monitor.health.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    suspend fun save(profile: DeviceProfile, login: LoginChange) = store.upsert(profile, login)
    suspend fun remove(profile: DeviceProfile) = store.remove(profile.id)
    suspend fun wake(profile: DeviceProfile) = monitor.wake(profile).isSuccess

    fun latency(profile: DeviceProfile) = poll { monitor.probe(profile) }

    fun measurements(profile: DeviceProfile): Flow<Reading<Metrics>> = poll { monitor.metrics(profile) }

    private fun <T> poll(request: suspend () -> Result<T>) = flow {
        while (true) {
            val result = request()
            val issue = (result.exceptionOrNull() as? MetricsAccessException)?.issue
            emit(Reading(result.getOrNull(), System.currentTimeMillis(), issue))
            if (issue == MetricsIssue.SIGN_IN || issue == MetricsIssue.KEY_UNAVAILABLE) break
            delay(20_000)
        }
    }
}
