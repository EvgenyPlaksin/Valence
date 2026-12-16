package com.lnight.valence.features.settings.impl.ui

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.features.settings.impl.R
import com.lnight.valence.features.settings.impl.presentation.SettingsError
import com.lnight.valence.features.settings.impl.presentation.SettingsUiAction
import com.lnight.valence.features.settings.impl.presentation.SettingsUiEvent
import com.lnight.valence.features.settings.impl.presentation.SettingsViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(
    mailboxId: MailboxId,
    versionName: String,
    versionCode: Int,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var notificationsEnabled by remember(context) { mutableStateOf(context.areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsEnabled = context.areNotificationsEnabled()
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val mailboxCopiedMessage = stringResource(R.string.settings_mailbox_copied)
    val inviteCopiedMessage = stringResource(R.string.settings_invite_copied)
    val mailboxClipboardLabel = stringResource(R.string.settings_clipboard_mailbox_label)
    val inviteClipboardLabel = stringResource(R.string.settings_clipboard_invite_label)
    val shareInviteTitle = stringResource(R.string.settings_share_invite)
    SettingsFeedback(mailboxId, state, viewModel, snackbarHostState)

    SettingsScreen(
        state = state,
        versionName = versionName,
        versionCode = versionCode,
        onAction = viewModel::onAction,
        onBack = onBack,
        onCopyMailboxId = { value ->
            context.copyToClipboard(mailboxClipboardLabel, value)
            scope.launch { snackbarHostState.showSnackbar(mailboxCopiedMessage) }
        },
        onCopyInvite = { value ->
            context.copyToClipboard(inviteClipboardLabel, value)
            scope.launch { snackbarHostState.showSnackbar(inviteCopiedMessage) }
        },
        onShareInvite = { value ->
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, value)
                    },
                    shareInviteTitle,
                ),
            )
        },
        snackbarHostState = snackbarHostState,
        notificationsEnabled = notificationsEnabled,
        onOpenNotificationSettings = {
            val settingsIntent =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                        Settings.EXTRA_APP_PACKAGE,
                        context.packageName,
                    )
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(
                        android.net.Uri.parse("package:${context.packageName}"),
                    )
                }
            context.startActivity(settingsIntent)
        },
    )
}

@Composable
private fun SettingsFeedback(
    mailboxId: MailboxId,
    state: com.lnight.valence.features.settings.impl.presentation.SettingsUiState,
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val rotatedMessage = stringResource(R.string.settings_rotate_success)
    val appLockRequirement = stringResource(R.string.settings_app_lock_requires_screen_lock)
    val errorMessages =
        mapOf(
            SettingsError.LoadFailed to stringResource(R.string.settings_error_load),
            SettingsError.InviteUnavailable to stringResource(R.string.settings_error_invite),
            SettingsError.RotationFailed to stringResource(R.string.settings_rotate_failed),
        )
    LaunchedEffect(mailboxId) {
        viewModel.onAction(SettingsUiAction.Load(mailboxId))
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsUiEvent.DeliveryKeyRotated -> snackbarHostState.showSnackbar(rotatedMessage)
                SettingsUiEvent.AppLockRequiresDeviceLock -> snackbarHostState.showSnackbar(appLockRequirement)
            }
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let { error ->
            snackbarHostState.showSnackbar(errorMessages.getValue(error))
            viewModel.onAction(SettingsUiAction.DismissError)
        }
    }
}

private fun Context.copyToClipboard(
    label: String,
    value: String,
) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
}

private fun Context.areNotificationsEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
    } else {
        true
    }
