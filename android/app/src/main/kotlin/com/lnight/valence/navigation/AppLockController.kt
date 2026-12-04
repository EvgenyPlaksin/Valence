package com.lnight.valence.navigation

import com.lnight.valence.core.model.AppPreferences
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@ActivityRetainedScoped
class AppLockController
    @Inject
    constructor(
        private val clock: ElapsedRealtimeClock,
    ) {
        private val mutableState = MutableStateFlow(AppLockUiState())
        val state = mutableState.asStateFlow()

        private var hasPreferences = false
        private var appLockEnabled = false
        private var timeoutMinutes = 0
        private var backgroundAtMillis: Long? = null
        private var authenticationInProgress = false

        fun onPreferencesChanged(preferences: AppPreferences) {
            val wasEnabled = appLockEnabled
            appLockEnabled = preferences.appLockEnabled
            timeoutMinutes = preferences.appLockTimeoutMinutes
            val current = mutableState.value
            if (!hasPreferences) {
                hasPreferences = true
                mutableState.value =
                    AppLockUiState(
                        isInitialized = true,
                        isLocked = preferences.appLockEnabled,
                    )
                return
            }
            if (!appLockEnabled) {
                backgroundAtMillis = null
                authenticationInProgress = false
                mutableState.value = current.copy(isLocked = false, error = null)
            } else if (!wasEnabled && appLockEnabled) {
                backgroundAtMillis = null
                mutableState.value = current.copy(error = null)
            }
        }

        fun onProcessStopped() {
            if (appLockEnabled && !authenticationInProgress && !mutableState.value.isLocked) {
                backgroundAtMillis = clock.nowMillis()
            }
        }

        fun onProcessStarted(authenticationAvailable: Boolean) {
            if (appLockEnabled && !authenticationInProgress) {
                if (!authenticationAvailable) {
                    backgroundAtMillis = null
                    setLocked(AppLockError.AuthenticationUnavailable)
                } else {
                    val backgroundAt = backgroundAtMillis
                    if (backgroundAt != null) {
                        backgroundAtMillis = null
                        val elapsed = (clock.nowMillis() - backgroundAt).coerceAtLeast(0L)
                        val timeoutMillis = timeoutMinutes.toLong() * MINUTE_MILLIS
                        if (timeoutMillis == 0L || elapsed >= timeoutMillis) {
                            setLocked(null)
                        }
                    }
                }
            }
        }

        fun onAuthenticationStarted() {
            if (!appLockEnabled) return
            authenticationInProgress = true
            mutableState.value = mutableState.value.copy(error = null)
        }

        fun onAuthenticationSucceeded() {
            authenticationInProgress = false
            backgroundAtMillis = null
            if (appLockEnabled) {
                mutableState.value = mutableState.value.copy(isLocked = false, error = null)
            }
        }

        fun onAuthenticationFailed(error: AppLockError) {
            authenticationInProgress = false
            if (appLockEnabled) setLocked(error)
        }

        fun onAuthenticationAttemptFailed() {
            if (appLockEnabled) {
                mutableState.value =
                    mutableState.value.copy(error = AppLockError.AuthenticationFailed)
            }
        }

        fun onSecuritySettingsUnavailable() {
            mutableState.value =
                mutableState.value.copy(error = AppLockError.SecuritySettingsUnavailable)
        }

        private fun setLocked(error: AppLockError?) {
            mutableState.value = mutableState.value.copy(isLocked = true, error = error)
        }

        private companion object {
            const val MINUTE_MILLIS = 60_000L
        }
    }

data class AppLockUiState(
    val isInitialized: Boolean = false,
    val isLocked: Boolean = false,
    val error: AppLockError? = null,
)

enum class AppLockError {
    AuthenticationCancelled,
    AuthenticationFailed,
    AuthenticationUnavailable,
    SecuritySettingsUnavailable,
}
