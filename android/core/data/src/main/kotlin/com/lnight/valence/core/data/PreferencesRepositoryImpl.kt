package com.lnight.valence.core.data

import android.database.sqlite.SQLiteException
import android.util.Log
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class PreferencesRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val dispatchers: DispatcherProvider,
    ) : PreferencesRepository {
        private val mutex = Mutex()

        private companion object {
            const val TAG = "PreferencesRepository"
        }

        override fun observe(): Flow<AppPreferences> =
            flow {
                when (val result = databaseProvider.open()) {
                    is DatabaseOpenResult.Opened -> {
                        emitAll(
                            result.database.preferencesStore
                                .observe()
                                .map { it ?: AppPreferences() },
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

        override suspend fun update(transform: (AppPreferences) -> AppPreferences): PreferencesUpdateResult =
            mutex.withLock {
                withContext(dispatchers.io) {
                    when (val result = databaseProvider.open()) {
                        is DatabaseOpenResult.Opened -> {
                            val store = result.database.preferencesStore
                            try {
                                val updated = transform(store.get() ?: AppPreferences())
                                store.put(updated)
                                PreferencesUpdateResult.Saved
                            } catch (failure: SQLiteException) {
                                Log.e(TAG, "Unable to persist user preferences (${failure.javaClass.simpleName})")
                                PreferencesUpdateResult.PersistenceFailure
                            }
                        }

                        is DatabaseOpenResult.OpenFailed -> {
                            PreferencesUpdateResult.PersistenceFailure
                        }

                        DatabaseOpenResult.PassphraseUnavailable -> {
                            PreferencesUpdateResult.PersistenceFailure
                        }
                    }
                }
            }
    }
