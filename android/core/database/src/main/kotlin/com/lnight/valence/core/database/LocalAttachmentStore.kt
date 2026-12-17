package com.lnight.valence.core.database

import com.lnight.valence.core.model.AttachmentLocalState
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import kotlinx.coroutines.flow.Flow

interface LocalAttachmentStore {
    suspend fun insertForMessage(
        messageId: MessageId,
        references: List<AttachmentReference>,
        transferState: AttachmentTransferState,
        localStates: List<AttachmentLocalState> = emptyList(),
    )

    suspend fun getForMessage(messageId: MessageId): List<StoredAttachment>

    fun observeForConversation(conversationId: ConversationId): Flow<List<StoredAttachment>>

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
