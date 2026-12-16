package com.lnight.valence.core.model

data class NotificationCandidate(
    val messageId: MessageId,
    val conversationId: ConversationId,
    val contactId: ContactId,
    val senderName: String,
    val senderMailboxId: String,
    val kind: MessageKind,
    val body: String?,
    val sentAtMillis: Long,
    val unreadCount: Int,
    val mutedUntilMillis: Long?,
)
