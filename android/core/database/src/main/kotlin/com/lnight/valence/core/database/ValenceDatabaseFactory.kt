package com.lnight.valence.core.database

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

sealed interface DatabaseOpenResult {
    data class Opened(
        val database: ValenceDatabase,
    ) : DatabaseOpenResult

    data object PassphraseUnavailable : DatabaseOpenResult

    data class OpenFailed(
        val cause: SQLiteException,
    ) : DatabaseOpenResult
}

interface ValenceDatabaseProvider {
    suspend fun open(): DatabaseOpenResult

    suspend fun close()
}

object ValenceDatabaseFactory {
    private const val DATABASE_NAME = "valence.db"
    private val systemClock =
        object : Clock {
            override fun nowMillis(): Long = System.currentTimeMillis()
        }

    suspend fun open(
        context: Context,
        passphraseProvider: DatabasePassphraseProvider,
        dispatchers: DispatcherProvider,
        databaseName: String = DATABASE_NAME,
    ): DatabaseOpenResult = openWithClock(context, passphraseProvider, dispatchers, systemClock, databaseName)

    internal suspend fun openWithClock(
        context: Context,
        passphraseProvider: DatabasePassphraseProvider,
        dispatchers: DispatcherProvider,
        clock: Clock,
        databaseName: String = DATABASE_NAME,
    ): DatabaseOpenResult =
        withContext(dispatchers.io) {
            System.loadLibrary("sqlcipher")
            when (val result = passphraseProvider.takePassphrase()) {
                DatabasePassphraseResult.Unavailable -> {
                    DatabaseOpenResult.PassphraseUnavailable
                }

                is DatabasePassphraseResult.Available -> {
                    openOwned(
                        context.applicationContext,
                        result.passphrase,
                        databaseName,
                        clock,
                    )
                }
            }
        }

    internal suspend fun openInMemory(
        context: Context,
        passphraseProvider: DatabasePassphraseProvider,
        dispatchers: DispatcherProvider,
        clock: Clock = systemClock,
    ): DatabaseOpenResult =
        withContext(dispatchers.io) {
            System.loadLibrary("sqlcipher")
            when (val result = passphraseProvider.takePassphrase()) {
                DatabasePassphraseResult.Unavailable -> {
                    DatabaseOpenResult.PassphraseUnavailable
                }

                is DatabasePassphraseResult.Available -> {
                    openOwned(context.applicationContext, result.passphrase, null, clock)
                }
            }
        }

    private fun openOwned(
        context: Context,
        passphrase: ByteArray,
        databaseName: String?,
        clock: Clock,
    ): DatabaseOpenResult {
        var roomDatabase: RoomValenceDatabase? = null
        var transferred = false
        val result =
            try {
                if (passphrase.isEmpty()) {
                    DatabaseOpenResult.PassphraseUnavailable
                } else {
                    val helperFactory = SupportOpenHelperFactory(passphrase)
                    val builder =
                        if (databaseName == null) {
                            Room.inMemoryDatabaseBuilder(context, RoomValenceDatabase::class.java)
                        } else {
                            Room.databaseBuilder(context, RoomValenceDatabase::class.java, databaseName)
                        }
                    roomDatabase =
                        builder
                            .openHelperFactory(helperFactory)
                            .addMigrations(
                                MIGRATION_1_2,
                                MIGRATION_2_3,
                                MIGRATION_3_4,
                                MIGRATION_4_5,
                                MIGRATION_5_6,
                                MIGRATION_6_7,
                                MIGRATION_7_8,
                                MIGRATION_8_9,
                                MIGRATION_9_10,
                                MIGRATION_10_11,
                                MIGRATION_11_12,
                                MIGRATION_12_13,
                                MIGRATION_13_14,
                            ).addCallback(singletonConstraintCallback())
                            .build()
                    roomDatabase.openHelper.writableDatabase
                    val database =
                        ValenceDatabaseImpl(
                            roomDatabase,
                            passphrase,
                            File(context.noBackupFilesDir, "attachments"),
                            clock,
                        )
                    transferred = true
                    DatabaseOpenResult.Opened(database)
                }
            } catch (failure: SQLiteException) {
                DatabaseOpenResult.OpenFailed(failure)
            } finally {
                if (!transferred) {
                    try {
                        roomDatabase?.close()
                    } finally {
                        passphrase.fill(0)
                    }
                }
            }
        return result
    }

    private fun singletonConstraintCallback(): RoomDatabase.Callback =
        object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                createRegistrationIdTable(db)
                createAccountStateTable(db)
                initializeAccountState(db)
                initializeUserPreferences(db)
                createOutboxStateTriggers(db)
            }
        }

    private fun createRegistrationIdTable(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE registration_id")
        db.execSQL(
            """
            CREATE TABLE registration_id (
                id INTEGER NOT NULL CHECK (id = 1),
                registration_id INTEGER NOT NULL,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
    }

    private fun createAccountStateTable(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE account_state")
        db.execSQL(
            """
            CREATE TABLE account_state (
                id INTEGER NOT NULL CHECK (id = 1),
                mailbox_id TEXT,
                registration_state TEXT NOT NULL,
                next_signed_prekey_id INTEGER NOT NULL,
                next_one_time_prekey_id INTEGER NOT NULL,
                next_kyber_prekey_id INTEGER NOT NULL,
                pending_delivery_key BLOB,
                pending_delivery_key_hash BLOB,
                pending_delivery_key_created_at INTEGER,
                next_delivery_key_generation INTEGER NOT NULL DEFAULT 1,
                pending_delivery_key_generation INTEGER,
                PRIMARY KEY(id)
            )
            """.trimIndent(),
        )
    }

    private fun initializeAccountState(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            INSERT INTO account_state (
                id, mailbox_id, registration_state,
                next_signed_prekey_id, next_one_time_prekey_id, next_kyber_prekey_id,
                pending_delivery_key, pending_delivery_key_hash, pending_delivery_key_created_at,
                next_delivery_key_generation, pending_delivery_key_generation
            ) VALUES (1, NULL, 'Unregistered', 1, 1, 1, NULL, NULL, NULL, 1, NULL)
            """.trimIndent(),
        )
    }

    private fun initializeUserPreferences(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            INSERT INTO user_preferences (
                id, nickname, dynamic_color, accent_key, theme_mode,
                app_lock_enabled, app_lock_timeout_minutes, notification_content_mode
            ) VALUES (1, NULL, 1, 'electric', 'system', 0, 0, 'hidden')
            """.trimIndent(),
        )
    }

    private fun createOutboxStateTriggers(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TRIGGER outbox_state_insert_guard
            BEFORE INSERT ON outbox
            WHEN NEW.state NOT IN (0, 1, 2)
            BEGIN
                SELECT RAISE(ABORT, 'invalid outbox state');
            END
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TRIGGER outbox_state_update_guard
            BEFORE UPDATE OF state ON outbox
            WHEN NEW.state NOT IN (0, 1, 2)
            BEGIN
                SELECT RAISE(ABORT, 'invalid outbox state');
            END
            """.trimIndent(),
        )
    }
}
