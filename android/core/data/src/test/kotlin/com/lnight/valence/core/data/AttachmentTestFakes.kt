package com.lnight.valence.core.data

import com.lnight.valence.core.database.AttachmentTransferState
import com.lnight.valence.core.database.LocalAttachmentStore
import com.lnight.valence.core.database.StoredAttachment
import com.lnight.valence.core.model.AttachmentLocalState
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal object EmptyLocalAttachmentStore : LocalAttachmentStore {
    override suspend fun insertForMessage(
        messageId: MessageId,
        references: List<AttachmentReference>,
        transferState: AttachmentTransferState,
        localStates: List<AttachmentLocalState>,
    ) = Unit

    override suspend fun getForMessage(messageId: MessageId): List<StoredAttachment> = emptyList()

    override fun observeForConversation(conversationId: ConversationId): Flow<List<StoredAttachment>> = emptyFlow()

    override suspend fun getPendingDownloads(limit: Int): List<StoredAttachment> = emptyList()

    override suspend fun updateTransfer(
        id: String,
        transferState: AttachmentTransferState,
        localPath: String?,
    ) = Unit
}

internal object NoOpAttachmentDownloadWorkScheduler : AttachmentDownloadWorkScheduler {
    override fun scheduleNow() = Unit
}
