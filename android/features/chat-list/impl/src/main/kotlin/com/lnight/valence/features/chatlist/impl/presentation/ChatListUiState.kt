package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MessageRequestSummary

data class ChatListUiState(
    val pinnedConversations: List<ConversationSummary> = emptyList(),
    val recentConversations: List<ConversationSummary> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val unknownSenderRequestCount: Int = 0,
    val messageRequests: List<MessageRequestSummary> = emptyList(),
    val selectedMessageRequest: MessageRequestSummary? = null,
    val isMessageRequestsVisible: Boolean = false,
    val messageRequestResult: MessageRequestUiResult? = null,
    val isLoading: Boolean = true,
    val searchExpanded: Boolean = false,
    val searchQuery: String = "",
    val isFabExpanded: Boolean = false,
    val selectedConversation: ConversationSummary? = null,
    val isConversationActionsVisible: Boolean = false,
    val isBlockConfirmationVisible: Boolean = false,
    val isDeleteConfirmationVisible: Boolean = false,
    val removeContactOnDelete: Boolean = false,
    val error: ChatListError? = null,
)

enum class MessageRequestUiResult {
    RequiresInvite,
    IdentityChanged,
    ConflictingDeliveryKey,
    ActionFailed,
    ActionSucceeded,
}

enum class ChatListError {
    LoadFailed,
    RequestCountLoadFailed,
    ActionFailed,
}
