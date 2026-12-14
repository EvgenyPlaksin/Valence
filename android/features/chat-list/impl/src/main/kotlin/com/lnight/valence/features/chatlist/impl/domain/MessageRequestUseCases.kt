package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.model.repository.MessageRequestRepository
import com.lnight.valence.core.model.repository.MessageRequestResult
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveMessageRequestsUseCase
    @Inject
    constructor(
        private val repository: MessageRequestRepository,
    ) {
        operator fun invoke(): Flow<List<MessageRequestSummary>> = repository.observeRequests()
    }

class AcceptMessageRequestUseCase
    @Inject
    constructor(
        private val repository: MessageRequestRepository,
    ) {
        suspend operator fun invoke(
            senderMailboxId: MailboxId,
            displayName: String? = null,
        ): MessageRequestResult = repository.accept(senderMailboxId, displayName)
    }

class DeclineMessageRequestUseCase
    @Inject
    constructor(
        private val repository: MessageRequestRepository,
    ) {
        suspend operator fun invoke(senderMailboxId: MailboxId): MessageRequestResult =
            repository.decline(senderMailboxId)
    }

class DeclineAllMessageRequestsUseCase
    @Inject
    constructor(
        private val repository: MessageRequestRepository,
    ) {
        suspend operator fun invoke(): MessageRequestResult = repository.declineAll()
    }

class BlockMessageRequestUseCase
    @Inject
    constructor(
        private val repository: MessageRequestRepository,
    ) {
        suspend operator fun invoke(senderMailboxId: MailboxId): MessageRequestResult =
            repository.block(senderMailboxId)
    }
