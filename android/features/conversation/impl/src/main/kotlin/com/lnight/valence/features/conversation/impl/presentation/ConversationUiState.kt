package com.lnight.valence.features.conversation.impl.presentation

import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.StagedAttachment
import com.lnight.valence.core.model.VoiceMemoPlayerState
import com.lnight.valence.core.model.VoiceMemoRecordingState

data class ConversationUiState(
    val contactId: ContactId? = null,
    val conversationId: ConversationId? = null,
    val contact: Contact? = null,
    val messages: List<Message> = emptyList(),
    val attachments: List<AttachmentPresentation> = emptyList(),
    val recordingState: VoiceMemoRecordingState = VoiceMemoRecordingState.Idle,
    val playerState: VoiceMemoPlayerState = VoiceMemoPlayerState(),
    val voiceMemoPlaybackSpeeds: Map<String, Float> = emptyMap(),
    val isRecordingLocked: Boolean = false,
    val fullscreenImage: AttachmentPresentation? = null,
    val pendingImage: PendingImageSend? = null,
    val pendingCameraCapture: PendingCameraCapture? = null,
    val hasStaleDeliveryKey: Boolean = false,
    val isMuted: Boolean = false,
    val composerText: String = "",
    val replyTo: Message? = null,
    val isLoading: Boolean = false,
    val isSending: Boolean = false,
    val isAttachmentSheetVisible: Boolean = false,
    val isOverflowMenuVisible: Boolean = false,
    val isSafetyNumberVisible: Boolean = false,
    val isBlockConfirmationVisible: Boolean = false,
    val isDeleteConfirmationVisible: Boolean = false,
    val isRenameDialogVisible: Boolean = false,
    val renameDisplayName: String = "",
    val removeContactOnDelete: Boolean = false,
    val selectedMessageId: MessageId? = null,
    val isMessageActionsVisible: Boolean = false,
    val isDeleteMessageConfirmationVisible: Boolean = false,
    val highlightedMessageId: MessageId? = null,
    val jumpRequestMessageId: MessageId? = null,
    val safetyNumber: SafetyNumberUiState = SafetyNumberUiState(),
    val error: ConversationError? = null,
) {
    val isMessagingPaused: Boolean
        get() = hasStaleDeliveryKey || contact?.trustState == ContactTrustState.CHANGED
}

data class PendingImageSend(
    val attachments: List<StagedAttachment>,
    val caption: String = "",
    val imageSendMode: ImageSendMode = ImageSendMode.Standard,
    val selectedIndex: Int = 0,
)

data class PendingCameraCapture(
    val uri: String,
    val temporarySourcePath: String,
)

internal const val MAX_PENDING_IMAGES = 10

data class SafetyNumberUiState(
    val isLoading: Boolean = false,
    val digits: List<String> = emptyList(),
    val qrPayloadBase64: String? = null,
    val trustState: ContactTrustState? = null,
    val isVerifying: Boolean = false,
    val selectedTab: SafetyNumberTab = SafetyNumberTab.ShowCode,
    val cameraPermission: SafetyNumberCameraPermission = SafetyNumberCameraPermission.Unknown,
    val cameraFailure: SafetyNumberCameraFailure? = null,
    val torchAvailable: Boolean = false,
    val torchEnabled: Boolean = false,
    val scanState: SafetyNumberScanState = SafetyNumberScanState.Active,
    val error: SafetyNumberError? = null,
)

enum class SafetyNumberTab {
    ShowCode,
    ScanCode,
}

enum class SafetyNumberCameraPermission {
    Unknown,
    Granted,
    Denied,
}

enum class SafetyNumberCameraFailure {
    Unavailable,
}

sealed interface SafetyNumberScanState {
    data object Active : SafetyNumberScanState

    data object InvalidFormat : SafetyNumberScanState

    data object Mismatch : SafetyNumberScanState

    data object Match : SafetyNumberScanState
}

enum class ConversationError {
    LoadFailed,
    SendFailed,
    AttachmentsLoadFailed,
    ActionFailed,
}

enum class SafetyNumberError {
    Unavailable,
    LoadFailed,
    VerificationFailed,
}

sealed interface ConversationUiAction {
    data class Load(
        val contactId: ContactId,
    ) : ConversationUiAction

    data object NavigateBack : ConversationUiAction

    data object OpenSafetyNumber : ConversationUiAction

    data object CloseSafetyNumber : ConversationUiAction

    data object VerifySafetyNumber : ConversationUiAction

    data object AcceptChangedIdentity : ConversationUiAction

    data class SelectSafetyNumberTab(
        val tab: SafetyNumberTab,
    ) : ConversationUiAction

    data class CameraPermissionChanged(
        val granted: Boolean,
    ) : ConversationUiAction

    data object CameraUnavailable : ConversationUiAction

    data class ScannedSafetyPayload(
        val payload: String,
    ) : ConversationUiAction

    data object ScanAgain : ConversationUiAction

    data object ToggleSafetyNumberTorch : ConversationUiAction

    data class TorchAvailabilityChanged(
        val available: Boolean,
    ) : ConversationUiAction

    data object OpenAddContact : ConversationUiAction

    data object ToggleAttachmentSheet : ConversationUiAction

    data object DismissAttachmentSheet : ConversationUiAction

    data class AttachmentOptionSelected(
        val option: AttachmentPickerOption,
    ) : ConversationUiAction

    data class AttachmentSourceSelected(
        val uri: String,
        val temporarySourcePath: String? = null,
    ) : ConversationUiAction

