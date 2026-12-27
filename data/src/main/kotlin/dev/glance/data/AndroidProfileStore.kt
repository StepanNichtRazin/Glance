package dev.glance.data

import android.content.Context
import dev.glance.core.DeviceProfile
import dev.glance.core.LoginChange
import dev.glance.core.ProfileStore
import dev.glance.core.ProtectedLogin
import dev.glance.core.isValid
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Share a single store across the application to serialize read-modify-write operations. */
class AndroidProfileStore(context: Context) : ProfileStore {
    private val app = context.applicationContext
    private val preferences by lazy { app.getSharedPreferences("device_profiles", Context.MODE_PRIVATE) }
    private val loginVault = MetricsLogin()
    private val lock = Mutex()
    private val state = MutableStateFlow<List<DeviceProfile>?>(null)
    private var invalidStorage = false

    override val profiles: Flow<List<DeviceProfile>> = flow {
        withContext(Dispatchers.IO) { lock.withLock { load() } }
        emitAll(state.filterNotNull())
    }

    override suspend fun upsert(profile: DeviceProfile, login: LoginChange) {
        require(profile.isValid())
        update { devices ->
            val index = devices.indexOfFirst { it.id == profile.id }
            val stored = profile.copy(protectedLogin = loginVault.updated(devices.getOrNull(index), profile, login))
            if (index < 0) devices + stored else devices.toMutableList().apply { set(index, stored) }
        }
    }

    override suspend fun remove(id: String) {
        update { devices -> devices.filterNot { it.id == id } }
    }

    private suspend fun update(transform: (List<DeviceProfile>) -> List<DeviceProfile>) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                val current = load()
                if (invalidStorage) throw IOException("Profile data is unreadable")
                val next = transform(current)
                if (current == next) return@withLock
                val array = JSONArray()
                next.forEach { array.put(it.toJson()) }
                if (!preferences.edit().putString(KEY, array.toString()).commit()) {
                    throw IOException("Could not save profiles")
                }
                state.value = next
            }
        }
    }

    private fun load(): List<DeviceProfile> {
        state.value?.let { return it }
        val loaded = try {
            val array = JSONArray(preferences.getString(KEY, null) ?: "[]")
            List(array.length()) { index -> array.getJSONObject(index).toProfile() }
        } catch (_: JSONException) {
            invalidStorage = true
            emptyList()
        }
        if (loaded.any { !it.isValid() } || loaded.distinctBy { it.id }.size != loaded.size) {
            invalidStorage = true
        }
        return loaded.filter { it.isValid() }.distinctBy { it.id }.also { state.value = it }
    }

    private companion object {
        const val KEY = "profiles.v1"
    }
}

private fun DeviceProfile.toJson() = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("host", host)
    .put("port", port)
    .put("mac", mac)
    .put("broadcast", broadcast)
    .put("metricsUrl", metricsUrl)
    .put("loginV1", protectedLogin?.encoded)

private fun JSONObject.toProfile() = DeviceProfile(
    id = getString("id"),
    name = getString("name"),
    host = getString("host"),
    port = getInt("port"),
    mac = opt("mac") as? String,
    broadcast = opt("broadcast") as? String,
    metricsUrl = opt("metricsUrl") as? String,
    protectedLogin = (opt("loginV1") as? String)?.let(::ProtectedLogin),
)
