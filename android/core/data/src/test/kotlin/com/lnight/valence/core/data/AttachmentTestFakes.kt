package com.lnight.valence.core.data

import com.lnight.valence.core.database.AttachmentTransferState
import com.lnight.valence.core.database.LocalAttachmentStore
import com.lnight.valence.core.database.StoredAttachment
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler

internal object EmptyLocalAttachmentStore : LocalAttachmentStore {
    override suspend fun insertForMessage(
        messageId: MessageId,
        references: List<AttachmentReference>,
        transferState: AttachmentTransferState,
    ) = Unit

    override suspend fun getForMessage(messageId: MessageId): List<StoredAttachment> = emptyList()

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
