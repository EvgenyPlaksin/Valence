package com.lnight.valence.core.model

data class ConversationSummary(
    val conversationId: ConversationId,
    val contactId: ContactId,
    val contactDisplayName: String,
    val contactTrustState: ContactTrustState,
    val lastMessageAtMillis: Long?,
    val lastMessageKind: MessageKind?,
    val lastMessagePreview: String?,
    val unreadCount: Int,
    val pinned: Boolean,
    val mutedUntilMillis: Long?,
    val hasStaleDeliveryKey: Boolean,
    val avatarStyleKey: Int,
    val isBlocked: Boolean = false,
) {
    val isMuted: Boolean
        get() = mutedUntilMillis != null
}
