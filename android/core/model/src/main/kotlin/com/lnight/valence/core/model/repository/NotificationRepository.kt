package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.NotificationCandidate
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun observePending(): Flow<List<NotificationCandidate>>

    suspend fun acknowledge(messageIds: List<MessageId>)

    suspend fun clearConversation(conversationId: ConversationId)

    suspend fun clearContact(contactId: ContactId)
}
