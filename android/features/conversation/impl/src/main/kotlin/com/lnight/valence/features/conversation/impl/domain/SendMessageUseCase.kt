package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.common.AppError
import com.lnight.valence.core.common.AppResult
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.common.PersistenceFailure
import com.lnight.valence.core.common.ValidationFailure
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.repository.MessageEnqueueFailure
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import javax.inject.Inject

class SendMessageUseCase
    @Inject
    constructor(
        private val messageRepository: MessageRepository,
        private val idGenerator: IdGenerator,
        private val clock: Clock,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            text: String,
            replyToId: MessageId? = null,
        ): AppResult<Message> {
            if (text.isBlank()) {
                return AppResult.Failure(AppError.Validation(ValidationFailure.BlankMessageText))
            }

            val normalizedText = text.trim()
            val nowMillis = clock.nowMillis()
            val message =
                Message(
                    id = idGenerator.newMessageId(),
                    conversationId = idGenerator.newConversationId(),
                    direction = MessageDirection.Outbound,
                    status = MessageStatus.Pending,
                    kind = MessageKind.Text,
                    body = normalizedText,
                    replyToId = replyToId,
                    sentAtMillis = nowMillis,
                    serverSeq = null,
                    serverTsMillis = null,
                    receivedAtMillis = null,
                    createdAtMillis = nowMillis,
                )

            return when (val result = messageRepository.enqueue(contactId, message)) {
                is MessageEnqueueResult.Enqueued -> {
                    AppResult.Success(result.message)
                }

                is MessageEnqueueResult.Failed -> {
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
    }
