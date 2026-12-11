@file:Suppress("MagicNumber")

package com.lnight.valence.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.R
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.uitheme.ValenceLogo
import com.lnight.valence.core.uitheme.ValenceScallop9Shape
import com.lnight.valence.features.settings.api.AppLockCapability
import com.lnight.valence.core.uitheme.R as ThemeR

@Composable
fun AppLockGate(
    activity: FragmentActivity,
    preferences: AppPreferences,
    capability: AppLockCapability,
    controller: AppLockController,
    content: @Composable () -> Unit,
) {
    val lockState by controller.state.collectAsStateWithLifecycle()
    val isLocked = preferences.appLockEnabled && (!lockState.isInitialized || lockState.isLocked)
    val processLifecycle = remember { ProcessLifecycleOwner.get().lifecycle }
    DisposableEffect(processLifecycle, preferences.appLockEnabled) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> controller.onProcessStopped()
                    Lifecycle.Event.ON_START -> controller.onProcessStarted(capability.canAuthenticate())
                    else -> Unit
                }
            }
        processLifecycle.addObserver(observer)
        onDispose { processLifecycle.removeObserver(observer) }
    }
    BackHandler(enabled = isLocked) {}
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (isLocked) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            content()
        }
        if (isLocked) {
            LockOverlay(
                activity = activity,
                controller = controller,
                capability = capability,
                error = lockState.error,
            )
        }
    }
}

@Composable
private fun LockOverlay(
    activity: FragmentActivity,
    controller: AppLockController,
    capability: AppLockCapability,
    error: AppLockError?,
) {
    val context = LocalContext.current
    val title = stringResource(R.string.app_lock_title)
    val subtitle = stringResource(R.string.app_lock_description)
    val prompt =
        remember(activity, controller, title, subtitle) {
            BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        controller.onAuthenticationSucceeded()
                    }

                    override fun onAuthenticationFailed() {
                        controller.onAuthenticationAttemptFailed()
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence,
                    ) {
                        val error =
                            when (errorCode) {
                                BiometricPrompt.ERROR_NO_BIOMETRICS,
                                BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                                BiometricPrompt.ERROR_HW_NOT_PRESENT,
                                -> AppLockError.AuthenticationUnavailable

                                BiometricPrompt.ERROR_USER_CANCELED,
                                BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                                BiometricPrompt.ERROR_CANCELED,
                                -> AppLockError.AuthenticationCancelled

                                else -> AppLockError.AuthenticationFailed
                            }
                        controller.onAuthenticationFailed(error)
                    }
                },
            )
        }
    val openSecuritySettings =
        error == AppLockError.AuthenticationUnavailable || error == AppLockError.SecuritySettingsUnavailable
    AppLockScreen(
        error = error,
        openSecuritySettings = openSecuritySettings,
        onUnlock = {
            if (!capability.canAuthenticate()) {
                controller.onAuthenticationFailed(AppLockError.AuthenticationUnavailable)
            } else {
                controller.onAuthenticationStarted()
                prompt.authenticate(createAppLockPromptInfo(title, subtitle, Build.VERSION.SDK_INT))
            }
        },
        onOpenSecuritySettings = {
            try {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                controller.onSecuritySettingsUnavailable()
            }
        },
    )
}

@Suppress("DEPRECATION")
private fun createAppLockPromptInfo(
    title: String,
    subtitle: String,
    apiLevel: Int,
): BiometricPrompt.PromptInfo {
    val builder =
        BiometricPrompt.PromptInfo
            .Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
    if (
        appLockAuthenticatorPolicy(apiLevel) ==
        AppLockAuthenticatorPolicy.StrongBiometricWithDeviceCredential
    ) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
    } else {
        builder.setDeviceCredentialAllowed(true)
    }
    return builder.build()
}

@Composable
internal fun AppLockScreen(
    error: AppLockError?,
    openSecuritySettings: Boolean,
    onUnlock: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxHeight < 600.dp) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                ) {
                    AppLockHero(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 28.dp, vertical = 12.dp),
                    )
                    AppLockActionArea(
                        error = error,
                        openSecuritySettings = openSecuritySettings,
                        onUnlock = onUnlock,
                        onOpenSecuritySettings = onOpenSecuritySettings,
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    AppLockHero(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 28.dp, vertical = 24.dp),
                    )
                    AppLockActionArea(
                        error = error,
                        openSecuritySettings = openSecuritySettings,
                        onUnlock = onUnlock,
                        onOpenSecuritySettings = onOpenSecuritySettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppLockHero(modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppLockEmblem()
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(R.string.app_lock_title),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style =
                MaterialTheme.typography.displaySmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    letterSpacing = (-0.8).sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.app_lock_description),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 16.dp, end = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        AppLockStatusPill()
    }
}

@Composable
private fun AppLockActionArea(
    error: AppLockError?,
    openSecuritySettings: Boolean,
    onUnlock: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
) {
    val buttonLabel =
        stringResource(
            if (openSecuritySettings) R.string.app_lock_open_security_settings else R.string.settings_unlock_button,
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 28.dp, end = 28.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LockScreenError(error)
        if (error != null) {
            Spacer(Modifier.height(16.dp))
        }
        Button(
            onClick = if (openSecuritySettings) onOpenSecuritySettings else onUnlock,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = CircleShape,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(buttonLabel)
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun AppLockEmblem() {
    val spinTransition = rememberInfiniteTransition(label = "app-lock-emblem-spin")
    val spin by
        spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 40_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "app-lock-emblem-rotation",
        )
    val breathTransition = rememberInfiniteTransition(label = "app-lock-logo-breath")
    val floatY by
        breathTransition.animateFloat(
            initialValue = 0f,
            targetValue = -2.5f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "app-lock-logo-float-y",
        )
    val breathScale by
        breathTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.025f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "app-lock-logo-breath-scale",
        )
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(156.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = spin }
                    .clip(ValenceScallop9Shape)
                    .background(
                        Brush.linearGradient(
                            listOf(scheme.surfaceContainerHighest, scheme.surfaceContainerHigh),
                        ),
                    ),
        )
        ValenceLogo(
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
}

@Composable
private fun AppLockStatusPill() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(ThemeR.drawable.ic_symbol_lock),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.app_lock_status_locked),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun LockScreenError(error: AppLockError?) {
    val errorText =
        when (error) {
            AppLockError.AuthenticationCancelled -> stringResource(R.string.app_lock_error_cancelled)
            AppLockError.AuthenticationFailed -> stringResource(R.string.app_lock_error_failed)
            AppLockError.AuthenticationUnavailable -> stringResource(R.string.app_lock_error_unavailable)
            AppLockError.SecuritySettingsUnavailable -> stringResource(R.string.app_lock_error_settings_unavailable)
            null -> null
        }
    if (errorText != null) {
        Text(
            errorText,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}
