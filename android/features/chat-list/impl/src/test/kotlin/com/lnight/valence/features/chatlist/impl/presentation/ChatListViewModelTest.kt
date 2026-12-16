package com.lnight.valence.features.chatlist.impl.presentation

import androidx.lifecycle.ViewModelStore
import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.model.repository.BackgroundSyncResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationMutationResult
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.InboundConnectionController
import com.lnight.valence.core.model.repository.MessageRequestRepository
import com.lnight.valence.core.model.repository.MessageRequestResult
import com.lnight.valence.core.model.repository.UnknownSenderMessageRequestRepository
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
import com.lnight.valence.features.conversation.api.ConversationTransitionOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

    @Test
    fun `accepting request uses chosen name and returns to chats`() =
        runTest(dispatcher) {
            val repository = FakeMessageRequestRepository()
            repository.requests.value = listOf(messageRequestSummary())
            repository.acceptResult = MessageRequestResult.Accepted(ContactId("accepted-contact"))
            val viewModel =
                viewModel(
                    FakeConversationRepository(emptyList()),
                    FakeConnectionController(),
                    messageRequestRepository = repository,
                )
            viewModelStore.put("chat-list", viewModel)
            advanceUntilIdle()
            viewModel.onAction(ChatListUiAction.OpenMessageRequests)
            viewModel.onAction(
                ChatListUiAction.SelectMessageRequest(MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")),
            )
            val completion = async { viewModel.events.first() }

            viewModel.onAction(ChatListUiAction.AcceptMessageRequest("Contact name"))
            advanceUntilIdle()

            assertEquals("Contact name", repository.acceptedDisplayName)
            assertFalse(viewModel.uiState.value.isMessageRequestsVisible)
            assertEquals(
                ChatListUiEvent.MessageRequestActionCompleted(MessageRequestAction.Accepted),
                completion.await(),
            )
        }

    @Test
    fun `declining all returns to chats after repository success`() =
        runTest(dispatcher) {
            val repository =
                FakeMessageRequestRepository().apply {
                    declineAllResult = MessageRequestResult.Declined
                }
            val viewModel =
                viewModel(
                    FakeConversationRepository(emptyList()),
                    FakeConnectionController(),
                    messageRequestRepository = repository,
                )
            viewModelStore.put("chat-list", viewModel)
            advanceUntilIdle()
            viewModel.onAction(ChatListUiAction.OpenMessageRequests)
            val completion = async { viewModel.events.first() }

            viewModel.onAction(ChatListUiAction.DeclineAllMessageRequests)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isMessageRequestsVisible)
            assertEquals(
                ChatListUiEvent.MessageRequestActionCompleted(MessageRequestAction.DeclinedAll),
                completion.await(),
            )
        }

    @Test
    fun `conversation action toggles pin state through repository`() =
        runTest(dispatcher) {
            val conversation = summary("Maya", false)
            val repository = FakeConversationRepository(listOf(conversation))
            val viewModel = viewModel(repository, FakeConnectionController())
            viewModelStore.put("chat-list", viewModel)
            advanceUntilIdle()

            viewModel.onAction(ChatListUiAction.ShowConversationActions(conversation))
            viewModel.onAction(ChatListUiAction.TogglePinned)
            advanceUntilIdle()

            assertEquals(conversation.conversationId to true, repository.lastPinnedUpdate)
            assertEquals(null, viewModel.uiState.value.selectedConversation)
        }

    private fun viewModel(
        repository: FakeConversationRepository,
        connectionController: FakeConnectionController,
        requestRepository: FakeUnknownSenderMessageRequestRepository = FakeUnknownSenderMessageRequestRepository(),
        messageRequestRepository: FakeMessageRequestRepository = FakeMessageRequestRepository(),
    ) = ChatListViewModel(
        ObserveChatListUseCase(repository),
        ObserveConnectionStateUseCase(connectionController),
        FilterChatListUseCase(),
        ObserveUnknownSenderRequestCountUseCase(requestRepository),
        ObserveMessageRequestsUseCase(messageRequestRepository),
        AcceptMessageRequestUseCase(messageRequestRepository),
        DeclineMessageRequestUseCase(messageRequestRepository),
        DeclineAllMessageRequestsUseCase(messageRequestRepository),
        BlockMessageRequestUseCase(messageRequestRepository),
        SetChatPinnedUseCase(repository),
        SetChatMutedUseCase(repository),
        SetChatBlockedUseCase(FakeContactRepository()),
        DeleteChatUseCase(repository, FakeContactRepository()),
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

    private fun messageRequestSummary() =
        MessageRequestSummary(
            senderMailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"),
            displayName = null,
            preview = "Hello",
            receivedAtMillis = 1_760_000_000_000L,
            messageCount = 1,
            requiresInvite = false,
        )

    private class FakeConversationRepository(
        private val summaries: List<ConversationSummary>,
    ) : ConversationRepository {
        var lastPinnedUpdate: Pair<ConversationId, Boolean>? = null

        override fun observeConversations(): Flow<List<Conversation>> = emptyFlow()

        override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> = emptyFlow()

        override fun observeSummaries(): Flow<List<ConversationSummary>> = MutableStateFlow(summaries)

        override suspend fun setPinned(
            conversationId: ConversationId,
            pinned: Boolean,
        ): ConversationMutationResult {
            lastPinnedUpdate = conversationId to pinned
            return ConversationMutationResult.Updated
        }
    }

    private class FakeConnectionController : InboundConnectionController {
        val mutableState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        override val state = mutableState

        override fun start() = Unit

        override fun stop() = Unit

        override fun setForegroundLease(active: Boolean) = Unit

        override fun setPersistentLease(active: Boolean) = Unit

        override fun setNetworkAvailable(available: Boolean) = Unit

        override suspend fun runBackgroundSync(drainAfterCatchUp: suspend () -> Unit) = BackgroundSyncResult.TimedOut
    }

    private class FakeUnknownSenderMessageRequestRepository : UnknownSenderMessageRequestRepository {
        val count = MutableStateFlow(0)

        override fun observeCount(): Flow<Int> = count
    }

    private class FakeMessageRequestRepository : MessageRequestRepository {
        val requests = MutableStateFlow<List<MessageRequestSummary>>(emptyList())
        var acceptedDisplayName: String? = null
        var acceptResult: MessageRequestResult = MessageRequestResult.NotFound
        var declineAllResult: MessageRequestResult = MessageRequestResult.NotFound

        override fun observeRequests(): Flow<List<MessageRequestSummary>> = requests

        override suspend fun accept(
            senderMailboxId: MailboxId,
            displayName: String?,
        ): MessageRequestResult {
            acceptedDisplayName = displayName
            return acceptResult
        }

        override suspend fun decline(senderMailboxId: MailboxId) = MessageRequestResult.NotFound

        override suspend fun declineAll() = declineAllResult

        override suspend fun block(senderMailboxId: MailboxId) = MessageRequestResult.NotFound
    }

    private class FakeContactRepository : ContactRepository {
        override fun observeContacts(): Flow<List<Contact>> = emptyFlow()

        override suspend fun findContact(contactId: ContactId): Contact? = null

        override suspend fun previewInvite(invite: String): ContactInvitePreviewResult =
            ContactInvitePreviewResult.InvalidInvite

        override suspend fun importInvite(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult = ContactImportResult.InvalidInvite
    }
}
