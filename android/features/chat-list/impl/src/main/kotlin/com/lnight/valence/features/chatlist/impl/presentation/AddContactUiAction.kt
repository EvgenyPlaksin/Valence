package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.features.chatlist.api.AddContactTab

sealed interface AddContactUiAction {
    data class SelectTab(
        val tab: AddContactTab,
    ) : AddContactUiAction

    data class UpdateInviteText(
        val value: String,
    ) : AddContactUiAction

    data class PasteInvite(
        val value: String,
    ) : AddContactUiAction

    data class UpdateDisplayName(
        val value: String,
    ) : AddContactUiAction

    data object AddContact : AddContactUiAction

    data object StartChat : AddContactUiAction

    data object Done : AddContactUiAction

    data class CameraPermissionChanged(
        val granted: Boolean,
    ) : AddContactUiAction

    data object ToggleTorch : AddContactUiAction

    data class QrCodeDetected(
        val value: String,
    ) : AddContactUiAction

    data object CameraUnavailable : AddContactUiAction

    data class TorchAvailabilityChanged(
        val available: Boolean,
    ) : AddContactUiAction
}
