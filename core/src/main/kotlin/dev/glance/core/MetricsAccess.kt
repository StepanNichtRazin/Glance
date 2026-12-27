package dev.glance.core

/** Opaque encrypted data. No cleartext credentials travel with profile state. */
class ProtectedLogin(val encoded: String)

sealed interface LoginChange {
    data object Keep : LoginChange
    data object Remove : LoginChange
    class Replace(val username: String, val password: String) : LoginChange {
        init {
            require(validLogin(username, password))
        }
    }
}

fun validLogin(username: String, password: String): Boolean =
    username.isNotBlank() && ':' !in username && !username.any(Char::isISOControl) &&
        password.isNotEmpty() && !password.any(Char::isISOControl)

enum class MetricsIssue { SIGN_IN, FORBIDDEN, KEY_UNAVAILABLE }

class MetricsAccessException(val issue: MetricsIssue) : Exception(issue.name)
