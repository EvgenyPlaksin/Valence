package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.features.chatlist.api.AddContactTab

data class AddContactUiState(
    val selectedTab: AddContactTab = AddContactTab.Scan,
    val inviteText: String = "",
    val validation: InviteValidation = InviteValidation.Idle,
    val displayName: String = "",
    val isExistingContact: Boolean = false,
    val isImporting: Boolean = false,
    val wasUpdated: Boolean = false,
    val importedContactId: ContactId? = null,
    val importFailure: AddContactError? = null,
    val clipboardEmpty: Boolean = false,
    val cameraPermission: CameraPermissionState = CameraPermissionState.Unknown,
    val cameraFailure: CameraFailure? = null,
    val torchEnabled: Boolean = false,
    val torchAvailable: Boolean = false,
)

sealed interface InviteValidation {
    data object Idle : InviteValidation

    data object Validating : InviteValidation

    data class Ready(
        val preview: ContactInvitePreview,
    ) : InviteValidation

    data object InvalidInvite : InviteValidation

    data object SelfContact : InviteValidation

    data object AccountUnavailable : InviteValidation

    data object PersistenceFailure : InviteValidation
}

enum class AddContactError {
    ImportFailed,
}

enum class CameraPermissionState {
    Unknown,
    Granted,
    Denied,
}

enum class CameraFailure {
    Unavailable,
}
