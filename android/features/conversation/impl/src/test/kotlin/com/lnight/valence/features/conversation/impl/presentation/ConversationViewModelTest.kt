package com.lnight.valence.features.conversation.impl.presentation

import com.lnight.valence.core.common.AppResult
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationDetail
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.IdentityChangeConfirmation
import com.lnight.valence.core.model.IdentityChangeConfirmationResult
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.ScannedSafetyNumberVerificationResult
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.StagedAttachment
import com.lnight.valence.core.model.UploadedAttachment
import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.model.VoiceMemoRecording
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.model.VoiceMemoRepository
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.ConversationMutationResult
import com.lnight.valence.core.model.repository.ConversationRepository
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import com.lnight.valence.core.model.repository.MessageRetryResult
import com.lnight.valence.core.model.repository.SessionRepository
import com.lnight.valence.features.conversation.impl.domain.AcceptChangedIdentityUseCase
import com.lnight.valence.features.conversation.impl.domain.CopyAttachmentForExternalUseCase
import com.lnight.valence.features.conversation.impl.domain.DeleteConversationUseCase
import com.lnight.valence.features.conversation.impl.domain.DeleteMessageLocallyUseCase
import com.lnight.valence.features.conversation.impl.domain.LoadSafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.MarkConversationReadUseCase
import com.lnight.valence.features.conversation.impl.domain.ObserveConversationAttachmentsUseCase
import com.lnight.valence.features.conversation.impl.domain.ObserveConversationDetailUseCase
import com.lnight.valence.features.conversation.impl.domain.RenameContactUseCase
import com.lnight.valence.features.conversation.impl.domain.RetryMessageUseCase
import com.lnight.valence.features.conversation.impl.domain.SendAttachmentFromUriUseCase
import com.lnight.valence.features.conversation.impl.domain.SendAttachmentUseCase
import com.lnight.valence.features.conversation.impl.domain.SendMessageUseCase
import com.lnight.valence.features.conversation.impl.domain.SendVoiceMemoUseCase
import com.lnight.valence.features.conversation.impl.domain.SetConversationBlockedUseCase
import com.lnight.valence.features.conversation.impl.domain.SetConversationMutedUseCase
import com.lnight.valence.features.conversation.impl.domain.VerifySafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.VerifyScannedSafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoPlaybackUseCase
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoRecordingUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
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
class ConversationViewModelTest {
    private val dispatcher: TestDispatcher = StandardTestDispatcher()
    private var markReadCalls = 0

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun safetyNumberTabSelectionUpdatesUiState() =
        runTest {
            val viewModel = viewModel()
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(
                ConversationUiAction.SelectSafetyNumberTab(SafetyNumberTab.ScanCode),
            )

            assertEquals(
                SafetyNumberTab.ScanCode,
                viewModel.uiState.value.safetyNumber.selectedTab,
            )
        }

