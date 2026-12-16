package com.lnight.valence.core.data

import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class NotificationRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
    ) : NotificationRepository {
        override fun observePending(): Flow<List<NotificationCandidate>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.notificationStore.observePending())
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }

        override suspend fun acknowledge(messageIds: List<MessageId>) {
            if (messageIds.isEmpty()) return
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database.notificationStore.acknowledge(messageIds)
                is DatabaseOpenResult.OpenFailed -> throw result.cause
                DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
            }
        }

        override suspend fun clearConversation(conversationId: ConversationId) {
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database.notificationStore.clearConversation(conversationId)
                is DatabaseOpenResult.OpenFailed -> throw result.cause
                DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
            }
        }

        override suspend fun clearContact(contactId: ContactId) {
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database.notificationStore.clearContact(contactId)
                is DatabaseOpenResult.OpenFailed -> throw result.cause
                DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
            }
        }
    }
