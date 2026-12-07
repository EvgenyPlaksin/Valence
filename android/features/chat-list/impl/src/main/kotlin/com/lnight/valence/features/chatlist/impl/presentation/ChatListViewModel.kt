package com.lnight.valence.features.chatlist.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.domain.FilterChatListUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveChatListUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveConnectionStateUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveUnknownSenderRequestCountUseCase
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
                ChatListUiAction.ToggleSearch -> {
                    toggleSearch()
                }

                is ChatListUiAction.UpdateSearchQuery -> {
                    updateSearchQuery(action.value)
                }

                ChatListUiAction.CloseSearch -> {
                    closeSearch()
                }

                ChatListUiAction.ToggleFab -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(isFabExpanded = !mutableUiState.value.isFabExpanded)
                }

                is ChatListUiAction.AddContact -> {
                    mutableUiState.value = mutableUiState.value.copy(isFabExpanded = false)
                    viewModelScope.launch { eventChannel.send(ChatListUiEvent.OpenAddContact(action.tab)) }
                }

                ChatListUiAction.OpenSettings -> {
                    viewModelScope.launch { eventChannel.send(ChatListUiEvent.OpenSettings) }
                }

                is ChatListUiAction.OpenConversation -> {
                    viewModelScope.launch {
                        eventChannel.send(
                            ChatListUiEvent.OpenConversation(action.contactId, action.transitionOrigin),
                        )
                    }
                }

                ChatListUiAction.DismissError -> {
                    mutableUiState.value = mutableUiState.value.copy(error = null)
                }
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
    }
