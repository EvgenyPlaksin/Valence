package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.StagedAttachment
import javax.inject.Inject

class StageAttachmentSourceUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        suspend operator fun invoke(
            uri: String,
            temporarySourcePath: String? = null,
        ): Result<StagedAttachment> =
            try {
                attachmentTransferRepository.stageSource(uri)
            } finally {
                temporarySourcePath?.let { attachmentTransferRepository.deleteTemporarySource(it) }
            }
    }
