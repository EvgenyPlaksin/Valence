package com.lnight.valence.core.database

import android.content.Context
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ValenceDatabaseProviderImpl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val passphraseProvider: DatabasePassphraseProvider,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : ValenceDatabaseProvider {
        private val mutex = Mutex()
        private var database: ValenceDatabase? = null

        override suspend fun open(): DatabaseOpenResult =
            mutex.withLock {
                database?.let { return@withLock DatabaseOpenResult.Opened(it) }
                when (
                    val result =
                        ValenceDatabaseFactory.openWithClock(
                            context,
                            passphraseProvider,
                            dispatchers,
                            clock,
                        )
                ) {
                    is DatabaseOpenResult.Opened -> {
                        database = result.database
                        result
                    }

                    is DatabaseOpenResult.OpenFailed,
                    DatabaseOpenResult.PassphraseUnavailable,
                    -> {
                        result
                    }
                }
            }

        override suspend fun close() {
            mutex.withLock {
                withContext(dispatchers.io) {
                    try {
                        database?.close()
                    } finally {
                        database = null
                    }
                }
            }
        }
    }
