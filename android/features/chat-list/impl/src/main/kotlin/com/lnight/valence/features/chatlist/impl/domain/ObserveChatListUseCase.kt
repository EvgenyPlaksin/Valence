package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveChatListUseCase
    @Inject
    constructor(
        private val conversationRepository: ConversationRepository,
    ) {
        operator fun invoke(): Flow<List<ConversationSummary>> = conversationRepository.observeSummaries()
    }
