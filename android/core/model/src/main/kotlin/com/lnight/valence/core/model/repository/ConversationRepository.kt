package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationDetail
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface ConversationRepository {
    fun observeConversations(): Flow<List<Conversation>>

    fun observeConversation(conversationId: ConversationId): Flow<Conversation?>

    fun observeConversationDetail(contactId: ContactId): Flow<ConversationDetail?> = flowOf(null)

    fun observeSummaries(): Flow<List<ConversationSummary>>

    suspend fun setPinned(
        conversationId: ConversationId,
        pinned: Boolean,
    ): ConversationMutationResult = ConversationMutationResult.NotFound

    suspend fun setMutedUntil(
        conversationId: ConversationId,
        mutedUntilMillis: Long?,
    ): ConversationMutationResult = ConversationMutationResult.NotFound

    suspend fun deleteConversation(conversationId: ConversationId): ConversationMutationResult =
        ConversationMutationResult.NotFound

    suspend fun markConversationRead(conversationId: ConversationId): ConversationMutationResult =
        ConversationMutationResult.NotFound
}

sealed interface ConversationMutationResult {
    data object Updated : ConversationMutationResult

    data object NotFound : ConversationMutationResult
}
