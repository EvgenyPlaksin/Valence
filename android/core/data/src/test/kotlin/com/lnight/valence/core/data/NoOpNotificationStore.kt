package com.lnight.valence.core.data

import com.lnight.valence.core.database.LocalNotificationStore
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.NotificationCandidate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal object NoOpNotificationStore : LocalNotificationStore {
    override fun observePending(): Flow<List<NotificationCandidate>> = emptyFlow()

    override suspend fun acknowledge(messageIds: List<MessageId>) = Unit

    override suspend fun clearConversation(conversationId: ConversationId) = Unit

    override suspend fun clearContact(contactId: ContactId) = Unit
}
