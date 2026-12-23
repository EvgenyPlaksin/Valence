package com.lnight.valence.features.chatlist.impl.presentation

import androidx.lifecycle.ViewModelStore
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.MessageRequestRepository
import com.lnight.valence.core.model.repository.MessageRequestResult
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.domain.AcceptImportedMessageRequestUseCase
import com.lnight.valence.features.chatlist.impl.domain.ImportContactInviteUseCase
import com.lnight.valence.features.chatlist.impl.domain.ParseContactInviteUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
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
class AddContactViewModelTest {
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
    fun `invite preview accepts edited nickname and confirms import without creating conversation`() =
        runTest(dispatcher) {
            val repository =
                FakeContactRepository(
                    previewResult =
                        ContactInvitePreviewResult.Available(
                            ContactInvitePreview(
                                mailboxId = MailboxId("mbx_safe_preview"),
                                displayName = "Riley",
                                isExistingContact = true,
                            ),
                        ),
                    importResult = ContactImportResult.Updated(ContactId("contact-riley"), 2),
                )
            val viewModel = viewModel(repository)
            viewModelStore.put("add-contact", viewModel)
            viewModel.onAction(AddContactUiAction.UpdateInviteText("synthetic-invite"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.validation is InviteValidation.Ready)
            assertEquals("Riley", viewModel.uiState.value.displayName)

            viewModel.onAction(AddContactUiAction.UpdateDisplayName("Riley Local"))
            viewModel.onAction(AddContactUiAction.AddContact)
            advanceUntilIdle()

            assertEquals("synthetic-invite", repository.importedInvite)
            assertEquals("Riley Local", repository.displayNameOverride)
            assertEquals(ContactId("contact-riley"), viewModel.uiState.value.importedContactId)
            assertTrue(viewModel.uiState.value.wasUpdated)

            val event = async { viewModel.events.first() }
            viewModel.onAction(AddContactUiAction.StartChat)
            advanceUntilIdle()
            assertEquals(AddContactUiEvent.OpenConversation(ContactId("contact-riley")), event.await())
        }

    @Test
    fun `qr scan reuses invite validation and selects paste tab`() =
        runTest(dispatcher) {
            val repository =
                FakeContactRepository(
                    previewResult = ContactInvitePreviewResult.InvalidInvite,
                    importResult = ContactImportResult.InvalidInvite,
                )
            val viewModel = viewModel(repository)

            viewModel.onAction(AddContactUiAction.QrCodeDetected("scanned-invite"))
            advanceUntilIdle()

            assertEquals(AddContactTab.Paste, viewModel.uiState.value.selectedTab)
            assertEquals("scanned-invite", repository.previewedInvite)
            assertEquals(InviteValidation.InvalidInvite, viewModel.uiState.value.validation)
        }

    @Test
    fun `importing invite accepts matching message request and uses its conversation contact`() =
        runTest(dispatcher) {
            val mailboxId = MailboxId("mbx_safe_preview")
            val requestRepository =
                FakeMessageRequestRepository(
                    requests =
                        listOf(
                            MessageRequestSummary(
                                senderMailboxId = mailboxId,
                                displayName = "Riley",
                                preview = "Hello",
                                receivedAtMillis = 1_000L,
                                messageCount = 1,
                                requiresInvite = false,
                            ),
                        ),
                    acceptResult = MessageRequestResult.Accepted(ContactId("accepted-riley")),
                )
            val contacts =
                FakeContactRepository(
                    previewResult =
                        ContactInvitePreviewResult.Available(
                            ContactInvitePreview(mailboxId, "Riley", isExistingContact = false),
                        ),
                    importResult = ContactImportResult.Added(ContactId("imported-riley")),
                )
            val viewModel = viewModel(contacts, requestRepository)

            viewModel.onAction(AddContactUiAction.UpdateInviteText("synthetic-invite"))
            advanceUntilIdle()
            viewModel.onAction(AddContactUiAction.AddContact)
            advanceUntilIdle()

            assertEquals(mailboxId, requestRepository.acceptedMailboxId)
            assertEquals(null, requestRepository.acceptedDisplayName)
            assertEquals(ContactId("accepted-riley"), viewModel.uiState.value.importedContactId)
            assertEquals(null, viewModel.uiState.value.importFailure)
        }

    @Test
    fun `failed request acceptance is surfaced after contact import`() =
        runTest(dispatcher) {
            val mailboxId = MailboxId("mbx_safe_preview")
            val requestRepository =
                FakeMessageRequestRepository(
                    requests =
                        listOf(
                            MessageRequestSummary(
                                senderMailboxId = mailboxId,
                                displayName = "Riley",
                                preview = "Hello",
                                receivedAtMillis = 1_000L,
                                messageCount = 1,
                                requiresInvite = true,
                            ),
                        ),
                    acceptResult = MessageRequestResult.RequiresInvite,
                )
            val contacts =
                FakeContactRepository(
                    previewResult =
                        ContactInvitePreviewResult.Available(
                            ContactInvitePreview(mailboxId, "Riley", isExistingContact = false),
                        ),
                    importResult = ContactImportResult.Added(ContactId("imported-riley")),
                )
            val viewModel = viewModel(contacts, requestRepository)

            viewModel.onAction(AddContactUiAction.UpdateInviteText("synthetic-invite"))
            advanceUntilIdle()
            viewModel.onAction(AddContactUiAction.AddContact)
            advanceUntilIdle()

            assertEquals(ContactId("imported-riley"), viewModel.uiState.value.importedContactId)
            assertEquals(AddContactError.ImportFailed, viewModel.uiState.value.importFailure)
        }

    @Test
    fun `camera state toggles torch only when hardware supports it`() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    FakeContactRepository(
                        previewResult = ContactInvitePreviewResult.InvalidInvite,
                        importResult = ContactImportResult.InvalidInvite,
                    ),
                )

