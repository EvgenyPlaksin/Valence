package com.lnight.valence.core.data

import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ConversationRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
    ) : ConversationRepository {
        override fun observeConversations(): Flow<List<Conversation>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.conversationStore.observeConversations())
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }

        override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        emitAll(result.database.conversationStore.observeConversation(conversationId))
                    }

                    is DatabaseOpenResult.OpenFailed -> {
                        throw result.cause
                    }

                    DatabaseOpenResult.PassphraseUnavailable -> {
                        error("Database passphrase unavailable")
                    }
                }
            }

        override fun observeSummaries(): Flow<List<ConversationSummary>> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> emitAll(result.database.conversationStore.observeSummaries())
                    is DatabaseOpenResult.OpenFailed -> throw result.cause
                    DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
                }
            }
    }
