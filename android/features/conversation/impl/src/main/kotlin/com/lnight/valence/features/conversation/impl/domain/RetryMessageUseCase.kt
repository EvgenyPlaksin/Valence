package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.MessageRepository
import com.lnight.valence.core.model.repository.MessageRetryResult
import javax.inject.Inject

class RetryMessageUseCase
    @Inject
    constructor(
        private val messageRepository: MessageRepository,
    ) {
        suspend operator fun invoke(messageId: MessageId): MessageRetryResult =
            messageRepository.retryMessage(messageId)
    }
