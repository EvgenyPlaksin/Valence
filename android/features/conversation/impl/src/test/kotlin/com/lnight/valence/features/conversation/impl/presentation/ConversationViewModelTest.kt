package com.lnight.valence.features.conversation.impl.presentation

import androidx.lifecycle.SavedStateHandle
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
import com.lnight.valence.core.model.ImageSendMode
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
import com.lnight.valence.features.conversation.impl.domain.DeleteStagedAttachmentUseCase
import com.lnight.valence.features.conversation.impl.domain.DeleteTemporarySourceUseCase
import com.lnight.valence.features.conversation.impl.domain.LoadImageForViewerUseCase
import com.lnight.valence.features.conversation.impl.domain.LoadSafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.MarkConversationReadUseCase
import com.lnight.valence.features.conversation.impl.domain.ObserveConversationAttachmentsUseCase
import com.lnight.valence.features.conversation.impl.domain.ObserveConversationDetailUseCase
import com.lnight.valence.features.conversation.impl.domain.RenameContactUseCase
import com.lnight.valence.features.conversation.impl.domain.RetryMessageUseCase
import com.lnight.valence.features.conversation.impl.domain.SendAttachmentUseCase
import com.lnight.valence.features.conversation.impl.domain.SendImagesUseCase
import com.lnight.valence.features.conversation.impl.domain.SendMessageUseCase
import com.lnight.valence.features.conversation.impl.domain.SendVoiceMemoUseCase
import com.lnight.valence.features.conversation.impl.domain.SetConversationBlockedUseCase
import com.lnight.valence.features.conversation.impl.domain.SetConversationMutedUseCase
import com.lnight.valence.features.conversation.impl.domain.StageAttachmentSourceUseCase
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
    fun firstQueuedSnackbarIsSuppressedWhenAnInboundMessageAlreadyExists() =
        runTest {
            val inboundMessage =
                Message(
                    id = MessageId("inbound-message"),
                    conversationId = ConversationId("conversation-1"),
                    direction = MessageDirection.Inbound,
                    status = MessageStatus.Delivered,
                    kind = MessageKind.Text,
                    body = "Earlier incoming message",
                    replyToId = null,
                    sentAtMillis = 1L,
                    serverSeq = 1L,
                    serverTsMillis = 1L,
                    receivedAtMillis = 1L,
                    createdAtMillis = 1L,
                )
            val viewModel = viewModel(messages = listOf(inboundMessage))
            val events = mutableListOf<ConversationUiEvent>()
            backgroundScope.launch { viewModel.events.collect(events::add) }
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(ConversationUiAction.UpdateComposerText("Reply"))
            viewModel.onAction(ConversationUiAction.SendMessage)
            advanceUntilIdle()

            assertFalse(
                events.any {
                    it == ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued)
                },
            )
        }

    @Test
    fun firstQueuedSnackbarIsShownForAnAttachmentSend() =
        runTest {
            val transferData = attachmentTransferResult("document-blob", "application/pdf")
            val viewModel =
                viewModel(
                    stagedAttachmentResult = Result.success(StagedAttachment("staged", "notes.pdf", "application/pdf")),
                    uploadedAttachmentResult = Result.success(transferData),
                )
            val events = mutableListOf<ConversationUiEvent>()
            backgroundScope.launch { viewModel.events.collect(events::add) }
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(ConversationUiAction.AttachmentSourceSelected("content://document"))
            advanceUntilIdle()

            assertEquals(
                "events=$events state=${viewModel.uiState.value}",
                1,
                events.count { it == ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued) },
            )
        }

    @Test
    fun imagePreviewSendsItsCaptionAndSelectedImageMode() =
        runTest {
            val uploaded = attachmentTransferResult("image-blob", "image/jpeg")
            val imageModes = mutableListOf<ImageSendMode>()
            val enqueuedMessages = mutableListOf<Message>()
            val viewModel =
                viewModel(
                    stagedAttachmentResult =
                        Result.success(
                            StagedAttachment(
                                "staged-image",
                                "photo.jpg",
                                "image/jpeg",
                                previewBytes = byteArrayOf(1),
                            ),
                        ),
                    uploadedAttachmentResult = Result.success(uploaded),
                    onAttachmentUpload = imageModes::add,
                    onAttachmentEnqueue = enqueuedMessages::add,
                )
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(ConversationUiAction.AttachmentSourceSelected("content://image"))
            advanceUntilIdle()
            viewModel.onAction(ConversationUiAction.SetImageSendMode(ImageSendMode.HighDefinition))
            viewModel.onAction(ConversationUiAction.UpdateImageCaption("Whiteboard notes"))
            viewModel.onAction(ConversationUiAction.SendPendingImage)
            advanceUntilIdle()

            assertEquals(listOf(ImageSendMode.HighDefinition), imageModes)
            assertEquals("Whiteboard notes", enqueuedMessages.single().body)
            assertEquals(null, viewModel.uiState.value.pendingImage)
        }

    @Test
    fun cameraCaptureAppendsToPendingImagesAndSelectsTheNewImage() =
        runTest {
            val viewModel =
                viewModel(
                    stagedAttachmentResult =
                        Result.success(
                            StagedAttachment(
                                "staged-camera-image",
                                "camera.jpg",
                                "image/jpeg",
                                previewBytes = byteArrayOf(2),
                            ),
                        ),
                )
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()
            viewModel.onAction(
                ConversationUiAction.AttachmentSourcesSelected(
                    listOf("content://gallery-1", "content://gallery-2"),
                ),
            )
            advanceUntilIdle()
            viewModel.onAction(ConversationUiAction.SetImageSendMode(ImageSendMode.HighDefinition))
            viewModel.onAction(ConversationUiAction.UpdateImageCaption("Camera caption"))

            viewModel.onAction(
                ConversationUiAction.AttachmentSourceSelected(
                    uri = "content://camera-capture",
                    temporarySourcePath = "/cache/captured-image.jpg",
                ),
            )
            advanceUntilIdle()

            val pending = requireNotNull(viewModel.uiState.value.pendingImage)
            assertEquals(3, pending.attachments.size)
            assertEquals("staged-camera-image", pending.attachments.last().filePath)
            assertEquals(2, pending.selectedIndex)
            assertEquals("Camera caption", pending.caption)
            assertEquals(ImageSendMode.HighDefinition, pending.imageSendMode)
        }

    @Test
    fun selectedImageDraftAndPendingCameraCaptureSurviveViewModelRestoration() =
        runTest {
            val savedStateHandle = SavedStateHandle()
            val viewModel =
                viewModel(
                    stagedAttachmentResult =
                        Result.success(
                            StagedAttachment(
                                "staged-image",
                                "photo.jpg",
                                "image/jpeg",
                                previewBytes = byteArrayOf(1),
                            ),
                        ),
                    savedStateHandle = savedStateHandle,
                )
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()
            viewModel.onAction(
                ConversationUiAction.AttachmentSourcesSelected(
                    listOf("content://gallery-1", "content://gallery-2"),
                ),
            )
            advanceUntilIdle()
            viewModel.onAction(ConversationUiAction.SelectPendingImage(1))
            viewModel.onAction(ConversationUiAction.SetImageSendMode(ImageSendMode.HighDefinition))
            viewModel.onAction(ConversationUiAction.UpdateImageCaption("Saved caption"))
            viewModel.onAction(
                ConversationUiAction.CameraCaptureStarted(
                    uri = "content://camera/capture",
                    temporarySourcePath = "/cache/captured-image.jpg",
                ),
            )

            val restoredViewModel = viewModel(savedStateHandle = savedStateHandle)
            restoredViewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            val restoredPending = requireNotNull(restoredViewModel.uiState.value.pendingImage)
            assertEquals(listOf("staged-image", "staged-image"), restoredPending.attachments.map { it.filePath })
            assertEquals(1, restoredPending.selectedIndex)
            assertEquals("Saved caption", restoredPending.caption)
            assertEquals(ImageSendMode.HighDefinition, restoredPending.imageSendMode)
            assertEquals(
                "content://camera/capture",
                restoredViewModel.uiState.value.pendingCameraCapture
                    ?.uri,
            )
            assertEquals(
                "/cache/captured-image.jpg",
                restoredViewModel.uiState.value.pendingCameraCapture
                    ?.temporarySourcePath,
            )
        }

    @Test
    fun multipleImageSelectionCanSwitchAndRemoveImages() =
        runTest {
            val viewModel =
                viewModel(
                    stagedAttachmentResult =
                        Result.success(
                            StagedAttachment(
                                "staged-image",
                                "photo.jpg",
                                "image/jpeg",
                                previewBytes = byteArrayOf(1),
                            ),
                        ),
                )
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(
                ConversationUiAction.AttachmentSourcesSelected(
                    listOf("content://image-1", "content://image-2"),
                ),
            )
            advanceUntilIdle()

            assertEquals(
                2,
                viewModel.uiState.value.pendingImage
                    ?.attachments
                    ?.size,
            )
            viewModel.onAction(ConversationUiAction.SelectPendingImage(1))
            assertEquals(
                1,
                viewModel.uiState.value.pendingImage
                    ?.selectedIndex,
            )
            viewModel.onAction(ConversationUiAction.RemovePendingImage(0))

            assertEquals(
                1,
                viewModel.uiState.value.pendingImage
                    ?.attachments
                    ?.size,
            )
            assertEquals(
                0,
                viewModel.uiState.value.pendingImage
                    ?.selectedIndex,
            )
        }

    @Test
    fun firstQueuedSnackbarIsShownOnlyOnceForVoiceMemoSends() =
        runTest {
            val recording = VoiceMemoRecording("recording", 3_000L, listOf(20, 70))
            val transferData = attachmentTransferResult("voice-blob", "audio/mp4")
            val viewModel =
                viewModel(
                    uploadedAttachmentResult = Result.success(transferData),
                    voiceMemoRecordingResult = Result.success(recording),
                    recordingState = VoiceMemoRecordingState.Recording(3_000L, listOf(20, 70)),
                )
            val events = mutableListOf<ConversationUiEvent>()
            backgroundScope.launch { viewModel.events.collect(events::add) }
            viewModel.onAction(ConversationUiAction.Load(ContactId("contact-1")))
            advanceUntilIdle()

            viewModel.onAction(ConversationUiAction.StopVoiceMemoRecording)
            advanceUntilIdle()
            viewModel.onAction(ConversationUiAction.StopVoiceMemoRecording)
            advanceUntilIdle()

            assertEquals(
                1,
                events.count { it == ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued) },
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
    private fun attachmentTransferResult(
        blobId: String,
        contentType: String,
    ): UploadedAttachment =
        UploadedAttachment(
            reference =
                AttachmentReference(
                    blobId = blobId,
                    key = "test-key",
                    contentType = contentType,
                    sizeBytes = 1L,
                    digest = "test-digest",
                ),
            localPath = "cached-file",
        )

    @Suppress("LongMethod")
    private fun viewModel(
        trustState: ContactTrustState = ContactTrustState.VERIFIED,
        hasStaleDeliveryKey: Boolean = false,
        unreadCount: Int = 0,
        messages: List<Message> = emptyList(),
        stagedAttachmentResult: Result<StagedAttachment> =
            Result.failure(UnsupportedOperationException()),
        uploadedAttachmentResult: Result<UploadedAttachment> =
            Result.failure(UnsupportedOperationException()),
        voiceMemoRecordingResult: Result<VoiceMemoRecording> =
            Result.failure(UnsupportedOperationException()),
        recordingState: VoiceMemoRecordingState = VoiceMemoRecordingState.Idle,
        scannedResult: ScannedSafetyNumberVerificationResult =
            ScannedSafetyNumberVerificationResult.NotVerifiable,
        onAttachmentUpload: (ImageSendMode) -> Unit = {},
        onAttachmentEnqueue: (Message) -> Unit = {},
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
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
                ): MessageEnqueueResult {
                    onAttachmentEnqueue(message)
                    return MessageEnqueueResult.Enqueued(message)
                }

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

                override suspend fun stageSource(uri: String): Result<StagedAttachment> = stagedAttachmentResult

                override suspend fun upload(
                    sourcePath: String,
                    fileName: String?,
                    contentType: String,
                    durationMs: Long?,
                    waveform: List<Int>?,
                    imageSendMode: ImageSendMode,
                ): Result<UploadedAttachment> {
                    onAttachmentUpload(imageSendMode)
                    return uploadedAttachmentResult
                }

                override suspend fun loadImageForViewer(localPath: String): Result<ByteArray> =
                    Result.failure(UnsupportedOperationException())

                override suspend fun downloadPending(): Result<Unit> = Result.success(Unit)

                override suspend fun copyForExternalUse(localPath: String): Result<String> =
                    Result.failure(UnsupportedOperationException())

                override suspend fun deleteStagedFile(filePath: String) = Unit

                override suspend fun deleteTemporarySource(filePath: String) = Unit

                override suspend fun deleteCachedFile(filePath: String) = Unit
            }
        val sendAttachment = SendAttachmentUseCase(attachmentTransfer, messageRepository, idGenerator, clock)
        val sendImages = SendImagesUseCase(attachmentTransfer, messageRepository, idGenerator, clock)
        val voiceMemoRepository =
            object : VoiceMemoRepository {
                override val recordingState =
                    MutableStateFlow(recordingState)
                override val playerState = MutableStateFlow(VoiceMemoPlayerState())

                override suspend fun startRecording(): Result<Unit> = Result.success(Unit)

                override suspend fun pauseRecording(): Result<Unit> = Result.success(Unit)

                override suspend fun resumeRecording(): Result<Unit> = Result.success(Unit)

                override suspend fun stopRecording(): Result<VoiceMemoRecording> = voiceMemoRecordingResult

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
            StageAttachmentSourceUseCase(attachmentTransfer),
            sendAttachment,
            sendImages,
            DeleteStagedAttachmentUseCase(attachmentTransfer),
            DeleteTemporarySourceUseCase(attachmentTransfer),
            LoadImageForViewerUseCase(attachmentTransfer),
            SendVoiceMemoUseCase(sendAttachment, attachmentTransfer),
            VoiceMemoRecordingUseCase(voiceMemoRepository),
            VoiceMemoPlaybackUseCase(voiceMemoRepository),
            CopyAttachmentForExternalUseCase(attachmentTransfer),
            savedStateHandle,
        )
    }
}
