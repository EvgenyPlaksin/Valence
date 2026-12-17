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

internal val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            listOf("signal_session", "conversation", "message", "outbox").forEach { table ->
                db.execSQL("CREATE TEMP TABLE ${table}_migration_backup AS SELECT * FROM $table")
            }
            db.execSQL(
                """
                CREATE TABLE contact_new (
                    contact_id TEXT NOT NULL,
                    mailbox_id TEXT NOT NULL,
                    display_name TEXT NOT NULL,
                    identity_key BLOB,
                    pending_identity_key BLOB,
                    delivery_key BLOB NOT NULL,
                    trust_state INTEGER NOT NULL,
                    safety_number_hash BLOB,
                    created_at INTEGER NOT NULL,
                    PRIMARY KEY(contact_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO contact_new (
                    contact_id, mailbox_id, display_name, identity_key, pending_identity_key,
                    delivery_key, trust_state, safety_number_hash, created_at
                )
                SELECT contact_id, mailbox_id, display_name, identity_key, NULL,
                    delivery_key,
                    CASE WHEN trust_state = 0 AND length(identity_key) > 0 THEN 1 ELSE trust_state END,
                    safety_number_hash, created_at
                FROM contact
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE contact")
            db.execSQL("ALTER TABLE contact_new RENAME TO contact")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_contact_mailbox_id ON contact (mailbox_id)",
            )
            listOf("outbox", "message", "conversation", "signal_session").forEach { table ->
                db.execSQL("DELETE FROM $table")
            }
            listOf("signal_session", "conversation", "message", "outbox").forEach { table ->
                db.execSQL("INSERT INTO $table SELECT * FROM ${table}_migration_backup")
                db.execSQL("DROP TABLE ${table}_migration_backup")
            }
        }
    }

internal val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE contact ADD COLUMN delivery_key_revision INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_conversation_contact_id ON conversation (contact_id)",
            )
            db.execSQL(
                """
                CREATE TABLE outbox_new (
                    message_id TEXT NOT NULL,
                    envelope_blob BLOB,
                    attempt_count INTEGER NOT NULL,
                    next_attempt_at INTEGER NOT NULL,
                    state INTEGER NOT NULL CHECK (state IN (0, 1, 2)),
                    expires_at INTEGER NOT NULL,
                    last_error INTEGER,
                    PRIMARY KEY(message_id),
                    FOREIGN KEY(message_id) REFERENCES message(message_id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO outbox_new (
                    message_id, envelope_blob, attempt_count, next_attempt_at, state, expires_at, last_error
                )
                SELECT message_id, envelope_blob, attempt_count, next_attempt_at, state, expires_at, last_error
                FROM outbox
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE outbox")
            db.execSQL("ALTER TABLE outbox_new RENAME TO outbox")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_outbox_due ON outbox (state, next_attempt_at)",
            )
        }
    }

internal val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE signal_session ADD COLUMN session_revision INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS inbound_disposition (
                    server_seq INTEGER NOT NULL,
                    disposition INTEGER NOT NULL,
                    created_at INTEGER NOT NULL,
                    PRIMARY KEY(server_seq)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO inbound_disposition (server_seq, disposition, created_at)
                SELECT server_seq, 0, COALESCE(received_at, created_at)
                FROM message
                WHERE direction = 0 AND server_seq IS NOT NULL
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS quarantined_inbound (
                    server_seq INTEGER NOT NULL,
                    sender_mailbox_id TEXT NOT NULL,
                    server_ts INTEGER NOT NULL,
                    envelope BLOB NOT NULL,
                    reason INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    PRIMARY KEY(server_seq)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS index_quarantined_inbound_sender_mailbox_id_server_seq
                ON quarantined_inbound (sender_mailbox_id, server_seq)
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_quarantined_inbound_expires_at ON quarantined_inbound (expires_at)",
            )
        }
    }