            viewModel.onAction(AddContactUiAction.ToggleTorch)
            assertFalse(viewModel.uiState.value.torchEnabled)
            viewModel.onAction(AddContactUiAction.TorchAvailabilityChanged(true))
            viewModel.onAction(AddContactUiAction.ToggleTorch)
            assertTrue(viewModel.uiState.value.torchEnabled)
            viewModel.onAction(AddContactUiAction.CameraPermissionChanged(false))
            assertEquals(CameraPermissionState.Denied, viewModel.uiState.value.cameraPermission)
        }

    @Test
    fun `camera permission grant recovers scanner state after a denied or unavailable state`() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    FakeContactRepository(
                        previewResult = ContactInvitePreviewResult.InvalidInvite,
                        importResult = ContactImportResult.InvalidInvite,
                    ),
                )

            viewModel.onAction(AddContactUiAction.CameraUnavailable)
            viewModel.onAction(AddContactUiAction.CameraPermissionChanged(true))

            assertEquals(CameraPermissionState.Granted, viewModel.uiState.value.cameraPermission)
            assertEquals(null, viewModel.uiState.value.cameraFailure)

            viewModel.onAction(AddContactUiAction.CameraPermissionChanged(false))
            viewModel.onAction(AddContactUiAction.CameraPermissionChanged(true))

            assertEquals(CameraPermissionState.Granted, viewModel.uiState.value.cameraPermission)
            assertEquals(null, viewModel.uiState.value.cameraFailure)
        }

    private fun viewModel(
        repository: FakeContactRepository,
        messageRequestRepository: FakeMessageRequestRepository = FakeMessageRequestRepository(),
    ) = AddContactViewModel(
        ParseContactInviteUseCase(repository),
        ImportContactInviteUseCase(repository),
        AcceptImportedMessageRequestUseCase(messageRequestRepository),
    )

    private class FakeContactRepository(
        private val previewResult: ContactInvitePreviewResult,
        private val importResult: ContactImportResult,
    ) : ContactRepository {
        var previewedInvite: String? = null
        var importedInvite: String? = null
        var displayNameOverride: String? = null

        override fun observeContacts(): Flow<List<Contact>> = emptyFlow()

        override suspend fun findContact(contactId: ContactId): Contact? = null

        override suspend fun previewInvite(invite: String): ContactInvitePreviewResult {
            previewedInvite = invite
            return previewResult
        }

        override suspend fun importInvite(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult {
            importedInvite = invite
            this.displayNameOverride = displayNameOverride
            return importResult
        }
    }

    private class FakeMessageRequestRepository(
        private val requests: List<MessageRequestSummary> = emptyList(),
        private val acceptResult: MessageRequestResult = MessageRequestResult.NotFound,
    ) : MessageRequestRepository {
        var acceptedMailboxId: MailboxId? = null
        var acceptedDisplayName: String? = null

        override fun observeRequests(): Flow<List<MessageRequestSummary>> = flowOf(requests)

        override suspend fun accept(
            senderMailboxId: MailboxId,
            displayName: String?,
        ): MessageRequestResult {
            acceptedMailboxId = senderMailboxId
            acceptedDisplayName = displayName
            return acceptResult
        }

        override suspend fun decline(senderMailboxId: MailboxId): MessageRequestResult = MessageRequestResult.Declined

        override suspend fun declineAll(): MessageRequestResult = MessageRequestResult.Declined

        override suspend fun block(senderMailboxId: MailboxId): MessageRequestResult = MessageRequestResult.Blocked
    }
}
