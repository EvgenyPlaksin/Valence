package com.lnight.valence.features.conversation.api

import com.lnight.valence.core.model.ContactId

data class ConversationDestination(
    val contactId: ContactId,
)

interface ConversationNavigator {
    fun navigateTo(destination: ConversationDestination)
}
