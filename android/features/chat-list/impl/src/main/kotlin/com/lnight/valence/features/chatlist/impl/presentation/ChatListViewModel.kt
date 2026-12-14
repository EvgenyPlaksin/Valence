package com.lnight.valence.features.chatlist.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.repository.MessageRequestResult
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.domain.AcceptMessageRequestUseCase
import com.lnight.valence.features.chatlist.impl.domain.BlockMessageRequestUseCase
import com.lnight.valence.features.chatlist.impl.domain.DeclineAllMessageRequestsUseCase
import com.lnight.valence.features.chatlist.impl.domain.DeclineMessageRequestUseCase
import com.lnight.valence.features.chatlist.impl.domain.DeleteChatUseCase
import com.lnight.valence.features.chatlist.impl.domain.FilterChatListUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveChatListUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveConnectionStateUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveMessageRequestsUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveUnknownSenderRequestCountUseCase
import com.lnight.valence.features.chatlist.impl.domain.SetChatBlockedUseCase
import com.lnight.valence.features.chatlist.impl.domain.SetChatMutedUseCase
import com.lnight.valence.features.chatlist.impl.domain.SetChatPinnedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChatListViewModel
    @Inject
    constructor(
        private val observeChatList: ObserveChatListUseCase,
        private val observeConnectionState: ObserveConnectionStateUseCase,
        private val filterChatList: FilterChatListUseCase,
        private val observeUnknownSenderRequestCount: ObserveUnknownSenderRequestCountUseCase,
        private val observeMessageRequests: ObserveMessageRequestsUseCase,
        private val acceptMessageRequest: AcceptMessageRequestUseCase,
        private val declineMessageRequest: DeclineMessageRequestUseCase,
        private val declineAllMessageRequests: DeclineAllMessageRequestsUseCase,
        private val blockMessageRequest: BlockMessageRequestUseCase,
        private val setChatPinned: SetChatPinnedUseCase,
        private val setChatMuted: SetChatMutedUseCase,
        private val setChatBlocked: SetChatBlockedUseCase,
        private val deleteChat: DeleteChatUseCase,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(ChatListUiState())
        val uiState = mutableUiState.asStateFlow()

        private val eventChannel = Channel<ChatListUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        private val conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())

        init {
            viewModelScope.launch {
                observeChatList()
                    .catch {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                isLoading = false,
                                error = ChatListError.LoadFailed,
                            )
                    }.collect { summaries ->
                        conversations.value = summaries
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                isLoading = false,
                                error =
                                    mutableUiState.value.error?.takeIf {
                                        it == ChatListError.RequestCountLoadFailed
                                    },
                            )
                    }
            }
            viewModelScope.launch {
                observeConnectionState().collect { connectionState ->
                    mutableUiState.value = mutableUiState.value.copy(connectionState = connectionState)
                }
            }
            viewModelScope.launch {
                observeUnknownSenderRequestCount()
                    .catch {
                        mutableUiState.value =
                            mutableUiState.value.copy(error = ChatListError.RequestCountLoadFailed)
                    }.collect { count ->
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                unknownSenderRequestCount = count,
                                error =
                                    mutableUiState.value.error?.takeUnless {
                                        it == ChatListError.RequestCountLoadFailed
                                    },
                            )
                    }
            }
            viewModelScope.launch {
                observeMessageRequests()
                    .catch {
                        mutableUiState.value =
                            mutableUiState.value.copy(error = ChatListError.RequestCountLoadFailed)
                    }.collect { requests ->
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                messageRequests = requests,
                                unknownSenderRequestCount = requests.size,
                                selectedMessageRequest =
                                    mutableUiState.value.selectedMessageRequest?.let { selected ->
                                        requests.firstOrNull {
                                            it.senderMailboxId == selected.senderMailboxId
                                        }
                                    },
                            )
                    }
            }
            viewModelScope.launch {
                combine(
                    conversations,
                    mutableUiState
                        .asStateFlow()
                        .map { it.searchExpanded to it.searchQuery }
                        .distinctUntilChanged(),
                ) { summaries, search ->
                    filterChatList(summaries, if (search.first) search.second else "")
                }.collect(::applyFilteredConversations)
            }
        }

        fun onAction(action: ChatListUiAction) {
            when (action) {
                ChatListUiAction.ToggleSearch -> toggleSearch()

                is ChatListUiAction.UpdateSearchQuery -> updateSearchQuery(action.value)

                ChatListUiAction.CloseSearch -> closeSearch()

                ChatListUiAction.ToggleFab -> toggleFab()

                is ChatListUiAction.AddContact -> openAddContact(action)

                ChatListUiAction.OpenSettings -> openSettings()

                is ChatListUiAction.OpenConversation -> openConversation(action)

                ChatListUiAction.DismissError -> updateState { it.copy(error = null) }

                ChatListUiAction.OpenMessageRequests,
                ChatListUiAction.CloseMessageRequests,
                ChatListUiAction.BackToMessageRequests,
                is ChatListUiAction.SelectMessageRequest,
                is ChatListUiAction.AcceptMessageRequest,
                ChatListUiAction.DeclineMessageRequest,
                ChatListUiAction.DeclineAllMessageRequests,
                ChatListUiAction.BlockMessageRequest,
                ChatListUiAction.DismissMessageRequestResult,
                -> handleMessageRequestAction(action)

                else -> handleConversationAction(action)
            }
        }

        @Suppress("LongMethod")
        private fun handleMessageRequestAction(action: ChatListUiAction) {
            when (action) {
                ChatListUiAction.OpenMessageRequests -> {
                    updateState {
                        it.copy(
                            isMessageRequestsVisible = true,
                            selectedMessageRequest = null,
                            messageRequestResult = null,
                        )
                    }
                }

                ChatListUiAction.CloseMessageRequests -> {
                    updateState {
                        it.copy(
                            isMessageRequestsVisible = false,
                            selectedMessageRequest = null,
                            messageRequestResult = null,
                        )
                    }
                }

                ChatListUiAction.BackToMessageRequests -> {
                    updateState {
                        it.copy(
                            selectedMessageRequest = null,
                            messageRequestResult = null,
                        )
                    }
                }

                is ChatListUiAction.SelectMessageRequest -> {
                    val selected =
                        mutableUiState.value.messageRequests.firstOrNull {
                            it.senderMailboxId == action.senderMailboxId
                        }
                    updateState {
                        it.copy(selectedMessageRequest = selected, messageRequestResult = null)
                    }
                }

                is ChatListUiAction.AcceptMessageRequest -> {
                    performMessageRequestAction(MessageRequestAction.Accepted) {
                        acceptMessageRequest(it, action.displayName)
                    }
                }

                ChatListUiAction.DeclineMessageRequest -> {
                    performMessageRequestAction(MessageRequestAction.Declined, declineMessageRequest::invoke)
                }

                ChatListUiAction.DeclineAllMessageRequests -> {
                    viewModelScope.launch {
                        if (declineAllMessageRequests() == MessageRequestResult.Declined) {
                            completeMessageRequestAction(MessageRequestAction.DeclinedAll)
                        } else {
                            updateState {
                                it.copy(messageRequestResult = MessageRequestUiResult.ActionFailed)
                            }
                        }
                    }
                }

                ChatListUiAction.BlockMessageRequest -> {
                    performMessageRequestAction(MessageRequestAction.Blocked, blockMessageRequest::invoke)
                }

                ChatListUiAction.DismissMessageRequestResult -> {
                    updateState { it.copy(messageRequestResult = null) }
                }

                else -> {}
            }
        }

        private fun performMessageRequestAction(
            completedAction: MessageRequestAction,
            operation: suspend (MailboxId) -> MessageRequestResult,
        ) {
            val request = mutableUiState.value.selectedMessageRequest ?: return
            viewModelScope.launch {
                val result = operation(request.senderMailboxId)
                when (result) {
                    is MessageRequestResult.Accepted -> {
                        completeMessageRequestAction(completedAction)
                    }

                    MessageRequestResult.Declined,
                    MessageRequestResult.Blocked,
                    -> {
                        completeMessageRequestAction(completedAction)
                    }

                    MessageRequestResult.RequiresInvite -> {
                        updateState { it.copy(messageRequestResult = MessageRequestUiResult.RequiresInvite) }
                    }

                    MessageRequestResult.IdentityChanged -> {
                        updateState { it.copy(messageRequestResult = MessageRequestUiResult.IdentityChanged) }
                    }

                    MessageRequestResult.ConflictingDeliveryKey -> {
                        updateState {
                            it.copy(messageRequestResult = MessageRequestUiResult.ConflictingDeliveryKey)
                        }
                    }

                    MessageRequestResult.NotFound,
                    MessageRequestResult.PersistenceFailure,
                    -> {
                        updateState { it.copy(messageRequestResult = MessageRequestUiResult.ActionFailed) }
                    }
                }
            }
        }

        private suspend fun completeMessageRequestAction(action: MessageRequestAction) {
            updateState {
                it.copy(
                    isMessageRequestsVisible = false,
                    selectedMessageRequest = null,
                    messageRequestResult = null,
                )
            }
            eventChannel.send(ChatListUiEvent.MessageRequestActionCompleted(action))
        }

        private fun toggleFab() {
            mutableUiState.value =
                mutableUiState.value.copy(isFabExpanded = !mutableUiState.value.isFabExpanded)
        }

        private fun openAddContact(action: ChatListUiAction.AddContact) {
            mutableUiState.value = mutableUiState.value.copy(isFabExpanded = false)
            viewModelScope.launch { eventChannel.send(ChatListUiEvent.OpenAddContact(action.tab)) }
        }

        private fun openSettings() {
            viewModelScope.launch { eventChannel.send(ChatListUiEvent.OpenSettings) }
        }

        private fun openConversation(action: ChatListUiAction.OpenConversation) {
            viewModelScope.launch {
                eventChannel.send(
                    ChatListUiEvent.OpenConversation(action.contactId, action.transitionOrigin),
                )
            }
        }

        private fun handleConversationAction(action: ChatListUiAction) {
            when (action) {
                is ChatListUiAction.ShowConversationActions -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            selectedConversation = action.conversation,
                            isConversationActionsVisible = true,
                            isBlockConfirmationVisible = false,
                            isDeleteConfirmationVisible = false,
                            removeContactOnDelete = false,
                        )
                }

                ChatListUiAction.DismissConversationActions -> {
                    updateState { it.copy(isConversationActionsVisible = false) }
                }

                ChatListUiAction.TogglePinned -> {
                    updateSelectedConversation { selected ->
                        setChatPinned(selected.conversationId, !selected.pinned)
                    }
                }

                ChatListUiAction.ToggleMuted -> {
                    updateSelectedConversation { selected ->
                        setChatMuted(selected.conversationId, !selected.isMuted)
                    }
                }

                ChatListUiAction.RequestBlock,
                ChatListUiAction.DismissBlockConfirmation,
                ChatListUiAction.ConfirmBlock,
                ChatListUiAction.Unblock,
                -> {
                    handleBlockAction(action)
                }

                ChatListUiAction.RequestDelete,
                ChatListUiAction.DismissDeleteConfirmation,
                is ChatListUiAction.SetRemoveContactOnDelete,
                ChatListUiAction.ConfirmDelete,
                -> {
                    handleDeleteAction(action)
                }

                else -> {}
            }
        }

        private fun handleBlockAction(action: ChatListUiAction) {
            when (action) {
                ChatListUiAction.RequestBlock -> {
                    updateState {
                        it.copy(isConversationActionsVisible = false, isBlockConfirmationVisible = true)
                    }
                }

                ChatListUiAction.DismissBlockConfirmation -> {
                    updateState { it.copy(isBlockConfirmationVisible = false) }
                }

                ChatListUiAction.ConfirmBlock -> {
                    updateSelectedConversation { selected ->
                        setChatBlocked(selected.contactId, true)
                    }
                }

                ChatListUiAction.Unblock -> {
                    updateSelectedConversation { selected ->
                        setChatBlocked(selected.contactId, false)
                    }
                }

                else -> {}
            }
        }

        private fun handleDeleteAction(action: ChatListUiAction) {
            when (action) {
                ChatListUiAction.RequestDelete -> {
                    updateState {
                        it.copy(
                            isConversationActionsVisible = false,
                            isDeleteConfirmationVisible = true,
                            removeContactOnDelete = false,
                        )
                    }
                }

                ChatListUiAction.DismissDeleteConfirmation -> {
                    updateState { it.copy(isDeleteConfirmationVisible = false) }
                }

                is ChatListUiAction.SetRemoveContactOnDelete -> {
                    updateState { it.copy(removeContactOnDelete = action.remove) }
                }

                ChatListUiAction.ConfirmDelete -> {
                    deleteSelectedConversation()
                }

                else -> {}
            }
        }

        private fun toggleSearch() {
            val expanded = !mutableUiState.value.searchExpanded
            mutableUiState.value =
                mutableUiState.value.copy(
                    searchExpanded = expanded,
                    searchQuery = if (expanded) mutableUiState.value.searchQuery else "",
                )
        }

        private fun updateSearchQuery(value: String) {
            mutableUiState.value = mutableUiState.value.copy(searchQuery = value)
        }

        private fun closeSearch() {
            mutableUiState.value = mutableUiState.value.copy(searchExpanded = false, searchQuery = "")
        }

        private fun applyFilteredConversations(filtered: List<ConversationSummary>) {
            mutableUiState.value =
                mutableUiState.value.copy(
                    pinnedConversations = filtered.filter(ConversationSummary::pinned),
                    recentConversations = filtered.filterNot(ConversationSummary::pinned),
                )
        }

        private fun updateState(transform: (ChatListUiState) -> ChatListUiState) {
            mutableUiState.value = transform(mutableUiState.value)
        }

        private fun updateSelectedConversation(update: suspend (ConversationSummary) -> Boolean) {
            val selected = mutableUiState.value.selectedConversation ?: return
            viewModelScope.launch {
                if (update(selected)) {
                    updateState {
                        it.copy(
                            selectedConversation = null,
                            isConversationActionsVisible = false,
                            isBlockConfirmationVisible = false,
                            isDeleteConfirmationVisible = false,
                        )
                    }
                } else {
                    updateState { it.copy(error = ChatListError.ActionFailed) }
                }
            }
        }

        private fun deleteSelectedConversation() {
            val state = mutableUiState.value
            val selected = state.selectedConversation ?: return
            viewModelScope.launch {
                if (
                    deleteChat(
                        selected.conversationId,
                        selected.contactId,
                        state.removeContactOnDelete,
                    )
                ) {
                    updateState {
                        it.copy(
                            selectedConversation = null,
                            isConversationActionsVisible = false,
                            isDeleteConfirmationVisible = false,
                            removeContactOnDelete = false,
                        )
                    }
                } else {
                    updateState { it.copy(error = ChatListError.ActionFailed) }
                }
            }
        }
    }