    data class AttachmentSourcesSelected(
        val uris: List<String>,
    ) : ConversationUiAction

    data class CameraCaptureStarted(
        val uri: String,
        val temporarySourcePath: String,
    ) : ConversationUiAction

    data class CameraCaptureCompleted(
        val captured: Boolean,
    ) : ConversationUiAction

    data class UpdateImageCaption(
        val value: String,
    ) : ConversationUiAction

    data class SetImageSendMode(
        val imageSendMode: ImageSendMode,
    ) : ConversationUiAction

    data class SelectPendingImage(
        val index: Int,
    ) : ConversationUiAction

    data class RemovePendingImage(
        val index: Int,
    ) : ConversationUiAction

    data object AddMoreImages : ConversationUiAction

    data object SendPendingImage : ConversationUiAction

    data object DismissImagePreview : ConversationUiAction

    data object AttachmentSourceFailed : ConversationUiAction

    data object StartVoiceMemoRecording : ConversationUiAction

    data object RequestVoiceMemoPermission : ConversationUiAction

    data class VoiceMemoPermissionChanged(
        val granted: Boolean,
    ) : ConversationUiAction

    data object StopVoiceMemoRecording : ConversationUiAction

    data object PauseVoiceMemoRecording : ConversationUiAction

    data object ResumeVoiceMemoRecording : ConversationUiAction

    data object CancelVoiceMemoRecording : ConversationUiAction

    data object LockVoiceMemoRecording : ConversationUiAction

    data class PlayVoiceMemo(
        val filePath: String,
        val startPositionMs: Int = 0,
    ) : ConversationUiAction

    data object PauseVoiceMemo : ConversationUiAction

    data class SeekVoiceMemo(
        val positionMs: Int,
    ) : ConversationUiAction

    data class CycleVoiceMemoSpeed(
        val blobId: String,
    ) : ConversationUiAction

    data object ReleaseVoiceMemoPlayer : ConversationUiAction

    data class OpenImageViewer(
        val blobId: String,
    ) : ConversationUiAction

    data object CloseImageViewer : ConversationUiAction

    data class RequestOpenAttachment(
        val blobId: String,
    ) : ConversationUiAction

    data class RequestShareAttachment(
        val blobId: String,
    ) : ConversationUiAction

    data object ToggleOverflowMenu : ConversationUiAction

    data object DismissOverflowMenu : ConversationUiAction

    data object ToggleMuted : ConversationUiAction

    data object RequestRename : ConversationUiAction

    data class UpdateRenameDisplayName(
        val value: String,
    ) : ConversationUiAction

    data object DismissRename : ConversationUiAction

    data object ConfirmRename : ConversationUiAction

    data object RequestBlock : ConversationUiAction

    data object DismissBlockConfirmation : ConversationUiAction

    data object ConfirmBlock : ConversationUiAction

    data object Unblock : ConversationUiAction

    data object RequestDelete : ConversationUiAction

    data object DismissDeleteConfirmation : ConversationUiAction

    data class SetRemoveContactOnDelete(
        val remove: Boolean,
    ) : ConversationUiAction

    data object ConfirmDelete : ConversationUiAction

    data class UpdateComposerText(
        val value: String,
    ) : ConversationUiAction

    data object SendMessage : ConversationUiAction

    data class StartReply(
        val messageId: MessageId,
    ) : ConversationUiAction

    data object ClearReply : ConversationUiAction

    data class RetryMessage(
        val messageId: MessageId,
    ) : ConversationUiAction

    data class ShowMessageActions(
        val messageId: MessageId,
    ) : ConversationUiAction

    data object DismissMessageActions : ConversationUiAction

    data object StartReplyFromMenu : ConversationUiAction

    data object CopySelectedMessage : ConversationUiAction

    data object RequestDeleteSelectedMessage : ConversationUiAction

    data object DismissDeleteSelectedMessage : ConversationUiAction

    data object ConfirmDeleteSelectedMessage : ConversationUiAction

    data class JumpToReply(
        val messageId: MessageId,
    ) : ConversationUiAction

    data object ClearMessageHighlight : ConversationUiAction

    data object DismissError : ConversationUiAction
}

sealed interface ConversationUiEvent {
    data object NavigateBack : ConversationUiEvent

    data object OpenAddContactInPaste : ConversationUiEvent

    data class LaunchAttachmentPicker(
        val option: AttachmentPickerOption,
    ) : ConversationUiEvent

    data object RequestVoiceMemoPermission : ConversationUiEvent

    data class OpenExternalAttachment(
        val localPath: String,
        val contentType: String,
    ) : ConversationUiEvent

    data class ShareAttachment(
        val localPath: String,
        val contentType: String,
    ) : ConversationUiEvent

    data class ShowSnackbar(
        val message: ConversationSnackbar,
    ) : ConversationUiEvent
}

enum class ConversationSnackbar {
    MessageQueued,
    MessageRetryQueued,
    MessageRetryFailed,
    AttachmentPickerDeferred,
    TrustVerified,
    TrustAccepted,
    TrustUpdateFailed,
    MessageCopied,
    MessageDeleted,
    MessageDeleteFailed,
    OriginalMessageNotFound,
    VoiceMemoTooShort,
    AttachmentFailed,
    ImageSelectionLimitReached,
    VoiceMemoPermissionDenied,
}

enum class AttachmentPickerOption {
    Gallery,
    Camera,
    File,
}
