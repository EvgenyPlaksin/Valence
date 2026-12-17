package com.lnight.valence.features.conversation.impl.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.VoiceMemoRecordingState
import com.lnight.valence.core.model.repository.MessageRetryResult
import com.lnight.valence.features.conversation.impl.domain.AcceptChangedIdentityResult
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
import com.lnight.valence.features.conversation.impl.domain.SendMessageUseCase
import com.lnight.valence.features.conversation.impl.domain.SendVoiceMemoUseCase
import com.lnight.valence.features.conversation.impl.domain.SetConversationBlockedUseCase
import com.lnight.valence.features.conversation.impl.domain.SetConversationMutedUseCase
import com.lnight.valence.features.conversation.impl.domain.VerifySafetyNumberResult
import com.lnight.valence.features.conversation.impl.domain.VerifySafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.VerifyScannedSafetyNumberResult
import com.lnight.valence.features.conversation.impl.domain.VerifyScannedSafetyNumberUseCase
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoPlaybackAction
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoPlaybackUseCase
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoRecordingAction
import com.lnight.valence.features.conversation.impl.domain.VoiceMemoRecordingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.util.Base64
import javax.inject.Inject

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
        private val sendAttachmentFromUri: SendAttachmentFromUriUseCase,
        private val sendVoiceMemo: SendVoiceMemoUseCase,
        private val voiceMemoRecording: VoiceMemoRecordingUseCase,
        private val voiceMemoPlayback: VoiceMemoPlaybackUseCase,
        private val copyAttachmentForExternalUse: CopyAttachmentForExternalUseCase,
    ) : ViewModel() {
        private val mutableUiState = MutableStateFlow(ConversationUiState())
        val uiState = mutableUiState.asStateFlow()

        private val eventChannel = Channel<ConversationUiEvent>(Channel.BUFFERED)
        val events = eventChannel.receiveAsFlow()

        private var detailJob: kotlinx.coroutines.Job? = null
        private var attachmentJob: kotlinx.coroutines.Job? = null
        private var observedAttachmentConversationId: ConversationId? = null
        private var safetyNumberJob: kotlinx.coroutines.Job? = null
        private var lastInvalidPayload: String? = null
        private var lastInvalidPayloadAtMillis = 0L
        private var hasQueuedOutboundMessage = false
        private var isVoiceMemoPermissionPending = false

        init {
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
                    sendAttachment(action.uri, action.temporarySourcePath)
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
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Play(action.filePath))
                }

                ConversationUiAction.PauseVoiceMemo -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Pause)
                }

                is ConversationUiAction.SeekVoiceMemo -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Seek(action.positionMs))
                }

                ConversationUiAction.CycleVoiceMemoSpeed -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.CycleSpeed)
                }

                ConversationUiAction.ReleaseVoiceMemoPlayer -> {
                    runVoiceMemoPlayback(VoiceMemoPlaybackAction.Release)
                }

                is ConversationUiAction.OpenImageViewer -> {
                    val attachment = mutableUiState.value.attachments.firstOrNull { it.blobId == action.blobId }
                    mutableUiState.value = mutableUiState.value.copy(fullscreenImage = attachment)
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
            if (mutableUiState.value.contactId != contactId) {
                hasQueuedOutboundMessage = false
            }
            detailJob?.cancel()
            attachmentJob?.cancel()
            observedAttachmentConversationId = null
            mutableUiState.value = ConversationUiState(contactId = contactId, isLoading = true)
            detailJob =
                viewModelScope.launch {
                    observeConversationDetailUseCase(contactId)
                        .catch {
                            mutableUiState.value =
                                mutableUiState.value.copy(isLoading = false, error = ConversationError.LoadFailed)
                        }.collect { detail ->
                            hasQueuedOutboundMessage =
                                hasQueuedOutboundMessage ||
                                detail?.messages?.any {
                                    it.direction == com.lnight.valence.core.model.MessageDirection.Outbound
                                } == true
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
                                detail?.conversation?.id?.let { markConversationRead(it) }
                            }
                        }
                }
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
                                mutableUiState.value.copy(error = ConversationError.ActionFailed)
                        }.collect { attachments ->
                            mutableUiState.value = mutableUiState.value.copy(attachments = attachments)
                        }
                }
        }

        private fun sendAttachment(
            uri: String,
            temporarySourcePath: String?,
        ) {
            val contactId = mutableUiState.value.contactId ?: return
            mutableUiState.value = mutableUiState.value.copy(isSending = true, error = null)
            viewModelScope.launch {
                when (sendAttachmentFromUri(contactId, uri, temporarySourcePath)) {
                    is com.lnight.valence.core.common.AppResult.Success -> {
                        mutableUiState.value = mutableUiState.value.copy(isSending = false)
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued))
                        hasQueuedOutboundMessage = true
                    }

                    is com.lnight.valence.core.common.AppResult.Failure -> {
                        mutableUiState.value =
                            mutableUiState.value.copy(isSending = false, error = ConversationError.SendFailed)
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.AttachmentFailed))
                    }
                }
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
                    } else {
                        mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                    }
                    return@launch
                }
                mutableUiState.value = mutableUiState.value.copy(isRecordingLocked = false, isSending = true)
                when (sendVoiceMemo(contactId, recording)) {
                    is com.lnight.valence.core.common.AppResult.Success -> {
                        mutableUiState.value = mutableUiState.value.copy(isSending = false)
                        emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued))
                        hasQueuedOutboundMessage = true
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
                }
            }
        }

        private fun runVoiceMemoRecordingControl(action: VoiceMemoRecordingAction) {
            viewModelScope.launch {
                if (voiceMemoRecording(action).isFailure) {
                    mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                }
            }
        }

        private fun runVoiceMemoPlayback(action: VoiceMemoPlaybackAction) {
            viewModelScope.launch {
                if (voiceMemoPlayback(action).isFailure) {
                    mutableUiState.value = mutableUiState.value.copy(error = ConversationError.ActionFailed)
                }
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
                        val showQueuedSnackbar = !hasQueuedOutboundMessage
                        hasQueuedOutboundMessage = true
                        mutableUiState.value =
                            mutableUiState.value.copy(
                                composerText = "",
                                replyTo = null,
                                isSending = false,
                            )
                        if (showQueuedSnackbar) {
                            emitEvent(ConversationUiEvent.ShowSnackbar(ConversationSnackbar.MessageQueued))
                        }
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
                !isMessagingPaused &&
                contact?.blocked != true &&
                composerText.isNotBlank()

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
                    mutableUiState.value = mutableUiState.value.copy(isOverflowMenuVisible = false)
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
            viewModelScope.launch { eventChannel.send(event) }
        }

        private fun List<Message>.chronological(): List<Message> =
            sortedWith(compareBy<Message> { it.sentAtMillis }.thenBy { it.id.value })

        private companion object {
            const val MAX_DISPLAY_NAME_LENGTH = 64
            const val INVALID_FORMAT_COOLDOWN_MILLIS = 2000L
            const val MIN_VOICE_MEMO_DURATION_MILLIS = 1000L
        }
    }
