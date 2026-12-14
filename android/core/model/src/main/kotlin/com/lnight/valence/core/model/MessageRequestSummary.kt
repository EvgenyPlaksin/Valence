package com.lnight.valence.core.model

data class MessageRequestSummary(
    val senderMailboxId: MailboxId,
    val displayName: String?,
    val preview: String?,
    val receivedAtMillis: Long,
    val messageCount: Int,
    val requiresInvite: Boolean,
    val messages: List<MessageRequestPreview> = emptyList(),
)

data class MessageRequestPreview(
    val messageId: String,
    val body: String?,
    val kind: MessageKind,
    val sentAtMillis: Long,
    val receivedAtMillis: Long,
)
