package com.lnight.valence.core.database

import androidx.room.ColumnInfo

internal data class ConversationSummaryRow(
    @ColumnInfo(name = "conversationId") val conversationId: String,
    @ColumnInfo(name = "contactId") val contactId: String,
    @ColumnInfo(name = "contactMailboxId") val contactMailboxId: String,
    @ColumnInfo(name = "contactDisplayName") val contactDisplayName: String,
    @ColumnInfo(name = "contactTrustState") val contactTrustState: Int,
    @ColumnInfo(name = "lastMessageAtMillis") val lastMessageAtMillis: Long?,
    @ColumnInfo(name = "lastMessageKind") val lastMessageKind: Int?,
    @ColumnInfo(name = "lastMessagePreview") val lastMessagePreview: String?,
    @ColumnInfo(name = "unreadCount") val unreadCount: Int,
    @ColumnInfo(name = "pinned") val pinned: Int,
    @ColumnInfo(name = "mutedUntilMillis") val mutedUntilMillis: Long?,
    @ColumnInfo(name = "hasStaleDeliveryKey") val hasStaleDeliveryKey: Boolean,
    @ColumnInfo(name = "isBlocked") val isBlocked: Boolean = false,
)
