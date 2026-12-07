package com.lnight.valence.features.chatlist.impl.presentation

import androidx.lifecycle.ViewModelStore
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.UnknownSenderMessageRequestRepository
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.domain.FilterChatListUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveChatListUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveConnectionStateUseCase
import com.lnight.valence.features.chatlist.impl.domain.ObserveUnknownSenderRequestCountUseCase
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModelTest {
    private val dispatcher: TestDispatcher = StandardTestDispatcher()
    private val viewModelStore = ViewModelStore()

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        viewModelStore.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `chat list filters names and observes connection transitions`() =
        runTest(dispatcher) {
            val conversations =
                listOf(
                    summary("Maya", true),
                    summary("Riley", false),
                )
            val repository = FakeConversationRepository(conversations)
            val connectionController = FakeConnectionController()
            val viewModel = viewModel(repository, connectionController)
            viewModelStore.put("chat-list", viewModel)
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.pinnedConversations.size)
            assertEquals(1, viewModel.uiState.value.recentConversations.size)

            viewModel.onAction(ChatListUiAction.ToggleSearch)
            viewModel.onAction(ChatListUiAction.UpdateSearchQuery("maya"))
            advanceUntilIdle()

            assertEquals(
                listOf("Maya"),
                viewModel.uiState.value.pinnedConversations
                    .map { it.contactDisplayName },
            )
            assertTrue(
                viewModel.uiState.value.recentConversations
                    .isEmpty(),
            )

            connectionController.mutableState.value = ConnectionState.Connected
            advanceUntilIdle()

            assertEquals(ConnectionState.Connected, viewModel.uiState.value.connectionState)
        }

    @Test
    fun `fab actions emit typed one shot navigation events`() =
        runTest(dispatcher) {
            val contactId = ContactId("contact-one")
            val viewModel = viewModel(FakeConversationRepository(emptyList()), FakeConnectionController())
            viewModelStore.put("chat-list", viewModel)
            advanceUntilIdle()
            val event = async { viewModel.events.first() }

            viewModel.onAction(ChatListUiAction.ToggleFab)
            assertTrue(viewModel.uiState.value.isFabExpanded)
            viewModel.onAction(ChatListUiAction.AddContact(AddContactTab.Paste))
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isFabExpanded)
            assertEquals(ChatListUiEvent.OpenAddContact(AddContactTab.Paste), event.await())

            val conversationEvent = async { viewModel.events.first() }
            val transitionOrigin = ConversationTransitionOrigin(12f, 200f, 400f, 276f, 24f)
            viewModel.onAction(ChatListUiAction.OpenConversation(contactId, transitionOrigin))
            advanceUntilIdle()
            assertEquals(ChatListUiEvent.OpenConversation(contactId, transitionOrigin), conversationEvent.await())
        }

    @Test
    fun `closing search clears the query`() =
        runTest(dispatcher) {
            val viewModel = viewModel(FakeConversationRepository(emptyList()), FakeConnectionController())
            viewModelStore.put("chat-list", viewModel)
            viewModel.onAction(ChatListUiAction.ToggleSearch)
            viewModel.onAction(ChatListUiAction.UpdateSearchQuery("Maya"))
            viewModel.onAction(ChatListUiAction.CloseSearch)

            assertFalse(viewModel.uiState.value.searchExpanded)
            assertEquals("", viewModel.uiState.value.searchQuery)
        }

    @Test
    fun `chat list observes unknown sender request count changes`() =
        runTest(dispatcher) {
            val requestRepository = FakeUnknownSenderMessageRequestRepository()
            val viewModel =
                viewModel(
                    FakeConversationRepository(emptyList()),
                    FakeConnectionController(),
                    requestRepository,
                )
            viewModelStore.put("chat-list", viewModel)
            advanceUntilIdle()

            assertEquals(0, viewModel.uiState.value.unknownSenderRequestCount)

            requestRepository.count.value = 2
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.unknownSenderRequestCount)
        }

    private fun viewModel(
        repository: FakeConversationRepository,
        connectionController: FakeConnectionController,
        requestRepository: FakeUnknownSenderMessageRequestRepository = FakeUnknownSenderMessageRequestRepository(),
    ) = ChatListViewModel(
        ObserveChatListUseCase(repository),
        ObserveConnectionStateUseCase(connectionController),
        FilterChatListUseCase(),
        ObserveUnknownSenderRequestCountUseCase(requestRepository),
    )

    private fun summary(
        name: String,
        pinned: Boolean,
    ) = ConversationSummary(
        conversationId = ConversationId("conversation-$name"),
        contactId = ContactId("contact-$name"),
        contactDisplayName = name,
        contactTrustState = ContactTrustState.TOFU,
        lastMessageAtMillis = null,
        lastMessageKind = null,
        lastMessagePreview = null,
        unreadCount = 0,
        pinned = pinned,
        mutedUntilMillis = null,
        hasStaleDeliveryKey = false,
        avatarStyleKey = name.hashCode(),
    )

    private class FakeConversationRepository(
        private val summaries: List<ConversationSummary>,
    ) : ConversationRepository {
        override fun observeConversations(): Flow<List<Conversation>> = emptyFlow()

        override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> = emptyFlow()

        override fun observeSummaries(): Flow<List<ConversationSummary>> = MutableStateFlow(summaries)
    }

    private class FakeConnectionController : InboundConnectionController {
        val mutableState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        override val state = mutableState

        override fun start() = Unit

        override fun stop() = Unit
    }

    private class FakeUnknownSenderMessageRequestRepository : UnknownSenderMessageRequestRepository {
        val count = MutableStateFlow(0)

        override fun observeCount(): Flow<Int> = count
    }
}
