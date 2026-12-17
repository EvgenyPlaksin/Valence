package com.lnight.valence.core.database

import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.MessageId

interface LocalAttachmentStore {
    suspend fun insertForMessage(
        messageId: MessageId,
        references: List<AttachmentReference>,
        transferState: AttachmentTransferState,
    )

    suspend fun getForMessage(messageId: MessageId): List<StoredAttachment>

    suspend fun getPendingDownloads(limit: Int): List<StoredAttachment>

    suspend fun updateTransfer(
        id: String,
        transferState: AttachmentTransferState,
        localPath: String? = null,
    )
}

data class StoredAttachment(
    val id: String,
    val messageId: MessageId,
    val reference: AttachmentReference,
    val transferState: AttachmentTransferState,
    val localPath: String?,
)

enum class AttachmentTransferState {
    PENDING_UPLOAD,
    UPLOADED,
    PENDING_DOWNLOAD,
    DOWNLOADED,
    FAILED,
}
