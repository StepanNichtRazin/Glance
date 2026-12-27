package dev.glance.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.glance.core.DeviceProfile
import dev.glance.core.LoginChange
import dev.glance.core.MetricsAccessException
import dev.glance.core.MetricsIssue
import dev.glance.core.ProtectedLogin
import java.io.IOException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import okhttp3.Credentials

private object AndroidKeys {
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "glance.metrics.v1"

    @Synchronized
    fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
            .apply { init(spec) }.generateKey()
    }
}

internal class MetricsLogin(private val key: (Boolean) -> SecretKey = AndroidKeys::key) {
    fun updated(previous: DeviceProfile?, next: DeviceProfile, change: LoginChange): ProtectedLogin? {
        if (next.metricsUrl == null) return null
        return when (change) {
            LoginChange.Remove -> null
            LoginChange.Keep -> previous?.takeIf {
                it.id == next.id && it.metricsUrl == next.metricsUrl
            }?.protectedLogin
            is LoginChange.Replace -> try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key(true))
                cipher.updateAAD(binding(next))
                check(cipher.iv.size == IV_BYTES)
                val header = Credentials.basic(change.username, change.password, Charsets.UTF_8)
                val encrypted = cipher.doFinal(header.toByteArray())
                ProtectedLogin(Base64.getEncoder().encodeToString(cipher.iv + encrypted))
            } catch (error: Exception) {
                throw IOException("Credential encryption failed", error)
            }
        }
    }

    fun authorization(profile: DeviceProfile): String? {
        val login = profile.protectedLogin ?: return null
        return try {
            val payload = Base64.getDecoder().decode(login.encoded)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, payload, 0, IV_BYTES))
            cipher.updateAAD(binding(profile))
            cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES).decodeToString()
        } catch (_: Exception) {
            throw MetricsAccessException(MetricsIssue.KEY_UNAVAILABLE)
        }
    }

    private fun binding(profile: DeviceProfile) =
        "${profile.id.length}:${profile.id}${requireNotNull(profile.metricsUrl)}".toByteArray()

    private companion object {
        const val IV_BYTES = 12
    }
}
