package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.AppError
import com.lnight.valence.core.common.AppResult
import com.lnight.valence.core.common.AttachmentTransferFailure
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.common.PersistenceFailure
import com.lnight.valence.core.common.ValidationFailure
import com.lnight.valence.core.model.AttachmentLocalState
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ImageSendMode
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.StagedAttachment
import com.lnight.valence.core.model.UploadedAttachment
import com.lnight.valence.core.model.repository.MessageEnqueueFailure
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import javax.inject.Inject

class SendImagesUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
        private val messageRepository: MessageRepository,
        private val idGenerator: IdGenerator,
        private val clock: Clock,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            attachments: List<StagedAttachment>,
            caption: String,
            imageSendMode: ImageSendMode,
        ): AppResult<Message> {
            if (attachments.isEmpty()) {
                return AppResult.Failure(
                    AppError.AttachmentTransfer(AttachmentTransferFailure.UploadFailed),
                )
            }
            return when (val uploadResult = uploadAttachments(attachments, imageSendMode)) {
                is AppResult.Success -> enqueueImages(contactId, uploadResult.value, caption)
                is AppResult.Failure -> uploadResult
            }
        }

        private suspend fun uploadAttachments(
            attachments: List<StagedAttachment>,
            imageSendMode: ImageSendMode,
        ): AppResult<List<UploadedAttachment>> {
            val uploaded = mutableListOf<UploadedAttachment>()
            for (staged in attachments) {
                val result =
                    attachmentTransferRepository.upload(
                        sourcePath = staged.filePath,
                        fileName = staged.fileName,
                        contentType = staged.contentType,
                        durationMs = null,
                        waveform = null,
                        imageSendMode = imageSendMode,
                    )
                val value =
                    result.getOrElse {
                        deleteCachedFiles(uploaded)
                        return AppResult.Failure(
                            AppError.AttachmentTransfer(AttachmentTransferFailure.UploadFailed),
                        )
                    }
                uploaded += value
            }
            return AppResult.Success(uploaded)
        }

        private suspend fun enqueueImages(
            contactId: ContactId,
            attachments: List<UploadedAttachment>,
            caption: String,
        ): AppResult<Message> {
            val message = createMessage(attachments, caption)
            return when (val result = messageRepository.enqueue(contactId, message)) {
                is MessageEnqueueResult.Enqueued -> {
                    AppResult.Success(result.message)
                }

                is MessageEnqueueResult.Failed -> {
                    deleteCachedFiles(attachments)
                    when (result.reason) {
                        MessageEnqueueFailure.UnknownContact -> {
                            AppResult.Failure(AppError.Validation(ValidationFailure.UnknownContact))
                        }

                        MessageEnqueueFailure.BlockedContact -> {
                            AppResult.Failure(AppError.Validation(ValidationFailure.BlockedContact))
                        }

                        MessageEnqueueFailure.Persistence -> {
                            AppResult.Failure(AppError.Persistence(PersistenceFailure.WriteFailed))
                        }
                    }
                }
            }
        }

        private fun createMessage(
            attachments: List<UploadedAttachment>,
            caption: String,
        ): Message {
            val nowMillis = clock.nowMillis()
            return Message(
                id = idGenerator.newMessageId(),
                conversationId = idGenerator.newConversationId(),
                direction = MessageDirection.Outbound,
                status = MessageStatus.Pending,
                kind = MessageKind.Attachment,
                body = caption.trim().takeIf(String::isNotEmpty),
                replyToId = null,
                sentAtMillis = nowMillis,
                serverSeq = null,
                serverTsMillis = null,
                receivedAtMillis = null,
                createdAtMillis = nowMillis,
                attachments = attachments.map(UploadedAttachment::reference),
                localAttachments =
                    attachments.map { attachment ->
                        AttachmentLocalState(
                            blobId = attachment.reference.blobId,
                            state = AttachmentState.UPLOADED,
                            localPath = attachment.localPath,
                        )
                    },
            )
        }

        private suspend fun deleteCachedFiles(attachments: List<UploadedAttachment>) {
            attachments.forEach { attachment ->
                attachmentTransferRepository.deleteCachedFile(attachment.localPath)
            }
        }
    }
