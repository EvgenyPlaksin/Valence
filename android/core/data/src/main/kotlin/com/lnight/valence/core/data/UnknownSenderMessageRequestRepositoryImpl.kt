package com.lnight.valence.core.data

import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.repository.UnknownSenderMessageRequestRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class UnknownSenderMessageRequestRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
    ) : UnknownSenderMessageRequestRepository {
        override fun observeCount(): Flow<Int> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        emitAll(
                            result.database.messageRequestStore
                                .observeRequests()
                                .map { it.size },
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
    }
