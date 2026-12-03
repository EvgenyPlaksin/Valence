package com.lnight.valence.core.model

data class ConversationDetail(
    val contact: Contact,
    val conversation: Conversation?,
    val messages: List<Message>,
    val hasStaleDeliveryKey: Boolean,
)
