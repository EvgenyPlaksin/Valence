package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.AttachmentPresentation
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ConversationId
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveConversationAttachmentsUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        operator fun invoke(conversationId: ConversationId): Flow<List<AttachmentPresentation>> =
            attachmentTransferRepository.observeConversation(conversationId)
    }

class CopyAttachmentForExternalUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        suspend operator fun invoke(localPath: String): Result<String> =
            attachmentTransferRepository.copyForExternalUse(localPath)
    }
