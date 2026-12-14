package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin

sealed interface ChatListUiEvent {
    data class OpenConversation(
        val contactId: ContactId,
        val transitionOrigin: ConversationTransitionOrigin? = null,
    ) : ChatListUiEvent

    data class OpenAddContact(
        val tab: AddContactTab,
    ) : ChatListUiEvent

    data object OpenSettings : ChatListUiEvent

    data class MessageRequestActionCompleted(
        val action: MessageRequestAction,
    ) : ChatListUiEvent
}

enum class MessageRequestAction {
    Accepted,
    Declined,
    DeclinedAll,
    Blocked,
}
