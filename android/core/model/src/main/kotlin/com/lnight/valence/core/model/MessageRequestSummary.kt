package com.lnight.valence.core.model

data class MessageRequestSummary(
    val senderMailboxId: MailboxId,
    val displayName: String?,
    val preview: String?,
    val receivedAtMillis: Long,
    val messageCount: Int,
    val requiresInvite: Boolean,
)
