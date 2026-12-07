package com.lnight.valence.features.settings.impl.presentation

import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MailboxId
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

    data object ShowRotateConfirmation : SettingsUiAction

    data object DismissRotateConfirmation : SettingsUiAction

    data object ConfirmRotateDeliveryKey : SettingsUiAction

    data object ShowAbout : SettingsUiAction

    data object DismissAbout : SettingsUiAction

    data object ShowBlockedContacts : SettingsUiAction

    data object DismissBlockedContacts : SettingsUiAction

    data class UnblockContact(
        val contactId: ContactId,
    ) : SettingsUiAction

    data object DismissError : SettingsUiAction
}
