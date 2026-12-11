package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MessageKind
import javax.inject.Inject

internal class ConversationSummaryMapper
    @Inject
    constructor(
        private val contactMapper: ContactEntityMapper,
    ) {
        fun toDomain(row: ConversationSummaryRow): ConversationSummary =
            ConversationSummary(
                conversationId = ConversationId(row.conversationId),
                contactId = ContactId(row.contactId),
                contactDisplayName = row.contactDisplayName,
                contactTrustState = contactMapper.toContactTrustState(row.contactTrustState),
                lastMessageAtMillis = row.lastMessageAtMillis,
                lastMessageKind = row.lastMessageKind?.let(::toMessageKind),
                lastMessagePreview = row.lastMessagePreview,
                unreadCount = row.unreadCount,
                pinned = row.pinned != 0,
                mutedUntilMillis = row.mutedUntilMillis,
                hasStaleDeliveryKey = row.hasStaleDeliveryKey,
                avatarStyleKey = row.contactMailboxId.hashCode(),
                isBlocked = row.isBlocked,
            )

        private fun toMessageKind(value: Int): MessageKind =
            MessageKind.entries.getOrNull(value) ?: throw IllegalArgumentException("Unknown message kind")
    }
