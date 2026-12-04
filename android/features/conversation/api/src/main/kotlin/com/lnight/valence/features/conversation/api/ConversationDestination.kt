package com.lnight.valence.features.conversation.api

import com.lnight.valence.core.model.ContactId

data class ConversationDestination(
    val contactId: ContactId,
    val transitionOrigin: ConversationTransitionOrigin? = null,
)

data class ConversationTransitionOrigin(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val cornerRadius: Float = 24f,
)

interface ConversationNavigator {
    fun navigateTo(destination: ConversationDestination)
}
