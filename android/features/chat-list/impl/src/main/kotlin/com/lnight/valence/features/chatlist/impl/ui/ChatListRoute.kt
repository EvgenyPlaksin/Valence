package com.lnight.valence.features.chatlist.impl.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.uitheme.components.ValenceSnackbarHost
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@Composable
fun ChatListRoute(
    viewModel: ChatListViewModel,
    chatListNavigator: ChatListNavigator,
    conversationNavigator: ConversationNavigator,
    scrollToTopRequest: Int = 0,
    onMessageRequestsVisibilityChanged: (Boolean) -> Unit = {},
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle()
    val messageRequestsVisible = state.value.isMessageRequestsVisible
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val acceptedMessage = stringResource(R.string.message_requests_accepted_snackbar)
    val declinedMessage = stringResource(R.string.message_requests_declined_snackbar)
    val declinedAllMessage = stringResource(R.string.message_requests_declined_all_snackbar)
    val blockedMessage = stringResource(R.string.message_requests_blocked_snackbar)
    LaunchedEffect(messageRequestsVisible) {
        onMessageRequestsVisibilityChanged(messageRequestsVisible)
    }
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
                    launchMessageRequestSnackbar(
                        scope = snackbarScope,
                        snackbarHostState = snackbarHostState,
                        message =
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
    BackHandler(enabled = messageRequestsVisible) {
        viewModel.onAction(ChatListUiAction.CloseMessageRequests)
    }
    Box(Modifier.fillMaxSize()) {
        if (messageRequestsVisible) {
            MessageRequestsScreen(state.value, viewModel::onAction)
        } else {
            ChatListScreen(state.value, viewModel::onAction, scrollToTopRequest = scrollToTopRequest)
        }
        ValenceSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

internal fun launchMessageRequestSnackbar(
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    message: String,
) {
    scope.launch { snackbarHostState.showSnackbar(message) }
}

private fun AddContactDestination.toChatListDestination(): ChatListDestination =
    ChatListDestination.AddContact(initialTab)
