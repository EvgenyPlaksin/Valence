package com.lnight.valence.features.settings.impl.presentation

import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.MailboxId

data class SettingsUiState(
    val mailboxId: MailboxId? = null,
    val preferences: AppPreferences = AppPreferences(),
    val inviteLink: String? = null,
    val blockedContacts: List<Contact> = emptyList(),
    val isLoading: Boolean = true,
    val isRotateConfirmationVisible: Boolean = false,
    val isRotating: Boolean = false,
    val isAboutVisible: Boolean = false,
    val isBlockedContactsVisible: Boolean = false,
    val error: SettingsError? = null,
)

enum class SettingsError {
    LoadFailed,
    InviteUnavailable,
    RotationFailed,
}
