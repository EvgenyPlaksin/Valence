package com.lnight.valence.navigation

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lnight.valence.R
import com.lnight.valence.core.model.AppPreferences

@Composable
fun AppLockGate(
    activity: ComponentActivity,
    preferences: AppPreferences,
    content: @Composable () -> Unit,
) {
    var locked by rememberSaveable { mutableStateOf(preferences.appLockEnabled) }
    var backgroundAtMillis by rememberSaveable { mutableLongStateOf(-1L) }
    val title = stringResource(R.string.settings_unlock_title)
    val description = stringResource(R.string.settings_unlock_description)
    val credentialDescription = stringResource(R.string.settings_unlock_device_credentials)
    val cancelLabel = stringResource(R.string.settings_rotate_cancel)
    val credentialLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                locked = false
                backgroundAtMillis = -1L
            }
        }
    val launchCredentials: (Intent) -> Unit = { intent -> credentialLauncher.launch(intent) }

    LaunchedEffect(preferences.appLockEnabled) {
        if (!preferences.appLockEnabled) {
            locked = false
            backgroundAtMillis = -1L
        } else {
            locked = true
        }
    }
    ObserveAppLockLifecycle(
        activity = activity,
        preferences = preferences,
        backgroundAtMillis = backgroundAtMillis,
        setBackgroundAtMillis = { backgroundAtMillis = it },
        lock = { locked = true },
    )

    if (!locked || !preferences.appLockEnabled) {
        content()
    } else {
        AppLockPrompt(
            title = title,
            description = description,
            onUnlock = {
                requestBiometricUnlock(
                    activity,
                    title,
                    description,
                    credentialDescription,
                    cancelLabel,
                    launchCredentials,
                ) {
                    locked = false
                    backgroundAtMillis = -1L
                }
            },
        )
    }
}

@Composable
private fun ObserveAppLockLifecycle(
    activity: ComponentActivity,
    preferences: AppPreferences,
    backgroundAtMillis: Long,
    setBackgroundAtMillis: (Long) -> Unit,
    lock: () -> Unit,
) {
    DisposableEffect(
        activity.lifecycle,
        preferences.appLockEnabled,
        preferences.appLockTimeoutMinutes,
        backgroundAtMillis,
    ) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (!preferences.appLockEnabled) return@LifecycleEventObserver
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        setBackgroundAtMillis(SystemClock.elapsedRealtime())
                    }

                    Lifecycle.Event.ON_START -> {
                        val timeout = preferences.appLockTimeoutMinutes * MINUTE_MILLIS
                        if (
                            backgroundAtMillis < 0 ||
                            SystemClock.elapsedRealtime() - backgroundAtMillis >= timeout
                        ) {
                            lock()
                        }
                    }

                    else -> {
                        Unit
                    }
                }
            }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun AppLockPrompt(
    title: String,
    description: String,
    onUnlock: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(
            description,
            modifier = Modifier.padding(top = 8.dp, bottom = 22.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onUnlock) {
            Text(stringResource(R.string.settings_unlock_button))
        }
    }
}

private fun requestBiometricUnlock(
    activity: ComponentActivity,
    title: String,
    description: String,
    credentialDescription: String,
    cancelLabel: String,
    launchCredentials: (Intent) -> Unit,
    onAuthenticated: () -> Unit,
) {
    val keyguard = activity.getSystemService(KeyguardManager::class.java)
    val deviceCredential: () -> Unit = {
        val intent: Intent? =
            keyguard?.createConfirmDeviceCredentialIntent(title, credentialDescription)
        if (intent != null) launchCredentials(intent)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val prompt =
            BiometricPrompt
                .Builder(activity)
                .setTitle(title)
                .setSubtitle(description)
                .setNegativeButton(cancelLabel, ContextCompat.getMainExecutor(activity)) { _, _ ->
                    deviceCredential()
                }.build()
        prompt.authenticate(
            CancellationSignal(),
            ContextCompat.getMainExecutor(activity),
            authenticationCallback(deviceCredential, onAuthenticated),
        )
    } else {
        deviceCredential()
    }
}

private fun authenticationCallback(
    deviceCredential: () -> Unit,
    onAuthenticated: () -> Unit,
) = object : BiometricPrompt.AuthenticationCallback() {
    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
        onAuthenticated()
    }

    override fun onAuthenticationError(
        errorCode: Int,
        errString: CharSequence?,
    ) {
        if (isCredentialFallbackError(errorCode)) deviceCredential()
    }
}

private fun isCredentialFallbackError(errorCode: Int): Boolean =
    errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
        errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT ||
        errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE

private const val MINUTE_MILLIS = 60_000
