package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.AttachmentTransferRepository
import javax.inject.Inject

class DeleteStagedAttachmentUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        suspend operator fun invoke(filePath: String) {
            attachmentTransferRepository.deleteStagedFile(filePath)
        }
    }
