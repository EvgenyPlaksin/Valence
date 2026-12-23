package com.lnight.valence.features.conversation.impl.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationDetail
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.StagedAttachment
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.model.repository.MessageRetryResult
import com.lnight.valence.features.conversation.impl.domain.AcceptChangedIdentityResult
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
import com.lnight.valence.features.conversation.impl.domain.VerifySafetyNumberResult
import com.lnight.valence.features.conversation.impl.domain.VerifySafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.VerifyScannedSafetyNumberResult
import com.lnight.valence.features.conversation.impl.domain.VerifyScannedSafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoPlaybackAction
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoPlaybackUseCase
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoRecordingAction
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoRecordingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.util.Base64
import javax.inject.Inject

private data class ImageSourcePreparation(
    val contactId: ContactId,
    val sources: List<String>,
)

private sealed interface ImageSourceStaging {
    data class Success(
        val attachments: List<StagedAttachment>,
    ) : ImageSourceStaging

    data object Failed : ImageSourceStaging
}

@HiltViewModel
@Suppress("LargeClass")
class ConversationViewModel
    @Inject
    constructor(
        private val observeConversationDetailUseCase: ObserveConversationDetailUseCase,
        private val sendMessageUseCase: SendMessageUseCase,
        private val retryMessageUseCase: RetryMessageUseCase,
        private val loadSafetyNumberUseCase: LoadSafetyNumberUseCase,
        private val verifySafetyNumberUseCase: VerifySafetyNumberUseCase,
        private val verifyScannedSafetyNumberUseCase: VerifyScannedSafetyNumberUseCase,
        private val acceptChangedIdentityUseCase: AcceptChangedIdentityUseCase,
        private val markConversationRead: MarkConversationReadUseCase,
        private val setConversationMuted: SetConversationMutedUseCase,
        private val setConversationBlocked: SetConversationBlockedUseCase,
        private val deleteConversation: DeleteConversationUseCase,
        private val renameContact: RenameContactUseCase,
        private val deleteMessageLocally: DeleteMessageLocallyUseCase,
        private val observeConversationAttachments: ObserveConversationAttachmentsUseCase,
        private val stageAttachmentSource: StageAttachmentSourceUseCase,
        private val sendAttachmentUseCase: SendAttachmentUseCase,
        private val sendImagesUseCase: SendImagesUseCase,
        private val deleteStagedAttachmentUseCase: DeleteStagedAttachmentUseCase,
        private val deleteTemporarySourceUseCase: DeleteTemporarySourceUseCase,
        private val loadImageForViewer: LoadImageForViewerUseCase,
        private val sendVoiceMemo: SendVoiceMemoUseCase,
        private val voiceMemoRecording: VoiceMemoRecordingUseCase,
        private val voiceMemoPlayback: VoiceMemoPlaybackUseCase,
        private val copyAttachmentForExternalUse: CopyAttachmentForExternalUseCase,
        private val savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(restoreUiState())
        val uiState = mutableUiState.asStateFlow()

        private val eventChannel = Channel<ConversationUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        private var detailJob: kotlinx.coroutines.Job? = null
        private var attachmentJob: kotlinx.coroutines.Job? = null
        private var observedAttachmentConversationId: ConversationId? = null
        private var safetyNumberJob: kotlinx.coroutines.Job? = null
        private var lastInvalidPayload: String? = null
        private var lastInvalidPayloadAtMillis = 0L
        private var hasAnyMessagesInCurrentConversation = false
        private var isVoiceMemoPermissionPending = false

        init {
            restorePendingImagePreviews()
            viewModelScope.launch {
                voiceMemoRecording.state.collect { recording ->
                    mutableUiState.value = mutableUiState.value.copy(recordingState = recording)
                }
            }
            viewModelScope.launch {
                voiceMemoPlayback.state.collect { player ->
                    mutableUiState.value = mutableUiState.value.copy(playerState = player)
                }
            }
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod")
        fun onAction(action: ConversationUiAction) {
            when (action) {
                is ConversationUiAction.Load -> {
                    load(action.contactId)
                }

                ConversationUiAction.NavigateBack -> {
                    emitEvent(ConversationUiEvent.NavigateBack)
                }

                ConversationUiAction.OpenSafetyNumber -> {
                    openSafetyNumber()
                }

                ConversationUiAction.CloseSafetyNumber -> {
                    closeSafetyNumber()
                }

                ConversationUiAction.VerifySafetyNumber -> {
                    runSafetyNumberVerification()
                }

                ConversationUiAction.AcceptChangedIdentity -> {
                    acceptPendingIdentity()
                }

                is ConversationUiAction.SelectSafetyNumberTab -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            safetyNumber =
                                mutableUiState.value.safetyNumber.copy(selectedTab = action.tab),
                        )
                }

                is ConversationUiAction.CameraPermissionChanged -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            safetyNumber =
                                mutableUiState.value.safetyNumber.copy(
                                    cameraPermission =
                                        if (action.granted) {
                                            SafetyNumberCameraPermission.Granted
                                        } else {
                                            SafetyNumberCameraPermission.Denied
                                        },
                                    cameraFailure = null,
                                ),
                        )
                }

                ConversationUiAction.CameraUnavailable -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            safetyNumber =
                                mutableUiState.value.safetyNumber.copy(
                                    cameraFailure = SafetyNumberCameraFailure.Unavailable,
                                ),
                        )
                }

                is ConversationUiAction.ScannedSafetyPayload -> {
                    verifyScannedPayload(action.payload)
                }

                ConversationUiAction.ScanAgain -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            safetyNumber =
                                mutableUiState.value.safetyNumber.copy(
                                    scanState = SafetyNumberScanState.Active,
                                ),
                        )
                }

                ConversationUiAction.ToggleSafetyNumberTorch -> {
                    val safetyNumber = mutableUiState.value.safetyNumber
                    if (safetyNumber.torchAvailable) {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    safetyNumber.copy(torchEnabled = !safetyNumber.torchEnabled),
                            )
                    }
                }

                is ConversationUiAction.TorchAvailabilityChanged -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            safetyNumber =
                                mutableUiState.value.safetyNumber.copy(
                                    torchAvailable = action.available,
                                    torchEnabled =
                                        if (action.available) {
                                            mutableUiState.value.safetyNumber.torchEnabled
                                        } else {
                                            false
                                        },
                                ),
                        )
                }

                ConversationUiAction.OpenAddContact -> {
                    emitEvent(ConversationUiEvent.OpenAddContactInPaste)
                }

                ConversationUiAction.ToggleAttachmentSheet -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isAttachmentSheetVisible = !mutableUiState.value.isAttachmentSheetVisible,
                        )
                }

                ConversationUiAction.DismissAttachmentSheet -> {
                    mutableUiState.value = mutableUiState.value.copy(isAttachmentSheetVisible = false)
                }

                is ConversationUiAction.AttachmentOptionSelected -> {
                    mutableUiState.value = mutableUiState.value.copy(isAttachmentSheetVisible = false)
                    emitEvent(ConversationUiEvent.LaunchAttachmentPicker(action.option))
                }

                is ConversationUiAction.AttachmentSourceSelected -> {
                    prepareAttachmentSource(action.uri, action.temporarySourcePath)
                }

                is ConversationUiAction.AttachmentSourcesSelected -> {
                    prepareImageSources(action.uris)
                }

                is ConversationUiAction.CameraCaptureStarted -> {
                    savePendingCameraCapture(action.uri, action.temporarySourcePath)
                }

                is ConversationUiAction.CameraCaptureCompleted -> {
                    completeCameraCapture(action.captured)
                }

                is ConversationUiAction.UpdateImageCaption -> {
                    mutableUiState.value.pendingImage?.let { pending ->
                        updatePendingImage(pending.copy(caption = action.value))
                    }
                }

                is ConversationUiAction.SetImageSendMode -> {
                    mutableUiState.value.pendingImage?.let { pending ->
                        updatePendingImage(pending.copy(imageSendMode = action.imageSendMode))
                    }
                }

                is ConversationUiAction.SelectPendingImage -> {
                    mutableUiState.value.pendingImage?.let { pending ->
                        if (action.index in pending.attachments.indices) {
                            updatePendingImage(pending.copy(selectedIndex = action.index))
                        }
                    }
                }

                is ConversationUiAction.RemovePendingImage -> {
                    removePendingImage(action.index)
                }

                ConversationUiAction.AddMoreImages -> {
                    if ((
                            mutableUiState.value.pendingImage
                                ?.attachments
                                ?.size ?: 0
                        ) >= MAX_PENDING_IMAGES
                    ) {
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.ImageSelectionLimitReached))
                    } else {
                        emitEvent(ConversationUiEvent.LaunchAttachmentPicker(AttachmentPickerOption.Gallery))
                    }
                }

                ConversationUiAction.SendPendingImage -> {
                    sendPendingImage()
                }

                ConversationUiAction.DismissImagePreview -> {
                    dismissImagePreview()
                }

                ConversationUiAction.AttachmentSourceFailed -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(error = ConversationError.ActionFailed)
                }

                ConversationUiAction.StartVoiceMemoRecording -> {
                    isVoiceMemoPermissionPending = false
                    startVoiceMemoRecording()
                }

                ConversationUiAction.RequestVoiceMemoPermission -> {
                    isVoiceMemoPermissionPending = true
                    emitEvent(ConversationUiEvent.RequestVoiceMemoPermission)
                }

                is ConversationUiAction.VoiceMemoPermissionChanged -> {
                    val permissionWasPending = isVoiceMemoPermissionPending
                    isVoiceMemoPermissionPending = false
                    if (permissionWasPending && action.granted) {
                        startVoiceMemoRecording()
                    } else if (permissionWasPending) {
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.VoiceMemoPermissionDenied))
                    }
                }

                ConversationUiAction.StopVoiceMemoRecording -> {
                    isVoiceMemoPermissionPending = false
                    stopAndSendVoiceMemo()
                }

                ConversationUiAction.PauseVoiceMemoRecording -> {
                    runVoiceMemoRecordingControl(VoiceMemoRecordingAction.Pause)
                }

                ConversationUiAction.ResumeVoiceMemoRecording -> {
                    runVoiceMemoRecordingControl(VoiceMemoRecordingAction.Resume)
                }

                ConversationUiAction.CancelVoiceMemoRecording -> {
                    isVoiceMemoPermissionPending = false
                    viewModelScope.launch {
                        voiceMemoRecording(VoiceMemoRecordingAction.Cancel)
                        mutableUiState.value = mutableUiState.value.copy(isRecordingLocked = false)
                    }
                }

                ConversationUiAction.LockVoiceMemoRecording -> {
                    mutableUiState.value = mutableUiState.value.copy(isRecordingLocked = true)
                }

                is ConversationUiAction.PlayVoiceMemo -> {
                    playVoiceMemo(action)
                }

                ConversationUiAction.PauseVoiceMemo -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Pause)
                }

                is ConversationUiAction.SeekVoiceMemo -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Seek(action.positionMs))
                }

                is ConversationUiAction.CycleVoiceMemoSpeed -> {
                    cycleVoiceMemoSpeed(action.blobId)
                }

                ConversationUiAction.ReleaseVoiceMemoPlayer -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Release)
                }

                is ConversationUiAction.OpenImageViewer -> {
                    val attachment = mutableUiState.value.attachments.firstOrNull { it.blobId == action.blobId }
                    mutableUiState.value = mutableUiState.value.copy(fullscreenImage = attachment)
                    attachment?.localPath?.let { path ->
                        viewModelScope.launch {
                            val bytes =
                                loadImageForViewer(path).getOrElse {
                                    mutableUiState.value =
                                        mutableUiState.value.copy(error = ConversationError.ActionFailed)
                                    return@launch
                                }
                            if (mutableUiState.value.fullscreenImage?.id == attachment.id) {
                                mutableUiState.value =
                                    mutableUiState.value.copy(
                                        fullscreenImage = attachment.copy(previewBytes = bytes),
                                    )
                            }
                        }
                    }
                }

                ConversationUiAction.CloseImageViewer -> {
                    mutableUiState.value = mutableUiState.value.copy(fullscreenImage = null)
                }

                is ConversationUiAction.RequestOpenAttachment -> {
                    prepareExternalAttachment(action.blobId, false)
                }

                is ConversationUiAction.RequestShareAttachment -> {
                    prepareExternalAttachment(action.blobId, true)
                }

                ConversationUiAction.ToggleOverflowMenu -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isOverflowMenuVisible = !mutableUiState.value.isOverflowMenuVisible,
                        )
                }

                ConversationUiAction.DismissOverflowMenu -> {
                    mutableUiState.value = mutableUiState.value.copy(isOverflowMenuVisible = false)
                }

                ConversationUiAction.ToggleMuted -> {
                    toggleMuted()
                }

                ConversationUiAction.RequestRename -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isOverflowMenuVisible = false,
                            isRenameDialogVisible = true,
                            renameDisplayName =
                                mutableUiState.value.contact
                                    ?.displayName
                                    .orEmpty(),
                        )
                }

                is ConversationUiAction.UpdateRenameDisplayName -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(renameDisplayName = action.value.take(MAX_DISPLAY_NAME_LENGTH))
                }

                ConversationUiAction.DismissRename -> {
                    mutableUiState.value = mutableUiState.value.copy(isRenameDialogVisible = false)
                }

                ConversationUiAction.ConfirmRename -> {
                    renameCurrentContact()
                }

                ConversationUiAction.RequestBlock -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isOverflowMenuVisible = false,
                            isBlockConfirmationVisible = true,
                        )
                }

                ConversationUiAction.DismissBlockConfirmation -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(isBlockConfirmationVisible = false)
                }

                ConversationUiAction.ConfirmBlock -> {
                    setBlocked(true)
                }

                ConversationUiAction.Unblock -> {
                    setBlocked(false)
                }

                ConversationUiAction.RequestDelete -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isOverflowMenuVisible = false,
                            isDeleteConfirmationVisible = true,
                            removeContactOnDelete = false,
                        )
                }

                ConversationUiAction.DismissDeleteConfirmation -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(isDeleteConfirmationVisible = false)
                }

                is ConversationUiAction.SetRemoveContactOnDelete -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(removeContactOnDelete = action.remove)
                }

                ConversationUiAction.ConfirmDelete -> {
                    deleteCurrentConversation()
                }

                is ConversationUiAction.UpdateComposerText -> {
                    mutableUiState.value = mutableUiState.value.copy(composerText = action.value)
                }

                ConversationUiAction.SendMessage -> {
                    sendCurrentMessage()
                }

                is ConversationUiAction.StartReply -> {
                    startReply(action.messageId)
                }

                ConversationUiAction.ClearReply -> {
                    mutableUiState.value = mutableUiState.value.copy(replyTo = null)
                }

                is ConversationUiAction.ShowMessageActions -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            selectedMessageId = action.messageId,
                            isMessageActionsVisible = true,
                        )
                }

                ConversationUiAction.DismissMessageActions -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(isMessageActionsVisible = false)
                }

                ConversationUiAction.StartReplyFromMenu -> {
                    mutableUiState.value.selectedMessageId?.let { messageId ->
                        startReply(messageId)
                        mutableUiState.value =
                            mutableUiState.value.copy(isMessageActionsVisible = false)
                    }
                }

                ConversationUiAction.CopySelectedMessage -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(isMessageActionsVisible = false)
                    mutableUiState.value.selectedMessageId?.let { messageId ->
                        mutableUiState.value.messages
                            .firstOrNull { it.id == messageId }
                            ?.body
                            ?.let { emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageCopied)) }
                    }
                }

                ConversationUiAction.RequestDeleteSelectedMessage -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isMessageActionsVisible = false,
                            isDeleteMessageConfirmationVisible = true,
                        )
                }

                ConversationUiAction.DismissDeleteSelectedMessage -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(isDeleteMessageConfirmationVisible = false)
                }

                ConversationUiAction.ConfirmDeleteSelectedMessage -> {
                    deleteSelectedMessage()
                }

                is ConversationUiAction.JumpToReply -> {
                    jumpToReply(action.messageId)
                }

                ConversationUiAction.ClearMessageHighlight -> {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            highlightedMessageId = null,
                            jumpRequestMessageId = null,
                        )
                }

                is ConversationUiAction.RetryMessage -> {
                    retryFailedMessage(action.messageId)
                }

                ConversationUiAction.DismissError -> {
                    mutableUiState.value = mutableUiState.value.copy(error = null)
                }
            }
        }

        private fun load(contactId: ContactId) {
            if (mutableUiState.value.contactId == contactId && detailJob?.isActive == true) return
            val currentState = mutableUiState.value
            val isSameConversation = currentState.contactId == contactId
            if (!isSameConversation) clearPendingMedia(currentState)
            detailJob?.cancel()
            attachmentJob?.cancel()
            observedAttachmentConversationId = null
            savedStateHandle[KEY_CONTACT_ID] = contactId.value
            mutableUiState.value =
                ConversationUiState(
                    contactId = contactId,
                    pendingImage = currentState.pendingImage.takeIf { isSameConversation },
                    pendingCameraCapture = currentState.pendingCameraCapture.takeIf { isSameConversation },
                    isLoading = true,
                )
            observeConversationDetails(contactId)
        }

        private fun clearPendingMedia(currentState: ConversationUiState) {
            hasAnyMessagesInCurrentConversation = false
            currentState.pendingImage?.attachments?.forEach { deleteStagedAttachment(it.filePath) }
            currentState.pendingCameraCapture?.temporarySourcePath?.let(::deleteTemporarySource)
            persistPendingImage(null)
            persistPendingCameraCapture(null)
        }

        private fun observeConversationDetails(contactId: ContactId) {
            detailJob =
                viewModelScope.launch {
                    observeConversationDetailUseCase(contactId)
                        .catch { failConversationLoad() }
                        .collect(::updateConversationDetail)
                }
        }

        private fun failConversationLoad() {
            mutableUiState.value =
                mutableUiState.value.copy(isLoading = false, error = ConversationError.LoadFailed)
        }

        private suspend fun updateConversationDetail(detail: ConversationDetail?) {
            hasAnyMessagesInCurrentConversation =
                hasAnyMessagesInCurrentConversation || detail?.messages?.isNotEmpty() == true
            mutableUiState.value =
                if (detail == null) {
                    mutableUiState.value.copy(
                        contact = null,
                        messages = emptyList(),
                        isLoading = false,
                        error = ConversationError.LoadFailed,
                    )
                } else {
                    mutableUiState.value.copy(
                        conversationId = detail.conversation?.id,
                        contact = detail.contact,
                        messages = detail.messages.chronological(),
                        isMuted = detail.conversation?.mutedUntilMillis != null,
                        hasStaleDeliveryKey = detail.hasStaleDeliveryKey,
                        isLoading = false,
                        error = null,
                        safetyNumber =
                            mutableUiState.value.safetyNumber.copy(
                                trustState = detail.contact.trustState,
                            ),
                    )
                }
            detail?.conversation?.id?.let(::observeAttachments)
            if (
                detail?.conversation?.let { conversation ->
                    conversation.unreadCount > 0 ||
                        detail.messages.any {
                            it.direction == com.lnight.valence.core.model.MessageDirection.Inbound &&
                                it.status != com.lnight.valence.core.model.MessageStatus.Read
                        }
                } == true
            ) {
                detail.conversation?.id?.let { markConversationRead(it) }
            }
        }

        private fun restoreUiState(): ConversationUiState {
            val contactId = savedStateHandle.get<String>(KEY_CONTACT_ID)?.let(::ContactId)
            return ConversationUiState(
                contactId = contactId,
                pendingImage = restorePendingImage(),
                pendingCameraCapture = restorePendingCameraCapture(),
                isLoading = contactId != null,
            )
        }

        private fun restorePendingImage(): PendingImageSend? {
            val imageSendModeName = savedStateHandle.get<String>(KEY_PENDING_IMAGE_MODE)
            val attachments = restorePendingImageAttachments()
            val imageSendMode = ImageSendMode.values().firstOrNull { it.name == imageSendModeName }
            val savedCaption = savedStateHandle.get<String>(KEY_PENDING_IMAGE_CAPTION) ?: ""
            return if (attachments == null || imageSendMode == null) {
                null
            } else {
                PendingImageSend(
                    attachments = attachments,
                    caption = savedCaption,
                    imageSendMode = imageSendMode,
                    selectedIndex =
                        (savedStateHandle[KEY_PENDING_IMAGE_SELECTED_INDEX] ?: 0).coerceIn(attachments.indices),
                )
            }
        }

        private fun restorePendingImageAttachments(): List<StagedAttachment>? {
            val filePaths = savedStateHandle.get<ArrayList<String>>(KEY_PENDING_IMAGE_PATHS)
            val fileNames = savedStateHandle.get<ArrayList<String>>(KEY_PENDING_IMAGE_NAMES)
            val contentTypes = savedStateHandle.get<ArrayList<String>>(KEY_PENDING_IMAGE_CONTENT_TYPES)
            return when {
                filePaths.isNullOrEmpty() -> {
                    null
                }

                fileNames == null -> {
                    null
                }

                contentTypes == null -> {
                    null
                }

                filePaths.size != fileNames.size -> {
                    null
                }

                filePaths.size != contentTypes.size -> {
                    null
                }

                contentTypes.any(String::isBlank) -> {
                    null
                }

                else -> {
                    filePaths.indices.map { index ->
                        StagedAttachment(
                            filePath = filePaths[index],
                            fileName = fileNames[index].takeIf(String::isNotEmpty),
                            contentType = contentTypes[index],
                        )
                    }
                }
            }
        }

        private fun restorePendingCameraCapture(): PendingCameraCapture? {
            val uri = savedStateHandle.get<String>(KEY_CAMERA_CAPTURE_URI)
            val temporarySourcePath = savedStateHandle.get<String>(KEY_CAMERA_CAPTURE_PATH)
            return if (uri != null && temporarySourcePath != null) {
                PendingCameraCapture(uri, temporarySourcePath)
            } else {
                null
            }
        }

        private fun restorePendingImagePreviews() {
            val initialPending = mutableUiState.value.pendingImage ?: return
            if (initialPending.attachments.all { it.previewBytes != null }) return
            val initialPaths = initialPending.attachments.map(StagedAttachment::filePath)
            viewModelScope.launch {
                val attachments = mutableListOf<StagedAttachment>()
                for (attachment in initialPending.attachments) {
                    if (attachment.previewBytes != null) {
                        attachments += attachment
                    } else {
                        val previewBytes =
                            loadImageForViewer(attachment.filePath).getOrElse {
                                val currentState = mutableUiState.value
                                if (currentState.pendingImage?.attachments?.map(StagedAttachment::filePath) ==
                                    initialPaths
                                ) {
                                    mutableUiState.value = currentState.copy(error = ConversationError.ActionFailed)
                                    emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
                                }
                                return@launch
                            }
                        attachments += attachment.copy(previewBytes = previewBytes)
                    }
                }
                val currentPending = mutableUiState.value.pendingImage ?: return@launch
                if (currentPending.attachments.map(StagedAttachment::filePath) == initialPaths) {
                    updatePendingImage(currentPending.copy(attachments = attachments))
                }
            }
        }

        private fun savePendingCameraCapture(
            uri: String,
            temporarySourcePath: String,
        ) {
            val capture = PendingCameraCapture(uri, temporarySourcePath)
            persistPendingCameraCapture(capture)
            mutableUiState.value = mutableUiState.value.copy(pendingCameraCapture = capture)
        }

        private fun completeCameraCapture(captured: Boolean) {
            val capture = mutableUiState.value.pendingCameraCapture ?: return
            val contactId = mutableUiState.value.contactId
            persistPendingCameraCapture(null)
            mutableUiState.value = mutableUiState.value.copy(pendingCameraCapture = null)
            if (!captured) {
                deleteTemporarySource(capture.temporarySourcePath)
                return
            }
            viewModelScope.launch {
                val loadedState = uiState.first { !it.isLoading }
                if (loadedState.contactId == contactId && contactId != null) {
                    prepareAttachmentSource(capture.uri, capture.temporarySourcePath)
                } else {
                    deleteTemporarySource(capture.temporarySourcePath)
                }
            }
        }

        private fun persistPendingCameraCapture(capture: PendingCameraCapture?) {
            savedStateHandle[KEY_CAMERA_CAPTURE_URI] = capture?.uri
            savedStateHandle[KEY_CAMERA_CAPTURE_PATH] = capture?.temporarySourcePath
        }

        private fun persistPendingImage(pending: PendingImageSend?) {
            savedStateHandle[KEY_PENDING_IMAGE_PATHS] =
                pending?.attachments?.map(StagedAttachment::filePath)?.let { ArrayList(it) }
            savedStateHandle[KEY_PENDING_IMAGE_NAMES] =
                pending
                    ?.attachments
                    ?.map { it.fileName.orEmpty() }
                    ?.let { ArrayList(it) }
            savedStateHandle[KEY_PENDING_IMAGE_CONTENT_TYPES] =
                pending
                    ?.attachments
                    ?.map(StagedAttachment::contentType)
                    ?.let { ArrayList(it) }
            savedStateHandle[KEY_PENDING_IMAGE_CAPTION] = pending?.caption
            savedStateHandle[KEY_PENDING_IMAGE_MODE] = pending?.imageSendMode?.name
            savedStateHandle[KEY_PENDING_IMAGE_SELECTED_INDEX] = pending?.selectedIndex
        }

        private fun updatePendingImage(pending: PendingImageSend?) {
            mutableUiState.value = mutableUiState.value.copy(pendingImage = pending)
            persistPendingImage(pending)
        }

        private fun deleteTemporarySource(filePath: String) {
            viewModelScope.launch { deleteTemporarySourceUseCase(filePath) }
        }

        private fun observeAttachments(conversationId: ConversationId) {
            if (observedAttachmentConversationId == conversationId) return
            observedAttachmentConversationId = conversationId
            attachmentJob?.cancel()
            attachmentJob =
                viewModelScope.launch {
                    observeConversationAttachments(conversationId)
                        .catch {
                            mutableUiState.value =
                                mutableUiState.value.copy(error = ConversationError.AttachmentsLoadFailed)
                        }.collect { attachments ->
                            mutableUiState.value = mutableUiState.value.copy(attachments = attachments)
                        }
                }
        }

        private fun prepareAttachmentSource(
            uri: String,
            temporarySourcePath: String?,
        ) {
            val canPrepare = !mutableUiState.value.isSending && !mutableUiState.value.isLoading
            if (canPrepare) {
                mutableUiState.value = mutableUiState.value.copy(isSending = true, error = null)
            }
            viewModelScope.launch {
                val staged =
                    stageAttachmentSource(uri, temporarySourcePath).getOrElse {
                        if (canPrepare) {
                            mutableUiState.value =
                                mutableUiState.value.copy(isSending = false, error = ConversationError.SendFailed)
                            emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
                        }
                        return@launch
                    }
                val state = mutableUiState.value
                val contactId = state.contactId
                if (!canPrepare || contactId == null || state.isLoading) {
                    if (canPrepare) mutableUiState.value = state.copy(isSending = false)
                    deleteStagedAttachment(staged.filePath)
                    return@launch
                }
                if (staged.contentType.startsWith("image/")) {
                    val currentState = mutableUiState.value
                    if ((currentState.pendingImage?.attachments?.size ?: 0) >= MAX_PENDING_IMAGES) {
                        deleteStagedAttachment(staged.filePath)
                        mutableUiState.value = currentState.copy(isSending = false)
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.ImageSelectionLimitReached))
                    } else {
                        completeImageSourcePreparation(contactId, listOf(staged))
                    }
                } else {
                    sendStagedAttachment(contactId, staged)
                }
            }
        }

        private fun prepareImageSources(uris: List<String>) {
            val initialState = mutableUiState.value
            val remaining = MAX_PENDING_IMAGES - (initialState.pendingImage?.attachments?.size ?: 0)
            val canPrepare = uris.isNotEmpty() && !initialState.isSending && !initialState.isLoading
            if (canPrepare && uris.size > remaining) {
                emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.ImageSelectionLimitReached))
            }
            val contactId = initialState.contactId
            val preparation =
                if (canPrepare && remaining > 0 && contactId != null) {
                    ImageSourcePreparation(contactId, uris.take(remaining))
                } else {
                    null
                } ?: return
            mutableUiState.value = initialState.copy(isSending = true, error = null)
            viewModelScope.launch {
                when (val result = stageImageSources(preparation.sources)) {
                    ImageSourceStaging.Failed -> {
                        failImageSourcePreparation(preparation.contactId)
                    }

                    is ImageSourceStaging.Success -> {
                        completeImageSourcePreparation(
                            preparation.contactId,
                            result.attachments,
                        )
                    }
                }
            }
        }

        private suspend fun stageImageSources(sources: List<String>): ImageSourceStaging {
            val stagedAttachments = mutableListOf<StagedAttachment>()
            var failed = false
            for (uri in sources) {
                if (failed) break
                stageAttachmentSource(uri).fold(
                    onSuccess = { staged ->
                        if (staged.contentType.startsWith("image/")) {
                            stagedAttachments += staged
                        } else {
                            deleteStagedAttachment(staged.filePath)
                            deleteStagedAttachments(stagedAttachments)
                            failed = true
                        }
                    },
                    onFailure = {
                        deleteStagedAttachments(stagedAttachments)
                        failed = true
                    },
                )
            }
            return if (failed) {
                ImageSourceStaging.Failed
            } else {
                ImageSourceStaging.Success(stagedAttachments)
            }
        }

        private fun failImageSourcePreparation(contactId: ContactId) {
            val currentState = mutableUiState.value
            if (currentState.contactId == contactId) {
                mutableUiState.value = currentState.copy(isSending = false, error = ConversationError.SendFailed)
                emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
            }
        }

        private fun completeImageSourcePreparation(
            contactId: ContactId,
            stagedAttachments: List<StagedAttachment>,
        ) {
            val currentState = mutableUiState.value
            if (currentState.contactId != contactId || currentState.isLoading) {
                deleteStagedAttachments(stagedAttachments)
                if (currentState.isSending) mutableUiState.value = currentState.copy(isSending = false)
                return
            }
            val currentPending = currentState.pendingImage
            val combined = currentPending?.attachments.orEmpty() + stagedAttachments
            mutableUiState.value =
                currentState.copy(
                    isSending = false,
                    pendingImage =
                        PendingImageSend(
                            attachments = combined,
                            caption = currentPending?.caption.orEmpty(),
                            imageSendMode = currentPending?.imageSendMode ?: ImageSendMode.Standard,
                            selectedIndex = combined.lastIndex,
                        ),
                )
            persistPendingImage(mutableUiState.value.pendingImage)
        }

        private fun deleteStagedAttachments(attachments: List<StagedAttachment>) {
            attachments.forEach { attachment -> deleteStagedAttachment(attachment.filePath) }
        }

        private fun sendPendingImage() {
            val state = mutableUiState.value
            val pending = state.pendingImage
            val contactId = state.contactId
            if (pending != null && contactId != null && !state.isSending) {
                mutableUiState.value = state.copy(isSending = true, error = null)
                viewModelScope.launch {
                    when (
                        sendImagesUseCase(
                            contactId = contactId,
                            attachments = pending.attachments,
                            caption = pending.caption,
                            imageSendMode = pending.imageSendMode,
                        )
                    ) {
                        is com.lnight.valence.core.common.AppResult.Success -> {
                            mutableUiState.value =
                                mutableUiState.value.copy(isSending = false, pendingImage = null)
                            persistPendingImage(null)
                            markMessageEnqueued()
                            pending.attachments.forEach { deleteStagedAttachment(it.filePath) }
                        }

                        is com.lnight.valence.core.common.AppResult.Failure -> {
                            mutableUiState.value =
                                mutableUiState.value.copy(isSending = false, error = ConversationError.SendFailed)
                            emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
                        }
                    }
                }
            }
        }

        private fun sendStagedAttachment(
            contactId: ContactId,
            staged: com.lnight.valence.core.model.StagedAttachment,
            caption: String? = null,
            imageSendMode: ImageSendMode = ImageSendMode.Standard,
            isImagePreview: Boolean = false,
        ) {
            mutableUiState.value = mutableUiState.value.copy(isSending = true, error = null)
            viewModelScope.launch {
                when (
                    sendAttachmentUseCase(
                        contactId = contactId,
                        sourcePath = staged.filePath,
                        fileName = staged.fileName,
                        contentType = staged.contentType,
                        caption = caption,
                        imageSendMode = imageSendMode,
                    )
                ) {
                    is com.lnight.valence.core.common.AppResult.Success -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                isSending = false,
                                pendingImage = if (isImagePreview) null else mutableUiState.value.pendingImage,
                            )
                        if (isImagePreview) persistPendingImage(null)
                        markMessageEnqueued()
                        deleteStagedAttachment(staged.filePath)
                    }

                    is com.lnight.valence.core.common.AppResult.Failure -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(isSending = false, error = ConversationError.SendFailed)
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
                        if (!isImagePreview) deleteStagedAttachment(staged.filePath)
                    }
                }
            }
        }

        private fun dismissImagePreview() {
            if (mutableUiState.value.isSending) return
            val stagedPaths =
                mutableUiState.value.pendingImage
                    ?.attachments
                    .orEmpty()
                    .map(StagedAttachment::filePath)
            updatePendingImage(null)
            stagedPaths.forEach(::deleteStagedAttachment)
        }

        private fun removePendingImage(index: Int) {
            val pending = mutableUiState.value.pendingImage ?: return
            if (pending.attachments.size <= 1 || index !in pending.attachments.indices) return
            val removed = pending.attachments[index]
            val attachments = pending.attachments.toMutableList().apply { removeAt(index) }
            val selectedIndex =
                when {
                    index < pending.selectedIndex -> pending.selectedIndex - 1
                    index == pending.selectedIndex -> minOf(index, attachments.lastIndex)
                    else -> pending.selectedIndex
                }
            updatePendingImage(pending.copy(attachments = attachments, selectedIndex = selectedIndex))
            deleteStagedAttachment(removed.filePath)
        }

        private fun deleteStagedAttachment(filePath: String) {
            viewModelScope.launch {
                deleteStagedAttachmentUseCase(filePath)
            }
        }

        private fun stopAndSendVoiceMemo() {
            val contactId = mutableUiState.value.contactId ?: return
            viewModelScope.launch {
                val durationAtStop =
                    (mutableUiState.value.recordingState as? VoiceMemoRecordingState.Recording)?.durationMs
                val stopped = voiceMemoRecording(VoiceMemoRecordingAction.Stop)
                val recording = stopped.getOrNull()
                if (recording == null) {
                    mutableUiState.value = mutableUiState.value.copy(isRecordingLocked = false)
                    if (durationAtStop != null && durationAtStop < MIN_VOICE_MEMO_DURATION_MILLIS) {
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.VoiceMemoTooShort))
                    } else if (durationAtStop != null) {
                        mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                    }
                    return@launch
                }
                mutableUiState.value =
                    mutableUiState.value.copy(isRecordingLocked = false, isSending = true, error = null)
                when (sendVoiceMemo(contactId, recording)) {
                    is com.lnight.valence.core.common.AppResult.Success -> {
                        mutableUiState.value = mutableUiState.value.copy(isSending = false)
                        markMessageEnqueued()
                    }

                    is com.lnight.valence.core.common.AppResult.Failure -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(isSending = false, error = ConversationError.SendFailed)
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
                    }
                }
            }
        }

        private fun startVoiceMemoRecording() {
            viewModelScope.launch {
                if (voiceMemoRecording(VoiceMemoRecordingAction.Start).isFailure) {
                    mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                } else {
                    mutableUiState.value = mutableUiState.value.copy(error = null)
                }
            }
        }

        private fun runVoiceMemoRecordingControl(action: VoiceMemoRecordingAction) {
            viewModelScope.launch {
                if (voiceMemoRecording(action).isFailure) {
                    mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                } else {
                    mutableUiState.value = mutableUiState.value.copy(error = null)
                }
            }
        }

        private fun runVoiceMemoPlayback(action: VoiceMemoPlaybackAction) {
            viewModelScope.launch {
                if (voiceMemoPlayback(action).isFailure) {
                    mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                } else {
                    mutableUiState.value = mutableUiState.value.copy(error = null)
                }
            }
        }

        private fun playVoiceMemo(action: ConversationUiAction.PlayVoiceMemo) {
            val state = mutableUiState.value
            val blobId =
                state.attachments
                    .firstOrNull { it.localPath == action.filePath }
                    ?.blobId
            val playbackSpeed =
                blobId?.let { state.voiceMemoPlaybackSpeeds[it] }
                    ?: DEFAULT_VOICE_MEMO_PLAYBACK_SPEED
            runVoiceMemoPlayback(
                VoiceMemoPlaybackAction.Play(
                    filePath = action.filePath,
                    playbackSpeed = playbackSpeed,
                    startPositionMs = action.startPositionMs,
                ),
            )
        }

        private fun cycleVoiceMemoSpeed(blobId: String) {
            val attachment =
                mutableUiState.value.attachments.firstOrNull { it.blobId == blobId }
                    ?: return
            val filePath = attachment.localPath ?: return
            val currentSpeed =
                mutableUiState.value.voiceMemoPlaybackSpeeds[blobId]
                    ?: DEFAULT_VOICE_MEMO_PLAYBACK_SPEED
            val nextSpeed =
                when (currentSpeed) {
                    1.0f -> 1.5f
                    1.5f -> 2.0f
                    else -> 1.0f
                }
            viewModelScope.launch {
                if (mutableUiState.value.playerState.filePath == filePath) {
                    if (voiceMemoPlayback(VoiceMemoPlaybackAction.SetSpeed(nextSpeed)).isFailure) {
                        mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                        return@launch
                    }
                }
                mutableUiState.value =
                    mutableUiState.value.copy(
                        voiceMemoPlaybackSpeeds =
                            mutableUiState.value.voiceMemoPlaybackSpeeds + (blobId to nextSpeed),
                        error = null,
                    )
            }
        }

        private fun prepareExternalAttachment(
            blobId: String,
            share: Boolean,
        ) {
            val attachment = mutableUiState.value.attachments.firstOrNull { it.blobId == blobId } ?: return
            val localPath = attachment.localPath ?: return
            viewModelScope.launch {
                val path =
                    copyAttachmentForExternalUse(localPath).getOrElse {
                        mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                        return@launch
                    }
                if (share) {
                    emitEvent(ConversationUiEvent.ShareAttachment(path, attachment.contentType))
                } else {
                    emitEvent(ConversationUiEvent.OpenExternalAttachment(path, attachment.contentType))
                }
            }
        }

        private fun sendCurrentMessage() {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            if (!state.canSendMessage()) return
            mutableUiState.value = state.copy(isSending = true, error = null)
            viewModelScope.launch {
                when (sendMessageUseCase(contactId, state.composerText, state.replyTo?.id)) {
                    is com.lnight.valence.core.common.AppResult.Success -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                composerText = "",
                                replyTo = null,
                                isSending = false,
                            )
                        markMessageEnqueued()
                    }

                    is com.lnight.valence.core.common.AppResult.Failure -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                isSending = false,
                                error = ConversationError.SendFailed,
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageRetryFailed))
                    }
                }
            }
        }

        private fun ConversationUiState.canSendMessage(): Boolean =
            !isSending &&
                !isLoading &&
                !isMessagingPaused &&
                contact?.blocked != true &&
                composerText.isNotBlank()

        private fun markMessageEnqueued() {
            val showQueuedSnackbar = !hasAnyMessagesInCurrentConversation
            hasAnyMessagesInCurrentConversation = true
            if (showQueuedSnackbar) {
                emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued))
            }
        }

        private fun startReply(messageId: MessageId) {
            val message = mutableUiState.value.messages.firstOrNull { it.id == messageId } ?: return
            if (message.status == MessageStatus.Pending || message.status == MessageStatus.Failed) return
            mutableUiState.value = mutableUiState.value.copy(replyTo = message)
        }

        private fun toggleMuted() {
            val state = mutableUiState.value
            val conversationId = state.conversationId ?: return
            viewModelScope.launch {
                if (setConversationMuted(conversationId, !state.isMuted)) {
                    mutableUiState.value =
                        mutableUiState.value.copy(isOverflowMenuVisible = false, error = null)
                } else {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isOverflowMenuVisible = false,
                            error = ConversationError.ActionFailed,
                        )
                }
            }
        }

        private fun setBlocked(blocked: Boolean) {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            viewModelScope.launch {
                if (setConversationBlocked(contactId, blocked)) {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isBlockConfirmationVisible = false,
                            isOverflowMenuVisible = false,
                            error = null,
                        )
                } else {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isBlockConfirmationVisible = false,
                            error = ConversationError.ActionFailed,
                        )
                }
            }
        }

        private fun renameCurrentContact() {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            if (state.renameDisplayName.isBlank()) return
            viewModelScope.launch {
                if (renameContact(contactId, state.renameDisplayName)) {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isRenameDialogVisible = false,
                            renameDisplayName = "",
                            error = null,
                        )
                } else {
                    mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                }
            }
        }

        private fun deleteCurrentConversation() {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            val conversationId = state.conversationId ?: return
            viewModelScope.launch {
                if (deleteConversation(conversationId, contactId, state.removeContactOnDelete)) {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isDeleteConfirmationVisible = false,
                            removeContactOnDelete = false,
                        )
                    emitEvent(ConversationUiEvent.NavigateBack)
                } else {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isDeleteConfirmationVisible = false,
                            error = ConversationError.ActionFailed,
                        )
                }
            }
        }

        private fun retryFailedMessage(messageId: MessageId) {
            viewModelScope.launch {
                when (retryMessageUseCase(messageId)) {
                    is MessageRetryResult.Retried -> {
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageRetryQueued))
                    }

                    MessageRetryResult.NotFound,
                    MessageRetryResult.NotFailed,
                    MessageRetryResult.BlockedContact,
                    MessageRetryResult.PersistenceFailure,
                    -> {
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageRetryFailed))
                    }
                }
            }
        }

        private fun deleteSelectedMessage() {
            val messageId = mutableUiState.value.selectedMessageId ?: return
            viewModelScope.launch {
                if (deleteMessageLocally(messageId)) {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isDeleteMessageConfirmationVisible = false,
                            selectedMessageId = null,
                        )
                    emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageDeleted))
                } else {
                    mutableUiState.value =
                        mutableUiState.value.copy(
                            isDeleteMessageConfirmationVisible = false,
                            selectedMessageId = null,
                        )
                    emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageDeleteFailed))
                }
            }
        }

        private fun jumpToReply(messageId: MessageId) {
            val exists = mutableUiState.value.messages.any { it.id == messageId }
            if (exists) {
                mutableUiState.value =
                    mutableUiState.value.copy(
                        jumpRequestMessageId = messageId,
                        highlightedMessageId = messageId,
                    )
            } else {
                emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.OriginalMessageNotFound))
            }
        }

        private fun openSafetyNumber() {
            val contactId = mutableUiState.value.contactId ?: return
            safetyNumberJob?.cancel()
            mutableUiState.value =
                mutableUiState.value.copy(
                    isSafetyNumberVisible = true,
                    safetyNumber =
                        SafetyNumberUiState(
                            isLoading = true,
                            trustState = mutableUiState.value.contact?.trustState,
                        ),
                )
            safetyNumberJob =
                viewModelScope.launch {
                    when (val result = loadSafetyNumberUseCase(contactId)) {
                        is ContactSafetyNumberResult.Available -> {
                            val fingerprintBytes = result.value.scannableFingerprintBytes
                            val encoded =
                                try {
                                    Base64.getEncoder().withoutPadding().encodeToString(fingerprintBytes)
                                } finally {
                                    fingerprintBytes.fill(0)
                                }
                            val digits = result.value.digits.chunked(5)
                            mutableUiState.value =
                                mutableUiState.value.copy(
                                    safetyNumber =
                                        mutableUiState.value.safetyNumber.copy(
                                            isLoading = false,
                                            digits = digits,
                                            qrPayloadBase64 = encoded,
                                            error = if (digits.size == 12) null else SafetyNumberError.LoadFailed,
                                        ),
                                )
                        }

                        ContactSafetyNumberResult.IdentityUnavailable -> {
                            mutableUiState.value =
                                mutableUiState.value.copy(
                                    safetyNumber =
                                        mutableUiState.value.safetyNumber.copy(
                                            isLoading = false,
                                            error = SafetyNumberError.Unavailable,
                                        ),
                                )
                        }

                        ContactSafetyNumberResult.UnknownContact,
                        ContactSafetyNumberResult.CryptographicFailure,
                        -> {
                            mutableUiState.value =
                                mutableUiState.value.copy(
                                    safetyNumber =
                                        mutableUiState.value.safetyNumber.copy(
                                            isLoading = false,
                                            error = SafetyNumberError.LoadFailed,
                                        ),
                                )
                        }
                    }
                }
        }

        private fun closeSafetyNumber() {
            safetyNumberJob?.cancel()
            mutableUiState.value =
                mutableUiState.value.copy(
                    isSafetyNumberVisible = false,
                    safetyNumber =
                        SafetyNumberUiState(
                            trustState = mutableUiState.value.contact?.trustState,
                            selectedTab = SafetyNumberTab.ShowCode,
                        ),
                )
        }

        @Suppress("LongMethod", "ReturnCount")
        private fun verifyScannedPayload(payload: String) {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            if (state.safetyNumber.scanState is SafetyNumberScanState.Mismatch) return
            if (state.safetyNumber.isVerifying) return
            mutableUiState.value =
                state.copy(
                    safetyNumber =
                        state.safetyNumber.copy(
                            isVerifying = true,
                            error = null,
                        ),
                )
            viewModelScope.launch {
                when (verifyScannedSafetyNumberUseCase(contactId, payload)) {
                    VerifyScannedSafetyNumberResult.Verified -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        trustState = ContactTrustState.VERIFIED,
                                        selectedTab = SafetyNumberTab.ShowCode,
                                        scanState = SafetyNumberScanState.Match,
                                    ),
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.TrustVerified))
                    }

                    VerifyScannedSafetyNumberResult.Mismatch -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        scanState = SafetyNumberScanState.Mismatch,
                                    ),
                            )
                    }

                    VerifyScannedSafetyNumberResult.InvalidFormat -> {
                        val nowMillis = System.currentTimeMillis()
                        if (
                            payload != lastInvalidPayload ||
                            nowMillis - lastInvalidPayloadAtMillis >= INVALID_FORMAT_COOLDOWN_MILLIS
                        ) {
                            lastInvalidPayload = payload
                            lastInvalidPayloadAtMillis = nowMillis
                            mutableUiState.value =
                                mutableUiState.value.copy(
                                    safetyNumber =
                                        mutableUiState.value.safetyNumber.copy(
                                            isVerifying = false,
                                            scanState = SafetyNumberScanState.InvalidFormat,
                                        ),
                                )
                        }
                    }

                    VerifyScannedSafetyNumberResult.Failed -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        error = SafetyNumberError.VerificationFailed,
                                    ),
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.TrustUpdateFailed))
                    }
                }
            }
        }

        @Suppress("ReturnCount")
        private fun runSafetyNumberVerification() {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            val trustState = state.contact?.trustState ?: return
            if (state.safetyNumber.isVerifying || trustState == ContactTrustState.PENDING_TOFU) return
            mutableUiState.value =
                state.copy(safetyNumber = state.safetyNumber.copy(isVerifying = true, error = null))
            viewModelScope.launch {
                when (verifySafetyNumberUseCase(contactId, trustState)) {
                    VerifySafetyNumberResult.Verified -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        trustState = ContactTrustState.VERIFIED,
                                    ),
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.TrustVerified))
                    }

                    VerifySafetyNumberResult.NotReady -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        error = SafetyNumberError.Unavailable,
                                    ),
                            )
                    }

                    VerifySafetyNumberResult.Failed -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        error = SafetyNumberError.VerificationFailed,
                                    ),
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.TrustUpdateFailed))
                    }
                }
            }
        }

        private fun acceptPendingIdentity() {
            val state = mutableUiState.value
            val contactId = state.contactId ?: return
            if (state.contact?.trustState != ContactTrustState.CHANGED) return
            mutableUiState.value =
                state.copy(safetyNumber = state.safetyNumber.copy(isVerifying = true, error = null))
            viewModelScope.launch {
                when (acceptChangedIdentityUseCase(contactId)) {
                    AcceptChangedIdentityResult.Accepted -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        trustState = ContactTrustState.TOFU,
                                    ),
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.TrustAccepted))
                    }

                    AcceptChangedIdentityResult.Failed -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                safetyNumber =
                                    mutableUiState.value.safetyNumber.copy(
                                        isVerifying = false,
                                        error = SafetyNumberError.VerificationFailed,
                                    ),
                            )
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.TrustUpdateFailed))
                    }
                }
            }
        }

        private fun emitEvent(event: ConversationUiEvent) {
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { eventChannel.send(event) }
        }

        private fun List<Message>.chronological(): List<Message> =
            sortedWith(compareBy<Message> { it.sentAtMillis }.thenBy { it.id.value })

        private companion object {
            const val KEY_CONTACT_ID = "conversation.contactId"
            const val KEY_PENDING_IMAGE_PATHS = "conversation.pendingImage.paths"
            const val KEY_PENDING_IMAGE_NAMES = "conversation.pendingImage.names"
            const val KEY_PENDING_IMAGE_CONTENT_TYPES = "conversation.pendingImage.contentTypes"
            const val KEY_PENDING_IMAGE_CAPTION = "conversation.pendingImage.caption"
            const val KEY_PENDING_IMAGE_MODE = "conversation.pendingImage.mode"
            const val KEY_PENDING_IMAGE_SELECTED_INDEX = "conversation.pendingImage.selectedIndex"
            const val KEY_CAMERA_CAPTURE_URI = "conversation.cameraCapture.uri"
            const val KEY_CAMERA_CAPTURE_PATH = "conversation.cameraCapture.path"
            const val MAX_DISPLAY_NAME_LENGTH = 64
            const val INVALID_FORMAT_COOLDOWN_MILLIS = 2000L
            const val MIN_VOICE_MEMO_DURATION_MILLIS = 350L
            const val DEFAULT_VOICE_MEMO_PLAYBACK_SPEED = 1.0f
        }
    }
