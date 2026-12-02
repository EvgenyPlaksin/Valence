package com.lnight.valence.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS registration_id (
                    id INTEGER NOT NULL CHECK (id = 1),
                    registration_id INTEGER NOT NULL,
                    PRIMARY KEY(id)
                )
                """.trimIndent(),
            )
        }
    }

internal val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS account_state (
                    id INTEGER NOT NULL CHECK (id = 1),
                    mailbox_id TEXT,
                    registration_state TEXT NOT NULL,
                    next_signed_prekey_id INTEGER NOT NULL,
                    next_one_time_prekey_id INTEGER NOT NULL,
                    next_kyber_prekey_id INTEGER NOT NULL,
                    pending_delivery_key BLOB,
                    pending_delivery_key_hash BLOB,
                    pending_delivery_key_created_at INTEGER,
                    PRIMARY KEY(id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO account_state (
                    id, mailbox_id, registration_state,
                    next_signed_prekey_id, next_one_time_prekey_id, next_kyber_prekey_id,
                    pending_delivery_key, pending_delivery_key_hash, pending_delivery_key_created_at
                ) VALUES (
                    1, NULL, 'Unregistered',
                    MAX(1, COALESCE((SELECT MAX(prekey_id) + 1 FROM signed_prekey), 1)),
                    MAX(1, COALESCE((SELECT MAX(prekey_id) + 1 FROM one_time_prekey), 1)),
                    MAX(1, COALESCE((SELECT MAX(prekey_id) + 1 FROM kyber_prekey), 1)),
                    NULL, NULL, NULL
                )
                """.trimIndent(),
            )
        }
    }
