package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import kotlinx.coroutines.flow.Flow

interface LocalConversationStore {
    fun observeConversations(): Flow<List<Conversation>>

    fun observeConversation(conversationId: ConversationId): Flow<Conversation?>

    fun observeConversationByContactId(contactId: ContactId): Flow<Conversation?> = kotlinx.coroutines.flow.flowOf(null)

    fun observeHasStaleDeliveryKey(contactId: ContactId): Flow<Boolean> = kotlinx.coroutines.flow.flowOf(false)

    fun observeSummaries(): Flow<List<ConversationSummary>>

    suspend fun putConversation(conversation: Conversation)

    suspend fun setPinned(
        conversationId: ConversationId,
        pinned: Boolean,
    ): ConversationStoreMutationResult = ConversationStoreMutationResult.NotFound

    suspend fun setMutedUntil(
        conversationId: ConversationId,
        mutedUntilMillis: Long?,
    ): ConversationStoreMutationResult = ConversationStoreMutationResult.NotFound

    suspend fun deleteConversation(conversationId: ConversationId): ConversationStoreMutationResult =
        ConversationStoreMutationResult.NotFound
}

enum class ConversationStoreMutationResult {
    Updated,
    NotFound,
}
