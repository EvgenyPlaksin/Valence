package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ConnectionState
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.repository.BackgroundSyncResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.InboundConnectionController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChatListUseCasesTest {
    @Test
    fun `chat list observation exposes repository summaries`() =
        runTest {
            val summary = summary("Maya")
            val repository = FakeConversationRepository(listOf(summary))

            val observed = ObserveChatListUseCase(repository)().first()

            assertEquals(listOf(summary), observed)
        }

    @Test
    fun `search filters contact names without changing source order`() {
        val source = listOf(summary("Maya"), summary("Riley"), summary("Maya Chen"))

        val filtered = FilterChatListUseCase()(source, "  maya ")

        assertEquals(listOf(source[0], source[2]), filtered)
    }

    @Test
    fun `connection observation exposes existing controller state`() {
        val state = MutableStateFlow<ConnectionState>(ConnectionState.Connected)
        val observed = ObserveConnectionStateUseCase(FakeConnectionController(state))()

        assertSame(state, observed)
    }

    @Test
    fun `invite parsing and import delegate to contact repository`() =
        runTest {
            val preview =
                ContactInvitePreview(
                    mailboxId = MailboxId("mbx_preview"),
                    displayName = "Riley",
                    isExistingContact = true,
                )
            val repository =
                FakeContactRepository(
                    preview = ContactInvitePreviewResult.Available(preview),
                    imported = ContactImportResult.Updated(ContactId("contact"), 1),
                )

            assertEquals(ContactInvitePreviewResult.Available(preview), ParseContactInviteUseCase(repository)("invite"))
            assertEquals(
                ContactImportResult.Updated(ContactId("contact"), 1),
                ImportContactInviteUseCase(repository)("invite", "R"),
            )
            assertEquals("invite", repository.previewedInvite)
            assertEquals("invite", repository.importedInvite)
            assertEquals("R", repository.displayNameOverride)
        }

    private fun summary(name: String) =
        ConversationSummary(
            conversationId = ConversationId("conversation-$name"),
            contactId = ContactId("contact-$name"),
            contactDisplayName = name,
            contactTrustState = ContactTrustState.TOFU,
            lastMessageAtMillis = null,
            lastMessageKind = null,
            lastMessagePreview = null,
            unreadCount = 0,
            pinned = false,
            mutedUntilMillis = null,
            hasStaleDeliveryKey = false,
            avatarStyleKey = name.hashCode(),
        )

    private class FakeConversationRepository(
        private val summaries: List<ConversationSummary>,
    ) : ConversationRepository {
        override fun observeConversations() = emptyFlow<List<com.lnight.valence.core.model.Conversation>>()

        override fun observeConversation(conversationId: ConversationId) =
            emptyFlow<com.lnight.valence.core.model.Conversation?>()

        override fun observeSummaries(): Flow<List<ConversationSummary>> = kotlinx.coroutines.flow.flowOf(summaries)
    }

    private class FakeConnectionController(
        override val state: StateFlow<ConnectionState>,
    ) : InboundConnectionController {
        override fun start() = Unit

        override fun stop() = Unit

        override fun setForegroundLease(active: Boolean) = Unit

        override fun setPersistentLease(active: Boolean) = Unit

        override fun setNetworkAvailable(available: Boolean) = Unit

        override suspend fun runBackgroundSync(drainAfterCatchUp: suspend () -> Unit) = BackgroundSyncResult.TimedOut
    }

    private class FakeContactRepository(
        private val preview: ContactInvitePreviewResult,
        private val imported: ContactImportResult,
    ) : ContactRepository {
        var previewedInvite: String? = null
        var importedInvite: String? = null
        var displayNameOverride: String? = null

        override fun observeContacts() = emptyFlow<List<com.lnight.valence.core.model.Contact>>()

        override suspend fun findContact(contactId: ContactId) = null

        override suspend fun previewInvite(invite: String): ContactInvitePreviewResult {
            previewedInvite = invite
            return preview
        }

        override suspend fun importInvite(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult {
            importedInvite = invite
            this.displayNameOverride = displayNameOverride
            return imported
        }
    }
}
