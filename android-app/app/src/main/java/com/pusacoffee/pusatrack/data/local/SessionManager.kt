package com.pusacoffee.pusatrack.data.local

import android.content.Context
import android.content.SharedPreferences
import com.pusacoffee.pusatrack.data.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-scoped in-memory session manager.
 *
 * Active login state, active user data, and active auth token live strictly in memory so that
 * swiping the app away from Recent Apps (or OS process termination) requires a fresh login,
 * while briefly minimizing the app keeps the session alive as long as the process remains running.
 *
 * Only [getLastUsername] is persisted in lightweight SharedPreferences as a non-sensitive UX
 * convenience to pre-fill the username field on LoginFragment (never password, token, or login state).
 */
class SessionManager(context: Context) {

    private val appContext = context.applicationContext

    private val uiPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
    }

    var pendingOpenNotifications: Boolean
        get() = Companion.pendingOpenNotifications
        set(value) {
            Companion.pendingOpenNotifications = value
        }

    fun consumePendingOpenNotifications(): Boolean =
        Companion.consumePendingOpenNotifications()

    fun saveSession(user: User, token: String? = null) {
        saveInMemorySession(user, token)
        val normalizedUsername = user.username.trim()
        if (normalizedUsername.isNotEmpty()) {
            uiPrefs.edit().putString(KEY_LAST_USERNAME, normalizedUsername).apply()
        }
    }

    fun isLoggedIn(): Boolean = Companion.isLoggedIn()

    fun getUserId(): Int = _currentUser.value?.userId ?: -1

    fun getUsername(): String? = _currentUser.value?.username

    fun getFullName(): String? = _currentUser.value?.fullName

    fun getAuthToken(): String? = _authToken.value

    fun getUser(): User? = if (isLoggedIn()) _currentUser.value else null

    fun getLastUsername(): String? =
        uiPrefs.getString(KEY_LAST_USERNAME, null)?.trim()?.takeIf { it.isNotEmpty() }

    fun clearSession() {
        // Clears all active in-memory session data while intentionally preserving lastUsername.
        clearInMemorySession()
    }

    companion object {
        private const val UI_PREFS_NAME = "pusatrack_ui_prefs"
        private const val KEY_LAST_USERNAME = "last_username"

        private val _currentUser = MutableStateFlow<User?>(null)
        val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

        private val _authToken = MutableStateFlow<String?>(null)
        val authToken: StateFlow<String?> = _authToken.asStateFlow()

        @Volatile
        var pendingOpenNotifications: Boolean = false

        fun saveInMemorySession(user: User, token: String? = null) {
            val previousUserId = _currentUser.value?.userId
            _currentUser.value = user
            when {
                token != null -> _authToken.value = token
                previousUserId != user.userId -> _authToken.value = null
            }
        }

        fun isLoggedIn(): Boolean {
            val user = _currentUser.value ?: return false
            return user.isActive && user.username.isNotBlank()
        }

        fun getActiveUser(): User? = if (isLoggedIn()) _currentUser.value else null

        fun getActiveToken(): String? = if (isLoggedIn()) _authToken.value else null

        fun consumePendingOpenNotifications(): Boolean {
            if (!pendingOpenNotifications) return false
            pendingOpenNotifications = false
            return true
        }

        fun clearInMemorySession() {
            _currentUser.value = null
            _authToken.value = null
        }

        fun resetForTesting() {
            clearInMemorySession()
            pendingOpenNotifications = false
        }
    }
}
