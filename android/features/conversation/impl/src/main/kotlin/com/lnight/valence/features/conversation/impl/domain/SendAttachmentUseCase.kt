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
import com.lnight.valence.core.model.UploadedAttachment
import com.lnight.valence.core.model.repository.MessageEnqueueFailure
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import javax.inject.Inject

class SendAttachmentUseCase
    @Inject
    constructor(
        private val attachmentTransferRepository: AttachmentTransferRepository,
        private val messageRepository: MessageRepository,
        private val idGenerator: IdGenerator,
        private val clock: Clock,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            sourcePath: String,
            fileName: String?,
            contentType: String,
            durationMs: Long? = null,
            waveform: List<Int>? = null,
            caption: String? = null,
            imageSendMode: ImageSendMode = ImageSendMode.Standard,
        ): AppResult<Message> {
            val attachment =
                attachmentTransferRepository
                    .upload(
                        sourcePath = sourcePath,
                        fileName = fileName,
                        contentType = contentType,
                        durationMs = durationMs,
                        waveform = waveform,
                        imageSendMode = imageSendMode,
                    ).getOrElse {
                        return AppResult.Failure(
                            AppError.AttachmentTransfer(AttachmentTransferFailure.UploadFailed),
                        )
                    }
            return enqueueAttachment(contactId, createMessage(attachment, caption), attachment.localPath)
        }

        private fun createMessage(
            attachment: UploadedAttachment,
            caption: String?,
        ): Message {
            val nowMillis = clock.nowMillis()
            return Message(
                id = idGenerator.newMessageId(),
                conversationId = idGenerator.newConversationId(),
                direction = MessageDirection.Outbound,
                status = MessageStatus.Pending,
                kind = MessageKind.Attachment,
                body = caption?.trim()?.takeIf(String::isNotEmpty),
                replyToId = null,
                sentAtMillis = nowMillis,
                serverSeq = null,
                serverTsMillis = null,
                receivedAtMillis = null,
                createdAtMillis = nowMillis,
                attachments = listOf(attachment.reference),
                localAttachments =
                    listOf(
                        AttachmentLocalState(
                            blobId = attachment.reference.blobId,
                            state = AttachmentState.UPLOADED,
                            localPath = attachment.localPath,
                        ),
                    ),
            )
        }

        private suspend fun enqueueAttachment(
            contactId: ContactId,
            message: Message,
            localPath: String,
        ): AppResult<Message> =
            when (val result = messageRepository.enqueue(contactId, message)) {
                is MessageEnqueueResult.Enqueued -> {
                    AppResult.Success(result.message)
                }

                is MessageEnqueueResult.Failed -> {
                    attachmentTransferRepository.deleteCachedFile(localPath)
                    when (result.reason) {
                        MessageEnqueueFailure.UnknownContact -> {
                            AppResult.Failure(
                                AppError.Validation(ValidationFailure.UnknownContact),
                            )
                        }

                        MessageEnqueueFailure.BlockedContact -> {
                            AppResult.Failure(
                                AppError.Validation(ValidationFailure.BlockedContact),
                            )
                        }

                        MessageEnqueueFailure.Persistence -> {
                            AppResult.Failure(AppError.Persistence(PersistenceFailure.WriteFailed))
                        }
                    }
                }
            }
    }