internal val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS user_preferences (
                    id INTEGER NOT NULL CHECK (id = 1),
                    nickname TEXT DEFAULT NULL,
                    dynamic_color INTEGER NOT NULL DEFAULT 1,
                    accent_key TEXT NOT NULL DEFAULT 'electric',
                    theme_mode TEXT NOT NULL DEFAULT 'system',
                    app_lock_enabled INTEGER NOT NULL DEFAULT 0,
                    app_lock_timeout_minutes INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT OR IGNORE INTO user_preferences (
                    id, nickname, dynamic_color, accent_key, theme_mode,
                    app_lock_enabled, app_lock_timeout_minutes
                ) VALUES (1, NULL, 1, 'electric', 'system', 0, 0)
                """.trimIndent(),
            )
        }
    }

internal val MIGRATION_7_8 =
    object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contact ADD COLUMN blocked INTEGER NOT NULL DEFAULT 0")
        }
    }

internal val MIGRATION_8_9 =
    object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contact ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        }
    }

internal val MIGRATION_9_10 =
    object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE account_state ADD COLUMN next_delivery_key_generation INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE account_state ADD COLUMN pending_delivery_key_generation INTEGER")
            db.execSQL(
                """
                UPDATE account_state
                SET next_delivery_key_generation = 2
                WHERE registration_state = 'Registered'
                    AND EXISTS (SELECT 1 FROM delivery_key WHERE delivery_key.id = 1)
                """.trimIndent(),
            )
            db.execSQL(
                "ALTER TABLE contact ADD COLUMN accepted_delivery_key_generation INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS control_outbox (
                    control_id TEXT NOT NULL,
                    contact_id TEXT NOT NULL,
                    control_kind TEXT NOT NULL,
                    generation INTEGER NOT NULL,
                    payload_blob BLOB,
                    envelope_blob BLOB,
                    state INTEGER NOT NULL DEFAULT 0,
                    attempt_count INTEGER NOT NULL DEFAULT 0,
                    next_attempt_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    last_error INTEGER,
                    PRIMARY KEY(control_id),
                    FOREIGN KEY(contact_id) REFERENCES contact(contact_id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_control_outbox_due ON control_outbox (state, next_attempt_at)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_control_outbox_contact_id ON control_outbox (contact_id)",
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS index_control_outbox_contact_id_control_kind_generation
                ON control_outbox (contact_id, control_kind, generation)
                """.trimIndent(),
            )
        }
    }

private val MIGRATION_10_11_TABLES = listOf("signal_session", "conversation", "message", "outbox", "control_outbox")

