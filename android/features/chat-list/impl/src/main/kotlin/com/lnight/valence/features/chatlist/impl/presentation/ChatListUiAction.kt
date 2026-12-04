package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin

sealed interface ChatListUiAction {
    data object ToggleSearch : ChatListUiAction

    data class UpdateSearchQuery(
        val value: String,
    ) : ChatListUiAction

    data object CloseSearch : ChatListUiAction

    data object ToggleFab : ChatListUiAction

    data class AddContact(
        val tab: AddContactTab,
    ) : ChatListUiAction

    data object OpenSettings : ChatListUiAction

    data class OpenConversation(
        val contactId: ContactId,
        val transitionOrigin: ConversationTransitionOrigin? = null,
    ) : ChatListUiAction

    data object DismissError : ChatListUiAction
}