    @Test
    fun mismatchPausesSafetyQrScanning() =
        runTest {
            val viewModel =
                viewModel(
                    scannedResult = ScannedSafetyNumberVerificationResult.Mismatch,
                )
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(
                ConversationUiAction.ScannedSafetyPayload("VALENCE-SN:v1:c2Nhbm5lZA"),
            )
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.safetyNumber.scanState
                    is SafetyNumberScanState.Mismatch,
            )
            viewModel.onAction(ConversationUiAction.ScanAgain)
            assertTrue(
                viewModel.uiState.value.safetyNumber.scanState
                    is SafetyNumberScanState.Active,
            )
        }

    @Test
    fun invalidSafetyQrFormatShowsInvalidState() =
        runTest {
            val viewModel =
                viewModel(
                    scannedResult = ScannedSafetyNumberVerificationResult.InvalidFormat,
                )
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(
                ConversationUiAction.ScannedSafetyPayload("valence://invite/v1"),
            )
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.safetyNumber.scanState
                    is SafetyNumberScanState.InvalidFormat,
            )
        }

    @Test
    fun loadingConversationEmitsContactAndEmptyMessages() =
        runTest {
            val viewModel = viewModel()
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            assertEquals(
                "Maya",
                viewModel.uiState.value.contact
                    ?.displayName,
            )
            assertTrue(
                viewModel.uiState.value.messages
                    .isEmpty(),
            )
            assertFalse(viewModel.uiState.value.isLoading)
        }

    @Test
    fun sendIsBlockedWhenMessagingIsPaused() =
        runTest {
            val viewModel = viewModel(ContactTrustState.CHANGED, hasStaleDeliveryKey = true)
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            testScheduler.runCurrent()
            viewModel.onAction(ConversationUiAction.UpdateComposerText("Hello"))
            viewModel.onAction(ConversationUiAction.SendMessage)
            advanceUntilIdle()

            assertEquals("Hello", viewModel.uiState.value.composerText)
            assertTrue(viewModel.uiState.value.isMessagingPaused)
        }

    @Test
    fun successfulSendsShowTheQueuedSnackbarOnlyForTheFirstOutboundMessage() =
        runTest {
            val viewModel = viewModel()
            val events = mutableListOf<ConversationUiEvent>()
            backgroundScope.launch { viewModel.events.collect(events::add) }
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            listOf("First message", "Second message").forEach { message ->
                viewModel.onAction(ConversationUiAction.UpdateComposerText(message))
                viewModel.onAction(ConversationUiAction.SendMessage)
                advanceUntilIdle()
            }

            assertEquals(
                1,
                events.count {
                    it == ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued)
                },
            )
        }

    @Test
    fun viewingConversationMarksInboundMessagesRead() =
        runTest {
            val viewModel = viewModel(unreadCount = 1)
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            assertEquals(1, markReadCalls)
        }

    @Test
    fun startReplyIgnoresPendingAndFailedMessages() =
        runTest {
            val message =
                Message(
                    id = MessageId("message-1"),
                    conversationId = ConversationId("conversation-1"),
                    direction = MessageDirection.Outbound,
                    status = MessageStatus.Pending,
                    kind = MessageKind.Text,
                    body = "Unsent",
                    replyToId = null,
                    sentAtMillis = 1L,
                    serverSeq = null,
                    serverTsMillis = null,
                    receivedAtMillis = null,
                    createdAtMillis = 1L,
                )

            listOf(MessageStatus.Pending, MessageStatus.Failed).forEach { status ->
                val viewModel = viewModel(messages = listOf(message.copy(status = status)))
                viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
                advanceUntilIdle()

                viewModel.onAction(ConversationUiAction.StartReply(message.id))

                assertEquals(null, viewModel.uiState.value.replyTo)
            }

            val sentViewModel = viewModel(messages = listOf(message.copy(status = MessageStatus.Sent)))
            sentViewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()
            sentViewModel.onAction(ConversationUiAction.StartReply(message.id))

            assertEquals(
                message.id,
                sentViewModel.uiState.value.replyTo
                    ?.id,
            )
        }

    @Suppress("LongMethod")
    private fun viewModel(
        trustState: ContactTrustState = ContactTrustState.VERIFIED,
        hasStaleDeliveryKey: Boolean = false,
        unreadCount: Int = 0,
        messages: List<Message> = emptyList(),
        scannedResult: ScannedSafetyNumberVerificationResult =
            ScannedSafetyNumberVerificationResult.NotVerifiable,
    ): ConversationViewModel {
        val contact =
            Contact(
                id = ContactId("contact-1"),
                mailboxId = MailboxId("mbx_test"),
                displayName = "Maya",
                createdAtMillis = 1L,
                trustState = trustState,
            )
        val detail =
            ConversationDetail(
                contact = contact,
                conversation =
                    if (unreadCount > 0) {
                        Conversation(
                            id = ConversationId("conversation-1"),
                            contactId = ContactId("contact-1"),
                            lastMessageId = null,
                            lastMessageAtMillis = null,
                            unreadCount = unreadCount,
                            pinned = false,
                            mutedUntilMillis = null,
                        )
                    } else {
                        null
                    },
                messages = messages,
                hasStaleDeliveryKey = hasStaleDeliveryKey,
            )
        val conversationRepository =
            object : ConversationRepository {
                override fun observeConversations(): Flow<List<com.lnight.valence.core.model.Conversation>> =
                    flowOf(emptyList())

                override fun observeConversation(conversationId: ConversationId) = flowOf(null)

                override fun observeConversationDetail(contactId: ContactId): Flow<ConversationDetail?> = flowOf(detail)

                override fun observeSummaries(): Flow<List<com.lnight.valence.core.model.ConversationSummary>> =
                    flowOf(emptyList())

                override suspend fun markConversationRead(conversationId: ConversationId) =
                    if (unreadCount > 0) {
                        markReadCalls += 1
                        ConversationMutationResult.Updated
                    } else {
                        ConversationMutationResult.NotFound
                    }
            }
        val messageRepository =
            object : MessageRepository {
                override suspend fun enqueue(
                    contactId: ContactId,
                    message: Message,
                ): MessageEnqueueResult = MessageEnqueueResult.Enqueued(message)

                override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> = flowOf(emptyList())

                override suspend fun findMessage(messageId: MessageId) = null

                override suspend fun retryMessage(messageId: MessageId) = MessageRetryResult.NotFailed
            }
        val sessionRepository =
            object : SessionRepository {
                override suspend fun ensureSession(contactId: ContactId) = SessionSetupResult.AlreadyEstablished

                override suspend fun safetyNumber(contactId: ContactId) = ContactSafetyNumberResult.IdentityUnavailable

                override suspend fun confirmIdentityChange(
                    contactId: ContactId,
                    confirmation: IdentityChangeConfirmation,
                ) = IdentityChangeConfirmationResult.NoPendingIdentity

                override suspend fun verifyScannedSafetyNumber(
                    contactId: ContactId,
                    scannedPayload: String,
                ) = scannedResult
            }
        val contactRepository =
            object : ContactRepository {
                override fun observeContacts(): Flow<List<Contact>> = flowOf(emptyList())

                override suspend fun findContact(contactId: ContactId) = contact

                override suspend fun previewInvite(invite: String) =
                    com.lnight.valence.core.model.ContactInvitePreviewResult.InvalidInvite

                override suspend fun importInvite(
                    invite: String,
                    displayNameOverride: String?,
                ) = com.lnight.valence.core.model.ContactImportResult.InvalidInvite

                override suspend fun verifyTofuSafetyNumber(contactId: ContactId) =
                    com.lnight.valence.core.model.ContactSafetyNumberVerificationResult.Verified
            }
        val clock =
            object : Clock {
                override fun nowMillis() = 1_000L
            }
        val idGenerator =
            object : IdGenerator {
                override fun newMessageId() = MessageId("message-1")

                override fun newConversationId() = ConversationId("conversation-1")
            }

        val observeDetail = ObserveConversationDetailUseCase(conversationRepository)
        val send = SendMessageUseCase(messageRepository, idGenerator, clock)
        val attachmentTransfer =
            object : AttachmentTransferRepository {
                override fun observeConversation(conversationId: ConversationId): Flow<List<AttachmentPresentation>> =
                    emptyFlow()

                override suspend fun stageSource(uri: String): Result<StagedAttachment> =
                    Result.failure(UnsupportedOperationException())

                override suspend fun upload(
                    sourcePath: String,
                    fileName: String?,
                    contentType: String,
                    durationMs: Long?,
                    waveform: List<Int>?,
                ): Result<UploadedAttachment> = Result.failure(UnsupportedOperationException())

                override suspend fun downloadPending(): Result<Unit> = Result.success(Unit)

                override suspend fun copyForExternalUse(localPath: String): Result<String> =
                    Result.failure(UnsupportedOperationException())

                override suspend fun deleteStagedFile(filePath: String) = Unit

                override suspend fun deleteTemporarySource(filePath: String) = Unit

                override suspend fun deleteCachedFile(filePath: String) = Unit
            }
        val sendAttachment = SendAttachmentUseCase(attachmentTransfer, messageRepository, idGenerator, clock)
        val voiceMemoRepository =
            object : VoiceMemoRepository {
                override val recordingState =
                    MutableStateFlow<VoiceMemoRecordingState>(VoiceMemoRecordingState.Idle)
                override val playerState = MutableStateFlow(VoiceMemoPlayerState())

                override suspend fun startRecording(): Result<Unit> = Result.success(Unit)

                override suspend fun pauseRecording(): Result<Unit> = Result.success(Unit)

                override suspend fun resumeRecording(): Result<Unit> = Result.success(Unit)

                override suspend fun stopRecording(): Result<VoiceMemoRecording> =
                    Result.failure(UnsupportedOperationException())

                override suspend fun cancelRecording() = Unit

                override suspend fun play(filePath: String): Result<Unit> = Result.success(Unit)

                override suspend fun pause() = Unit

                override suspend fun seekTo(positionMs: Int) = Unit

                override suspend fun cycleSpeed(): Result<Float> = Result.success(1f)

                override suspend fun releasePlayer() = Unit
            }
        val retry = RetryMessageUseCase(messageRepository)
        val loadSafety = LoadSafetyNumberUseCase(sessionRepository)
        val verifySafety = VerifySafetyNumberUseCase(contactRepository, sessionRepository)
        val verifyScannedSafety =
            VerifyScannedSafetyNumberUseCase(sessionRepository)
        val acceptChanged = AcceptChangedIdentityUseCase(sessionRepository)
        return ConversationViewModel(
            observeDetail,
            send,
            retry,
            loadSafety,
            verifySafety,
            verifyScannedSafety,
            acceptChanged,
            MarkConversationReadUseCase(conversationRepository),
            SetConversationMutedUseCase(conversationRepository),
            SetConversationBlockedUseCase(contactRepository),
            DeleteConversationUseCase(conversationRepository, contactRepository),
            RenameContactUseCase(contactRepository),
            DeleteMessageLocallyUseCase(messageRepository),
            ObserveConversationAttachmentsUseCase(attachmentTransfer),
            SendAttachmentFromUriUseCase(attachmentTransfer, sendAttachment),
            SendVoiceMemoUseCase(sendAttachment, attachmentTransfer),
            VoiceMemoRecordingUseCase(voiceMemoRepository),
            VoiceMemoPlaybackUseCase(voiceMemoRepository),
            CopyAttachmentForExternalUseCase(attachmentTransfer),
        )
    }
}
