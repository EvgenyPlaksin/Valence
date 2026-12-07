package com.lnight.valence.core.model

data class Contact(
    val id: ContactId,
    val mailboxId: MailboxId,
    val displayName: String,
    val createdAtMillis: Long,
    val trustState: ContactTrustState = ContactTrustState.PENDING_TOFU,
    val blocked: Boolean = false,
)
