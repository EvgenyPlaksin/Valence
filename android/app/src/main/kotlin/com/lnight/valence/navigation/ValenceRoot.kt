package com.lnight.valence.navigation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.BuildConfig
import com.lnight.valence.R
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.ThemeMode
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.PreferencesRepository
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.ValenceLogo
import com.lnight.valence.core.uitheme.ValenceScallop9Shape
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.api.AuthSessionObserver
import com.lnight.valence.features.auth.api.AuthState
import com.lnight.valence.features.settings.api.AppLockCapability
import com.lnight.valence.notifications.LocalNotificationCoordinator
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

@Composable
@Suppress("LongMethod")
fun ValenceRoot(
    authSessionObserver: AuthSessionObserver,
    preferencesRepository: PreferencesRepository,
    conversationRepository: ConversationRepository,
    appLockCapability: AppLockCapability,
    appLockController: AppLockController,
    activity: FragmentActivity,
    notificationCoordinator: LocalNotificationCoordinator? = null,
    pendingNotificationContactId: String? = null,
    onNotificationDestinationConsumed: () -> Unit = {},
) {
    val authState by authSessionObserver.state.collectAsStateWithLifecycle()
    var preferencesLoadState by remember { mutableStateOf<PreferencesLoadState>(PreferencesLoadState.Loading) }
    var retryCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(preferencesRepository, retryCount) {
        preferencesLoadState = PreferencesLoadState.Loading
        flow { emitAll(preferencesRepository.observe()) }
            .catch { preferencesLoadState = PreferencesLoadState.Failed }
            .collect { preferencesLoadState = PreferencesLoadState.Loaded(it) }
    }
    val preferences = (preferencesLoadState as? PreferencesLoadState.Loaded)?.value ?: AppPreferences()
    LaunchedEffect(preferencesLoadState) {
        (preferencesLoadState as? PreferencesLoadState.Loaded)?.let {
            appLockController.onPreferencesChanged(it.value)
        }
    }
    SyncAppLockWindowSecurity(activity, preferencesLoadState)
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
        UpdateSystemBarAppearance(activity, darkTheme)
        when {
            preferencesLoadState is PreferencesLoadState.Failed -> {
                PreferencesLoadError(onRetry = { retryCount += 1 })
            }

            preferencesLoadState !is PreferencesLoadState.Loaded || authState == AuthState.Loading -> {
                LoadingSurface()
            }

            else -> {
                AppLockGate(
                    activity = activity,
                    preferences = preferences,
                    capability = appLockCapability,
                    controller = appLockController,
                ) {
                    AppNavHost(
                        authState = authState,
                        activity = activity,
                        versionName = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                        conversationRepository = conversationRepository,
                        notificationCoordinator = notificationCoordinator,
                        pendingNotificationContactId = pendingNotificationContactId,
                        onNotificationDestinationConsumed = onNotificationDestinationConsumed,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateSystemBarAppearance(
    activity: FragmentActivity,
    darkTheme: Boolean,
) {
    SideEffect {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

@Composable
private fun SyncAppLockWindowSecurity(
    activity: FragmentActivity,
    preferencesLoadState: PreferencesLoadState,
) {
    SideEffect {
        (preferencesLoadState as? PreferencesLoadState.Loaded)?.value?.let {
            applyAppLockWindowSecurity(activity.window, it.appLockEnabled)
        }
    }
}

private sealed interface PreferencesLoadState {
    data object Loading : PreferencesLoadState

    data class Loaded(
        val value: AppPreferences,
    ) : PreferencesLoadState

    data object Failed : PreferencesLoadState
}

@Composable
internal fun LoadingSurface() {
    val transition = rememberInfiniteTransition(label = "loading-emblem")
    val rotation by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 40_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "loading-emblem-rotation",
        )
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(156.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = rotation }
                        .clip(ValenceScallop9Shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                )
                LoadingLogo()
            }
            Text(
                stringResource(R.string.app_loading),
                modifier = Modifier.padding(top = 22.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
@Suppress("MagicNumber")
private fun LoadingLogo() {
    val transition = rememberInfiniteTransition(label = "loading-logo-breath")
    val floatY by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -2.5f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "loading-logo-float-y",
        )
    val breathScale by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.025f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "loading-logo-breath-scale",
        )
    ValenceLogo(
        modifier =
            Modifier
                .size(112.dp)
                .graphicsLayer {
                    translationY = floatY.dp.toPx()
                    scaleX = breathScale
                    scaleY = breathScale
                    transformOrigin = TransformOrigin(0.5f, 0.9f)
                },
    )
}

@Composable
private fun PreferencesLoadError(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.app_preferences_error_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(R.string.app_preferences_error_description),
            modifier = Modifier.padding(top = 8.dp, bottom = 22.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onRetry) {
            Text(stringResource(R.string.app_preferences_retry))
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
