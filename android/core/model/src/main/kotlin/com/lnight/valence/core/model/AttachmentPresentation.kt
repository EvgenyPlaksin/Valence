package com.lnight.valence.core.model

data class StagedAttachment(
    val filePath: String,
    val fileName: String?,
    val contentType: String,
    val previewBytes: ByteArray? = null,
)

data class UploadedAttachment(
    val reference: AttachmentReference,
    val localPath: String,
)

data class AttachmentLocalState(
    val blobId: String,
    val state: AttachmentState,
    val localPath: String?,
)

enum class AttachmentState {
    PENDING_UPLOAD,
    UPLOADED,
    PENDING_DOWNLOAD,
    DOWNLOADED,
    FAILED,
}

data class AttachmentPresentation(
    val id: String,
    val messageId: MessageId,
    val blobId: String,
    val contentType: String,
    val sizeBytes: Long,
    val fileName: String?,
    val durationMs: Long?,
    val waveform: List<Int>?,
    val state: AttachmentState,
    val localPath: String?,
    val previewBytes: ByteArray?,
)
