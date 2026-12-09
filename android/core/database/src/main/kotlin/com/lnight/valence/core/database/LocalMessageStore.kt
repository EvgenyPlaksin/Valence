package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.MessageDeletionResult
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRetryResult
import kotlinx.coroutines.flow.Flow

interface LocalMessageStore {
    suspend fun enqueue(
        contactId: ContactId,
        message: Message,
    ): MessageEnqueueResult

    fun observeMessages(conversationId: ConversationId): Flow<List<Message>>

    suspend fun getMessage(messageId: MessageId): Message?

    suspend fun deleteMessageLocally(messageId: MessageId): MessageDeletionResult = MessageDeletionResult.NotFound

    suspend fun markConversationRead(conversationId: ConversationId): Boolean = false

    suspend fun retryMessage(
        messageId: MessageId,
        nowMillis: Long,
    ): MessageRetryResult = MessageRetryResult.NotFound

    suspend fun commitInbound(commit: InboundMessageCommit): InboundCommitResult

    suspend fun sealOutbound(
        messageId: MessageId,
        session: SignalSessionStorage,
        envelope: ImmutableBytes,
    ): MessageMutationResult

    suspend fun markSent(
        messageId: MessageId,
        serverTsMillis: Long,
    ): MessageMutationResult
}

sealed interface MessageMutationResult {
    data object Updated : MessageMutationResult

    data object MissingMessage : MessageMutationResult

    data object MissingOutbox : MessageMutationResult

    data object SessionConflict : MessageMutationResult
}
