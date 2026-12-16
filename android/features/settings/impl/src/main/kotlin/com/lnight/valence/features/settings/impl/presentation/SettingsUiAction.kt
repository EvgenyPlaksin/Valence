package com.lnight.valence.features.settings.impl.presentation

import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.NotificationContentMode
import com.lnight.valence.core.model.ThemeMode

sealed interface SettingsUiAction {
    data class Load(
        val mailboxId: MailboxId,
    ) : SettingsUiAction

    data class UpdateNickname(
        val value: String,
    ) : SettingsUiAction

    data class SetDynamicColor(
        val enabled: Boolean,
    ) : SettingsUiAction

    data class SelectAccent(
        val accent: AccentKey,
    ) : SettingsUiAction

    data class SelectTheme(
        val theme: ThemeMode,
    ) : SettingsUiAction

    data class SetAppLock(
        val enabled: Boolean,
    ) : SettingsUiAction

    data class SetAppLockTimeout(
        val timeoutMinutes: Int,
    ) : SettingsUiAction

    data class SelectNotificationContentMode(
        val mode: NotificationContentMode,
    ) : SettingsUiAction

    data class SetInstantBackgroundDelivery(
        val enabled: Boolean,
    ) : SettingsUiAction

    data object ShowRotateConfirmation : SettingsUiAction

    data object DismissRotateConfirmation : SettingsUiAction

    data object ConfirmRotateDeliveryKey : SettingsUiAction

    data object ShowAbout : SettingsUiAction

    data object DismissAbout : SettingsUiAction

    data object DismissError : SettingsUiAction
}
