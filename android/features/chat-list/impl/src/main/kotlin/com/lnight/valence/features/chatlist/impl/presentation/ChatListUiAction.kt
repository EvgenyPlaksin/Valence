package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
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

    data class ShowConversationActions(
        val conversation: ConversationSummary,
    ) : ChatListUiAction

    data object DismissConversationActions : ChatListUiAction

    data object TogglePinned : ChatListUiAction

    data object ToggleMuted : ChatListUiAction

    data object RequestBlock : ChatListUiAction

    data object DismissBlockConfirmation : ChatListUiAction

    data object ConfirmBlock : ChatListUiAction

    data object Unblock : ChatListUiAction

    data object RequestDelete : ChatListUiAction

    data object DismissDeleteConfirmation : ChatListUiAction

    data class SetRemoveContactOnDelete(
        val remove: Boolean,
    ) : ChatListUiAction

    data object ConfirmDelete : ChatListUiAction

    data object DismissError : ChatListUiAction

    data object OpenMessageRequests : ChatListUiAction

    data object CloseMessageRequests : ChatListUiAction

    data object BackToMessageRequests : ChatListUiAction

    data class SelectMessageRequest(
        val senderMailboxId: MailboxId,
    ) : ChatListUiAction

    data class AcceptMessageRequest(
        val displayName: String? = null,
    ) : ChatListUiAction

    data object DeclineMessageRequest : ChatListUiAction

    data object DeclineAllMessageRequests : ChatListUiAction

    data object BlockMessageRequest : ChatListUiAction

    data object DismissMessageRequestResult : ChatListUiAction
}
