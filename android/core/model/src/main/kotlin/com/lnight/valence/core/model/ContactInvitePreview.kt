package com.lnight.valence.core.model

data class ContactInvitePreview(
    val mailboxId: MailboxId,
    val displayName: String,
    val isExistingContact: Boolean,
)

sealed interface ContactInvitePreviewResult {
    data class Available(
        val preview: ContactInvitePreview,
    ) : ContactInvitePreviewResult

    data object InvalidInvite : ContactInvitePreviewResult

    data object SelfContact : ContactInvitePreviewResult

    data object AccountUnavailable : ContactInvitePreviewResult

    data object PersistenceFailure : ContactInvitePreviewResult
}
