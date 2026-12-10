package com.lnight.valence.core.model

data class ContactDirectoryEntry(
    val contact: Contact,
    val favorite: Boolean,
    val conversationId: ConversationId?,
    val mutedUntilMillis: Long?,
)
