package com.lnight.valence.features.chatlist.impl.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.ChatListDestination
import com.lnight.valence.features.chatlist.api.ChatListNavigator
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiAction
import com.lnight.valence.features.chatlist.impl.presentation.ChatListUiEvent
import com.lnight.valence.features.chatlist.impl.presentation.ChatListViewModel
import com.lnight.valence.features.chatlist.impl.presentation.MessageRequestAction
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
    val snackbarHostState = remember { SnackbarHostState() }
    val acceptedMessage = stringResource(R.string.message_requests_accepted_snackbar)
    val declinedMessage = stringResource(R.string.message_requests_declined_snackbar)
    val declinedAllMessage = stringResource(R.string.message_requests_declined_all_snackbar)
    val blockedMessage = stringResource(R.string.message_requests_blocked_snackbar)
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

                is ChatListUiEvent.MessageRequestActionCompleted -> {
                    snackbarHostState.showSnackbar(
                        when (event.action) {
                            MessageRequestAction.Accepted -> acceptedMessage
                            MessageRequestAction.Declined -> declinedMessage
                            MessageRequestAction.DeclinedAll -> declinedAllMessage
                            MessageRequestAction.Blocked -> blockedMessage
                        },
                    )
                }
            }
        }
    }
    BackHandler(enabled = state.value.isMessageRequestsVisible) {
        viewModel.onAction(ChatListUiAction.CloseMessageRequests)
    }
    Box(Modifier.fillMaxSize()) {
        if (state.value.isMessageRequestsVisible) {
            MessageRequestsScreen(state.value, viewModel::onAction)
        } else {
            ChatListScreen(state.value, viewModel::onAction, scrollToTopRequest = scrollToTopRequest)
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun AddContactDestination.toChatListDestination(): ChatListDestination =
    ChatListDestination.AddContact(initialTab)
