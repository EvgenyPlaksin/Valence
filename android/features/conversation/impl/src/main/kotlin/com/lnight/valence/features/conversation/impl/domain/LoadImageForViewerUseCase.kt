package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.AttachmentTransferRepository
import javax.inject.Inject

class LoadImageForViewerUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
    ) {
        suspend operator fun invoke(localPath: String): Result<ByteArray> =
            attachmentTransferRepository.loadImageForViewer(localPath)
    }
