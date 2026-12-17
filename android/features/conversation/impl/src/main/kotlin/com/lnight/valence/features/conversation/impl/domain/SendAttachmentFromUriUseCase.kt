package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.AppError
import com.lnight.valence.core.common.AppResult
import com.lnight.valence.core.common.AttachmentTransferFailure
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Message
import javax.inject.Inject

class SendAttachmentFromUriUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
        private val sendAttachmentUseCase: SendAttachmentUseCase,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            uri: String,
            temporarySourcePath: String? = null,
        ): AppResult<Message> {
            val stagedResult = attachmentTransferRepository.stageSource(uri)
            val staged =
                stagedResult.getOrElse {
                    temporarySourcePath?.let { attachmentTransferRepository.deleteTemporarySource(it) }
                    return AppResult.Failure(
                        AppError.AttachmentTransfer(AttachmentTransferFailure.UploadFailed),
                    )
                }
            return try {
                sendAttachmentUseCase(
                    contactId = contactId,
                    sourcePath = staged.filePath,
                    fileName = staged.fileName,
                    contentType = staged.contentType,
                )
            } finally {
                attachmentTransferRepository.deleteStagedFile(staged.filePath)
                temporarySourcePath?.let { attachmentTransferRepository.deleteTemporarySource(it) }
            }
        }
    }