internal val MIGRATION_10_11 =
    object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            backupMigrationTables(db)
            rebuildContactWithNullableDeliveryKey(db)
            restoreMigrationTables(db)
            createMessageRequestTables(db)
            createPendingSenderSessionTable(db)
        }

        private fun backupMigrationTables(db: SupportSQLiteDatabase) {
            MIGRATION_10_11_TABLES.forEach { table ->
                db.execSQL("CREATE TEMP TABLE ${table}_migration_backup AS SELECT * FROM $table")
            }
        }

        private fun rebuildContactWithNullableDeliveryKey(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE contact_new (
                    contact_id TEXT NOT NULL,
                    mailbox_id TEXT NOT NULL,
                    display_name TEXT NOT NULL,
                    identity_key BLOB,
                    pending_identity_key BLOB,
                    delivery_key BLOB,
                    trust_state INTEGER NOT NULL,
                    safety_number_hash BLOB,
                    created_at INTEGER NOT NULL,
                    delivery_key_revision INTEGER NOT NULL DEFAULT 0,
                    accepted_delivery_key_generation INTEGER NOT NULL DEFAULT 0,
                    blocked INTEGER NOT NULL DEFAULT 0,
                    favorite INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(contact_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                INSERT INTO contact_new (
                    contact_id, mailbox_id, display_name, identity_key, pending_identity_key,
                    delivery_key, trust_state, safety_number_hash, created_at,
                    delivery_key_revision, accepted_delivery_key_generation, blocked, favorite
                )
                SELECT contact_id, mailbox_id, display_name, identity_key, pending_identity_key,
                    delivery_key, trust_state, safety_number_hash, created_at,
                    delivery_key_revision, accepted_delivery_key_generation, blocked, favorite
                FROM contact
                """.trimIndent(),
            )
            db.execSQL("DROP TABLE contact")
            db.execSQL("ALTER TABLE contact_new RENAME TO contact")
            db.execSQL("CREATE UNIQUE INDEX index_contact_mailbox_id ON contact (mailbox_id)")
        }

        private fun restoreMigrationTables(db: SupportSQLiteDatabase) {
            listOf("outbox", "message", "conversation", "signal_session", "control_outbox").forEach { table ->
                db.execSQL("DELETE FROM $table")
            }
            MIGRATION_10_11_TABLES.forEach { table ->
                db.execSQL("INSERT INTO $table SELECT * FROM ${table}_migration_backup")
                db.execSQL("DROP TABLE ${table}_migration_backup")
            }
        }

        private fun createMessageRequestTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE message_request (
                    request_id TEXT NOT NULL,
                    sender_mailbox_id TEXT NOT NULL,
                    server_seq INTEGER,
                    server_ts INTEGER,
                    envelope BLOB NOT NULL,
                    plaintext_payload BLOB NOT NULL,
                    message_id TEXT NOT NULL,
                    kind INTEGER NOT NULL,
                    sent_at INTEGER NOT NULL,
                    reply_to_id TEXT,
                    body TEXT,
                    display_name TEXT,
                    delivery_key BLOB,
                    delivery_key_generation INTEGER,
                    received_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    PRIMARY KEY(request_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX index_message_request_sender_mailbox_id_received_at
                ON message_request (sender_mailbox_id, received_at)
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX index_message_request_expires_at ON message_request (expires_at)",
            )
        }

        private fun createPendingSenderSessionTable(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE pending_sender_session (
                    sender_mailbox_id TEXT NOT NULL,
                    verified_identity_key BLOB NOT NULL,
                    record_blob BLOB NOT NULL,
                    record_iv BLOB NOT NULL,
                    record_version INTEGER NOT NULL,
                    session_revision INTEGER NOT NULL DEFAULT 0,
                    updated_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    PRIMARY KEY(sender_mailbox_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX index_pending_sender_session_expires_at ON pending_sender_session (expires_at)",
            )
        }
    }

internal val MIGRATION_11_12 =
    object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE user_preferences
                ADD COLUMN notification_content_mode TEXT NOT NULL DEFAULT 'hidden'
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE notification_outbox (
                    message_id TEXT NOT NULL,
                    queued_at INTEGER NOT NULL,
                    PRIMARY KEY(message_id),
                    FOREIGN KEY(message_id) REFERENCES message(message_id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX idx_notification_outbox_queued_at ON notification_outbox (queued_at)",
            )
        }
    }

internal val MIGRATION_12_13 =
    object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                ALTER TABLE user_preferences
                ADD COLUMN instant_background_delivery INTEGER NOT NULL DEFAULT 0
                """.trimIndent(),
            )
        }
    }

internal val MIGRATION_13_14 =
    object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE message_attachment (
                    id TEXT NOT NULL,
                    message_id TEXT NOT NULL,
                    blob_id TEXT NOT NULL,
                    encryption_key BLOB NOT NULL,
                    digest TEXT NOT NULL,
                    content_type TEXT NOT NULL,
                    size_bytes INTEGER NOT NULL,
                    file_name TEXT,
                    duration_ms INTEGER,
                    waveform BLOB,
                    local_path TEXT,
                    transfer_state INTEGER NOT NULL,
                    PRIMARY KEY(id),
                    FOREIGN KEY(message_id) REFERENCES message(message_id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX index_message_attachment_message_id ON message_attachment (message_id)")
            db.execSQL("CREATE INDEX index_message_attachment_blob_id ON message_attachment (blob_id)")
        }
    }
