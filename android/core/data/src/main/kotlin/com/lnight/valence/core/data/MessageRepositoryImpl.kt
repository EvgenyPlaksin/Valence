package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.MessageDeletionResult
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRepository
import com.lnight.valence.core.model.repository.MessageRetryResult
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class MessageRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val scheduler: OutboundWorkScheduler,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : MessageRepository {
        override suspend fun enqueue(
            contactId: ContactId,
            message: Message,
        ): MessageEnqueueResult =
            withContext(dispatchers.io) {
                val database = openDatabase()
                database.messageStore.enqueue(contactId, message).also { result ->
                    if (result is MessageEnqueueResult.Enqueued) scheduler.scheduleNow()
                }
            }

        override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> =
            flow {
                val database = withContext(dispatchers.io) { openDatabase() }
                emitAll(database.messageStore.observeMessages(conversationId))
            }

        override suspend fun findMessage(messageId: MessageId): Message? =
            withContext(dispatchers.io) {
                openDatabase().messageStore.getMessage(messageId)
            }

        override suspend fun deleteMessageLocally(messageId: MessageId): MessageDeletionResult =
            withContext(dispatchers.io) {
                openDatabase().messageStore.deleteMessageLocally(messageId)
            }

        override suspend fun retryMessage(messageId: MessageId): MessageRetryResult =
            withContext(dispatchers.io) {
                openDatabase().messageStore.retryMessage(messageId, clock.nowMillis()).also { result ->
                    if (result is MessageRetryResult.Retried) scheduler.scheduleNow()
                }
            }

        private suspend fun openDatabase() =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database
                is DatabaseOpenResult.OpenFailed -> throw result.cause
                DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
            }
    }
