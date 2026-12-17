package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.AppError
import com.lnight.valence.core.common.AppResult
import com.lnight.valence.core.common.AttachmentTransferFailure
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.common.PersistenceFailure
import com.lnight.valence.core.model.AttachmentTransferRepository
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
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
        ): AppResult<Message> {
            val attachment =
                attachmentTransferRepository
                    .upload(
                        sourcePath = sourcePath,
                        fileName = fileName,
                        contentType = contentType,
                        durationMs = durationMs,
                        waveform = waveform,
                    ).getOrElse {
                        return AppResult.Failure(
                            AppError.AttachmentTransfer(AttachmentTransferFailure.UploadFailed),
                        )
                    }
            val nowMillis = clock.nowMillis()
            val message =
                Message(
                    id = idGenerator.newMessageId(),
                    conversationId = idGenerator.newConversationId(),
                    direction = MessageDirection.Outbound,
                    status = MessageStatus.Pending,
                    kind = MessageKind.Attachment,
                    body = null,
                    replyToId = null,
                    sentAtMillis = nowMillis,
                    serverSeq = null,
                    serverTsMillis = null,
                    receivedAtMillis = null,
                    createdAtMillis = nowMillis,
                    attachments = listOf(attachment),
                )
            return when (val result = messageRepository.enqueue(contactId, message)) {
                is MessageEnqueueResult.Enqueued -> {
                    AppResult.Success(result.message)
                }

                is MessageEnqueueResult.Failed -> {
                    when (result.reason) {
                        MessageEnqueueFailure.UnknownContact -> {
                            AppResult.Failure(
                                AppError.Validation(com.lnight.valence.core.common.ValidationFailure.UnknownContact),
                            )
                        }

                        MessageEnqueueFailure.BlockedContact -> {
                            AppResult.Failure(
                                AppError.Validation(com.lnight.valence.core.common.ValidationFailure.BlockedContact),
                            )
                        }

                        MessageEnqueueFailure.Persistence -> {
                            AppResult.Failure(AppError.Persistence(PersistenceFailure.WriteFailed))
                        }
                    }
                }
            }
        }
    }
