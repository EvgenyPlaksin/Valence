package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ConversationSummary
import javax.inject.Inject

class FilterChatListUseCase
    @Inject
    constructor() {
        operator fun invoke(
            conversations: List<ConversationSummary>,
            query: String,
        ): List<ConversationSummary> {
            val normalizedQuery = query.trim()
            return if (normalizedQuery.isEmpty()) {
                conversations
            } else {
                conversations.filter { it.contactDisplayName.contains(normalizedQuery, ignoreCase = true) }
            }
        }
    }
