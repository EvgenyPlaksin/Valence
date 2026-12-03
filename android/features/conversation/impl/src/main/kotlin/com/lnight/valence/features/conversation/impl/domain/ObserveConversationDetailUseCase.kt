package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationDetail
import com.lnight.valence.core.model.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveConversationDetailUseCase
    @Inject
    constructor(
        private val conversationRepository: ConversationRepository,
    ) {
        operator fun invoke(contactId: ContactId): Flow<ConversationDetail?> =
            conversationRepository.observeConversationDetail(contactId)
    }
