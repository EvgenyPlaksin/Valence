package com.lnight.valence.features.chatlist.impl.presentation

import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ConversationSummary

data class ChatListUiState(
    val pinnedConversations: List<ConversationSummary> = emptyList(),
    val recentConversations: List<ConversationSummary> = emptyList(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val unknownSenderRequestCount: Int = 0,
    val isLoading: Boolean = true,
    val searchExpanded: Boolean = false,
    val searchQuery: String = "",
    val isFabExpanded: Boolean = false,
    val error: ChatListError? = null,
)

enum class ChatListError {
    LoadFailed,
    RequestCountLoadFailed,
}
