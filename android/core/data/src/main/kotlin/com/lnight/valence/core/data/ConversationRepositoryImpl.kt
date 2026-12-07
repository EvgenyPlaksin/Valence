package com.lnight.valence.core.data

import com.lnight.valence.core.database.ConversationStoreMutationResult
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationDetail
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.ConversationSummary
import com.lnight.valence.core.model.repository.ConversationMutationResult
import com.lnight.valence.core.model.repository.ConversationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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

        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeConversationDetail(contactId: ContactId): Flow<ConversationDetail?> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        val database = result.database
                        val detailSource =
                            combine(
                                database.contactStore.observeContact(contactId),
                                database.conversationStore.observeConversationByContactId(contactId),
                                database.conversationStore.observeHasStaleDeliveryKey(contactId),
                            ) { contact, conversation, hasStaleDeliveryKey ->
                                if (contact == null) null else Triple(contact, conversation, hasStaleDeliveryKey)
                            }
                        emitAll(
                            detailSource.flatMapLatest { detail ->
                                if (detail == null) {
                                    flowOf(null)
                                } else {
                                    val (contact, conversation, hasStaleDeliveryKey) = detail
                                    val messages =
                                        conversation?.let { database.messageStore.observeMessages(it.id) }
                                            ?: flowOf(emptyList())
                                    messages.map { rows ->
                                        ConversationDetail(
                                            contact = contact,
                                            conversation = conversation,
                                            messages = rows,
                                            hasStaleDeliveryKey = hasStaleDeliveryKey,
                                        )
                                    }
                                }
                            },
                        )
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

        override suspend fun setPinned(
            conversationId: ConversationId,
            pinned: Boolean,
        ): ConversationMutationResult =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> {
                    result.database.conversationStore
                        .setPinned(conversationId, pinned)
                        .toRepositoryResult()
                }

                is DatabaseOpenResult.OpenFailed -> {
                    throw result.cause
                }

                DatabaseOpenResult.PassphraseUnavailable -> {
                    error("Database passphrase unavailable")
                }
            }

        override suspend fun setMutedUntil(
            conversationId: ConversationId,
            mutedUntilMillis: Long?,
        ): ConversationMutationResult =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> {
                    result.database.conversationStore
                        .setMutedUntil(conversationId, mutedUntilMillis)
                        .toRepositoryResult()
                }

                is DatabaseOpenResult.OpenFailed -> {
                    throw result.cause
                }

                DatabaseOpenResult.PassphraseUnavailable -> {
                    error("Database passphrase unavailable")
                }
            }

        override suspend fun deleteConversation(conversationId: ConversationId): ConversationMutationResult =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> {
                    result.database.conversationStore
                        .deleteConversation(conversationId)
                        .toRepositoryResult()
                }

                is DatabaseOpenResult.OpenFailed -> {
                    throw result.cause
                }

                DatabaseOpenResult.PassphraseUnavailable -> {
                    error("Database passphrase unavailable")
                }
            }

        override suspend fun markConversationRead(conversationId: ConversationId): ConversationMutationResult =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> {
                    if (result.database.messageStore.markConversationRead(conversationId)) {
                        ConversationMutationResult.Updated
                    } else {
                        ConversationMutationResult.NotFound
                    }
                }

                is DatabaseOpenResult.OpenFailed -> {
                    throw result.cause
                }

                DatabaseOpenResult.PassphraseUnavailable -> {
                    error("Database passphrase unavailable")
                }
            }

        private fun ConversationStoreMutationResult.toRepositoryResult(): ConversationMutationResult =
            when (this) {
                ConversationStoreMutationResult.Updated -> ConversationMutationResult.Updated
                ConversationStoreMutationResult.NotFound -> ConversationMutationResult.NotFound
            }
    }
