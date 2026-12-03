package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.chatlist.api.AddContactTab

sealed interface ChatListUiEvent {
    data class OpenConversation(
        val contactId: ContactId,
    ) : ChatListUiEvent

    data class OpenAddContact(
        val tab: AddContactTab,
    ) : ChatListUiEvent

    data object OpenSettings : ChatListUiEvent
}
