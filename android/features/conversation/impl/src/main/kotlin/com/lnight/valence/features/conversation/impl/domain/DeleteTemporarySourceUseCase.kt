package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.AttachmentTransferRepository
import javax.inject.Inject

class DeleteTemporarySourceUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        suspend operator fun invoke(filePath: String) {
            attachmentTransferRepository.deleteTemporarySource(filePath)
        }
    }
