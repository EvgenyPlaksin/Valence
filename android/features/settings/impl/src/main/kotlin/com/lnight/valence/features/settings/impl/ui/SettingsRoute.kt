package com.lnight.valence.features.settings.impl.ui

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val keyguardManager = context.getSystemService(KeyguardManager::class.java)
    val appLockRequirement = stringResource(R.string.settings_app_lock_requires_screen_lock)
    val mailboxCopiedMessage = stringResource(R.string.settings_mailbox_copied)
    val inviteCopiedMessage = stringResource(R.string.settings_invite_copied)
    SettingsFeedback(mailboxId, state, viewModel, snackbarHostState)

    SettingsScreen(
        state = state,
        versionName = versionName,
        versionCode = versionCode,
        onAction = { action ->
            if (
                action is SettingsUiAction.SetAppLock &&
                action.enabled &&
                keyguardManager?.isDeviceSecure != true
            ) {
                scope.launch { snackbarHostState.showSnackbar(appLockRequirement) }
            } else {
                viewModel.onAction(action)
            }
        },
        onBack = onBack,
        onCopyMailboxId = { value ->
            context.copyToClipboard(context.getString(R.string.settings_clipboard_mailbox_label), value)
            scope.launch { snackbarHostState.showSnackbar(mailboxCopiedMessage) }
        },
        onCopyInvite = { value ->
            context.copyToClipboard(context.getString(R.string.settings_clipboard_invite_label), value)
            scope.launch { snackbarHostState.showSnackbar(inviteCopiedMessage) }
        },
        onShareInvite = { value ->
            context.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, value)
                    },
                    context.getString(R.string.settings_share_invite),
                ),
            )
        },
        snackbarHostState = snackbarHostState,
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
