package com.lnight.valence.features.chatlist.impl.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.ChatListDestination
import com.lnight.valence.features.chatlist.api.ChatListNavigator
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiEvent
import com.lnight.valence.features.chatlist.impl.presentation.ChatListViewModel
import com.lnight.valence.features.conversation.api.ConversationDestination
import com.lnight.valence.features.conversation.api.ConversationNavigator
import kotlinx.coroutines.flow.collect

@Composable
fun ChatListRoute(
    viewModel: ChatListViewModel,
    chatListNavigator: ChatListNavigator,
    conversationNavigator: ConversationNavigator,
    scrollToTopRequest: Int = 0,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, chatListNavigator, conversationNavigator) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatListUiEvent.OpenConversation -> {
                    conversationNavigator.navigateTo(
                        ConversationDestination(event.contactId, event.transitionOrigin),
                    )
                }

                is ChatListUiEvent.OpenAddContact -> {
                    chatListNavigator.navigateTo(AddContactDestination(event.tab).toChatListDestination())
                }

                ChatListUiEvent.OpenSettings -> {
                    chatListNavigator.navigateTo(ChatListDestination.Settings)
                }
            }
        }
    }
    ChatListScreen(state.value, viewModel::onAction, scrollToTopRequest = scrollToTopRequest)
}

private fun AddContactDestination.toChatListDestination(): ChatListDestination =
    ChatListDestination.AddContact(initialTab)
