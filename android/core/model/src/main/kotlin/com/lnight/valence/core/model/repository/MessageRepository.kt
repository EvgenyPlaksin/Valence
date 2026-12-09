package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import kotlinx.coroutines.flow.Flow

interface MessageRepository {
    suspend fun enqueue(
        contactId: ContactId,
        message: Message,
    ): MessageEnqueueResult

    fun observeMessages(conversationId: ConversationId): Flow<List<Message>>

    suspend fun findMessage(messageId: MessageId): Message?

    suspend fun deleteMessageLocally(messageId: MessageId): MessageDeletionResult = MessageDeletionResult.NotFound

    suspend fun retryMessage(messageId: MessageId): MessageRetryResult = MessageRetryResult.NotFound
}

sealed interface MessageDeletionResult {
    data object Deleted : MessageDeletionResult

    data object NotFound : MessageDeletionResult
}

sealed interface MessageRetryResult {
    data class Retried(
        val message: Message,
    ) : MessageRetryResult

    data object NotFound : MessageRetryResult

    data object NotFailed : MessageRetryResult

    data object BlockedContact : MessageRetryResult

    data object PersistenceFailure : MessageRetryResult
}

sealed interface MessageEnqueueResult {
    data class Enqueued(
        val message: Message,
    ) : MessageEnqueueResult

    data class Failed(
        val reason: MessageEnqueueFailure,
    ) : MessageEnqueueResult
}

enum class MessageEnqueueFailure {
    Persistence,
    UnknownContact,
    BlockedContact,
}
