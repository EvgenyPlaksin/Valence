package com.lnight.valence.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.BuildConfig
import com.lnight.valence.R
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.ThemeMode
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState

@Composable
fun ValenceRoot(
    authSessionObserver: AuthSessionObserver,
    preferencesRepository: PreferencesRepository,
    activity: ComponentActivity,
) {
    val authState by authSessionObserver.state.collectAsStateWithLifecycle()
    val preferences by preferencesRepository.observe().collectAsStateWithLifecycle(AppPreferences())
    val darkTheme =
        when (preferences.themeMode) {
            ThemeMode.System -> androidx.compose.foundation.isSystemInDarkTheme()
            ThemeMode.Dark -> true
            ThemeMode.Light -> false
        }
    val accent =
        if (preferences.dynamicColor) {
            null
        } else {
            preferences.accentKey.toValenceAccent()
        }
    ValenceTheme(
        darkTheme = darkTheme,
        dynamicColor = preferences.dynamicColor,
        accent = accent,
    ) {
        when (authState) {
            AuthState.Loading -> {
                LoadingSurface()
            }

            AuthState.SignedOut,
            AuthState.RegistrationPending,
            is AuthState.SignedIn,
            -> {
                AppLockGate(
                    activity = activity,
                    preferences = preferences,
                ) {
                    AppNavHost(
                        authState = authState,
                        activity = activity,
                        versionName = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingSurface() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text(
                stringResource(R.string.app_loading),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun AccentKey.toValenceAccent(): ValenceAccent =
    when (this) {
        AccentKey.ElectricIndigo -> ValenceAccent.ElectricIndigo
        AccentKey.RoyalBlue -> ValenceAccent.RoyalBlue
        AccentKey.Violet -> ValenceAccent.Violet
        AccentKey.Teal -> ValenceAccent.Teal
        AccentKey.Emerald -> ValenceAccent.Emerald
        AccentKey.Rose -> ValenceAccent.Rose
        AccentKey.Amber -> ValenceAccent.Amber
    }
