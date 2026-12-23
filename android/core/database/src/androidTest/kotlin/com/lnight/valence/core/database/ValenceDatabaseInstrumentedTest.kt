package com.lnight.valence.core.database

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.model.AttachmentLocalState
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.AttachmentState
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.Outbox
import com.lnight.valence.core.model.OutboxState
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Base64

@RunWith(AndroidJUnit4::class)
@Suppress("LargeClass")
class ValenceDatabaseInstrumentedTest {
    @get:Rule
    val helper: MigrationTestHelper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            RoomValenceDatabase::class.java,
            listOf(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dispatchers =
        object : DispatcherProvider {
            override val main = Dispatchers.Main
            override val io = Dispatchers.IO
            override val default = Dispatchers.Default
        }

    private class ConstantPassphrase(
        private val key: ByteArray,
    ) : DatabasePassphraseProvider {
        override suspend fun takePassphrase(): DatabasePassphraseResult =
            DatabasePassphraseResult.Available(key.copyOf())
    }

    private class MutableClock(
        var currentMillis: Long,
    ) : Clock {
        override fun nowMillis(): Long = currentMillis
    }

    @Test
    fun schemaV1CanBeCreatedAndValidated() {
        val db: SupportSQLiteDatabase = helper.createDatabase("migration-test.db", 1)
        db.close()
    }

    @Test
    @Suppress("LongMethod")
    fun retiredSignedAndLastResortKyberPreKeysArePurgedOnlyBeforeRetentionCutoff() =
        runBlocking {
            val database = openInMemory(ConstantPassphrase(ByteArray(32) { 1 }))
            try {
                database.keyStore.putSignedPreKey(
                    SignedPreKeyStorage(
                        preKeyId = 1,
                        publicKey = ImmutableBytes(byteArrayOf(1)),
                        wrappedPrivateKey = ImmutableBytes(byteArrayOf(2)),
                        wrapIv = ImmutableBytes(byteArrayOf(3)),
                        signature = ImmutableBytes(byteArrayOf(4)),
                        createdAtMillis = 1L,
                        retiredAtMillis = 100L,
                    ),
                )
                database.keyStore.putSignedPreKey(
                    SignedPreKeyStorage(
                        preKeyId = 2,
                        publicKey = ImmutableBytes(byteArrayOf(5)),
                        wrappedPrivateKey = ImmutableBytes(byteArrayOf(6)),
                        wrapIv = ImmutableBytes(byteArrayOf(7)),
                        signature = ImmutableBytes(byteArrayOf(8)),
                        createdAtMillis = 1L,
                        retiredAtMillis = 101L,
                    ),
                )
                database.keyStore.replaceLastResortKyberPreKey(
                    KyberPreKeyStorage(
                        preKeyId = 3,
                        publicKey = ImmutableBytes(byteArrayOf(9)),
                        wrappedPrivateKey = ImmutableBytes(byteArrayOf(10)),
                        wrapIv = ImmutableBytes(byteArrayOf(11)),
                        signature = ImmutableBytes(byteArrayOf(12)),
                        role = KyberPreKeyRole.LastResort,
                        uploaded = true,
                        createdAtMillis = 1L,
                        retiredAtMillis = 100L,
                    ),
                    retiredAtMillis = 100L,
                )
                database.keyStore.replaceLastResortKyberPreKey(
                    KyberPreKeyStorage(
                        preKeyId = 4,
                        publicKey = ImmutableBytes(byteArrayOf(13)),
                        wrappedPrivateKey = ImmutableBytes(byteArrayOf(14)),
                        wrapIv = ImmutableBytes(byteArrayOf(15)),
                        signature = ImmutableBytes(byteArrayOf(16)),
                        role = KyberPreKeyRole.LastResort,
                        uploaded = true,
                        createdAtMillis = 1L,
                        retiredAtMillis = null,
                    ),
                    retiredAtMillis = 100L,
                )
                database.keyStore.putPendingSignedKeyPair(
                    SignedPreKeyStorage(
                        preKeyId = 5,
                        publicKey = ImmutableBytes(byteArrayOf(17)),
                        wrappedPrivateKey = ImmutableBytes(byteArrayOf(18)),
                        wrapIv = ImmutableBytes(byteArrayOf(19)),
                        signature = ImmutableBytes(byteArrayOf(20)),
                        createdAtMillis = 101L,
                        retiredAtMillis = Long.MIN_VALUE,
                    ),
                    KyberPreKeyStorage(
                        preKeyId = 6,
                        publicKey = ImmutableBytes(byteArrayOf(21)),
                        wrappedPrivateKey = ImmutableBytes(byteArrayOf(22)),
                        wrapIv = ImmutableBytes(byteArrayOf(23)),
                        signature = ImmutableBytes(byteArrayOf(24)),
                        role = KyberPreKeyRole.LastResort,
                        uploaded = false,
                        createdAtMillis = 101L,
                        retiredAtMillis = Long.MIN_VALUE,
                    ),
                )

                assertEquals(1, database.keyStore.purgeRetiredSignedPreKeys(101L))
                assertEquals(1, database.keyStore.purgeRetiredKyberPreKeys(101L))
                assertEquals(listOf(2, 5), database.keyStore.getSignedPreKeys().map { it.preKeyId })
                assertEquals(listOf(4, 6), database.keyStore.getKyberPreKeys().map { it.preKeyId })
            } finally {
                database.close()
            }
        }

    @Test
    fun encryptedDatabaseRejectsWrongKeyAndWipesOwnedPassphrase() =
        runBlocking {
            val dbFile = File(context.applicationInfo.dataDir, "databases/sqlcipher-test.db")
            if (dbFile.exists()) dbFile.delete()

            val validKey = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
            val wrongKey = byteArrayOf(9, 9, 9, 9, 9, 9, 9, 9)

            val factoryValid = open(ConstantPassphrase(validKey), "sqlcipher-test.db")
            factoryValid.keyStore.putDeliveryKey(
                DeliveryKeyStorage(ImmutableBytes(byteArrayOf(42)), 100L),
            )
            factoryValid.close()

            val wrongPassphrase = wrongKey.copyOf()
            val result =
                ValenceDatabaseFactory.open(
                    context,
                    object : DatabasePassphraseProvider {
                        override suspend fun takePassphrase(): DatabasePassphraseResult =
                            DatabasePassphraseResult.Available(wrongPassphrase)
                    },
                    dispatchers,
                    "sqlcipher-test.db",
                )
            assertTrue(result is DatabaseOpenResult.OpenFailed)
            assertTrue(wrongPassphrase.all { it == 0.toByte() })

            if (dbFile.exists()) dbFile.delete()
        }

    @Test
    fun closeWipesOwnedPassphraseAndAReopenedInstanceGetsFreshOwnership() =
        runBlocking {
            val databaseName = "passphrase-lifecycle.db"
            val original = ByteArray(32) { (it + 1).toByte() }
            val firstPassphrase = original.copyOf()
            val first =
                open(
                    object : DatabasePassphraseProvider {
                        override suspend fun takePassphrase(): DatabasePassphraseResult =
                            DatabasePassphraseResult.Available(firstPassphrase)
                    },
                    databaseName,
                )
            first.keyStore.putDeliveryKey(DeliveryKeyStorage(ImmutableBytes(byteArrayOf(31)), 1L))
            first.close()
            assertTrue(firstPassphrase.all { it == 0.toByte() })

            val reopenedPassphrase = original.copyOf()
            val reopened =
                open(
                    object : DatabasePassphraseProvider {
                        override suspend fun takePassphrase(): DatabasePassphraseResult =
                            DatabasePassphraseResult.Available(reopenedPassphrase)
                    },
                    databaseName,
                )
            assertArrayEquals(
                byteArrayOf(31),
                reopened.keyStore
                    .getDeliveryKey()
                    ?.keyBytes
                    ?.copyBytes(),
            )
            reopened.close()
            assertTrue(reopenedPassphrase.all { it == 0.toByte() })
            context.deleteDatabase(databaseName)
            Unit
        }

    @Test
    fun registrationIdMigrationEnforcesSingletonConstraint() =
        runBlocking {
            helper.createDatabase("registration-v1.db", 1).close()
            val migrated =
                helper.runMigrationsAndValidate(
                    "registration-v1.db",
                    2,
                    true,
                    MIGRATION_1_2,
                )
            migrated.execSQL("INSERT INTO registration_id (id, registration_id) VALUES (1, 123)")
            assertThrows(android.database.sqlite.SQLiteConstraintException::class.java) {
                migrated.execSQL("INSERT INTO registration_id (id, registration_id) VALUES (2, 123)")
            }
            migrated.close()
        }

    @Test
    fun accountStateMigrationSeedsMonotonicCountersAndEnforcesSingleton(): Unit =
        runBlocking {
            helper.createDatabase("account-v3-migration.db", 1).close()
            val versionTwo =
                helper.runMigrationsAndValidate(
                    "account-v3-migration.db",
                    2,
                    true,
                    MIGRATION_1_2,
                )
            versionTwo.execSQL(
                "INSERT INTO signed_prekey VALUES (12, X'01', X'02', X'03', X'04', 1, NULL)",
            )
            versionTwo.execSQL("INSERT INTO one_time_prekey VALUES (32, X'01', X'02', X'03', 0)")
            versionTwo.execSQL(
                "INSERT INTO kyber_prekey VALUES (42, X'01', X'02', X'03', X'04', 1, 0, 1, NULL)",
            )
            versionTwo.close()

            val versionThree =
                helper.runMigrationsAndValidate(
                    "account-v3-migration.db",
                    3,
                    true,
                    MIGRATION_2_3,
                )
            versionThree
                .query(
                    """
                    SELECT registration_state, next_signed_prekey_id, next_one_time_prekey_id, next_kyber_prekey_id
                    FROM account_state
                    WHERE id = 1
                    """.trimIndent(),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Unregistered", cursor.getString(0))
                    assertEquals(13L, cursor.getLong(1))
                    assertEquals(33L, cursor.getLong(2))
                    assertEquals(43L, cursor.getLong(3))
                }
            assertThrows(android.database.sqlite.SQLiteConstraintException::class.java) {
                versionThree.execSQL(
                    """
                    INSERT INTO account_state (
                        id, mailbox_id, registration_state,
                        next_signed_prekey_id, next_one_time_prekey_id, next_kyber_prekey_id
                    ) VALUES (2, NULL, 'Unregistered', 1, 1, 1)
                    """.trimIndent(),
                )
            }
            versionThree.close()
            context.deleteDatabase("account-v3-migration.db")
        }

    @Test
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    fun contactMigrationAddsPendingIdentityAndPreservesDependentRows(): Unit =
        runBlocking {
            val name = "contact-v4-migration.db"
            helper.createDatabase(name, 1).close()
            val versionTwo = helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2)
            versionTwo.close()
            val versionThree = helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3)
            versionThree.execSQL(
                """
                INSERT INTO contact (
                    contact_id, mailbox_id, display_name, identity_key, delivery_key,
                    trust_state, safety_number_hash, created_at
                ) VALUES ('c1', 'mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa', 'Alice', X'01', X'02', 0, NULL, 1)
                """.trimIndent(),
            )
            versionThree.execSQL(
                "INSERT INTO signal_session VALUES ('c1', X'03', X'04', 1, 2)",
            )
            versionThree.execSQL(
                """
                INSERT INTO conversation (
                    conversation_id, contact_id, last_message_id, last_message_at,
                    unread_count, pinned, muted_until
                ) VALUES ('conv1', 'c1', 'm1', 3, 1, 0, NULL)
                """.trimIndent(),
            )
            versionThree.execSQL(
                """
                INSERT INTO message (
                    message_id, conversation_id, direction, status, kind, body, reply_to_id,
                    sent_at, server_seq, server_ts, received_at, created_at
                ) VALUES ('m1', 'conv1', 0, 2, 0, 'body', NULL, 3, 1, 3, 4, 4)
                """.trimIndent(),
            )
            versionThree.execSQL(
                """
                INSERT INTO outbox (
                    message_id, envelope_blob, attempt_count, next_attempt_at, state, expires_at, last_error
                ) VALUES ('m1', X'05', 1, 5, 0, 6, NULL)
                """.trimIndent(),
            )
            versionThree.close()

            val versionFour = helper.runMigrationsAndValidate(name, 4, true, MIGRATION_3_4)
            versionFour
                .query(
                    """
                    SELECT identity_key, pending_identity_key, trust_state
                    FROM contact WHERE contact_id = 'c1'
                    """.trimIndent(),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertArrayEquals(byteArrayOf(1), cursor.getBlob(0))
                    assertNull(cursor.getBlob(1))
                    assertEquals(1, cursor.getInt(2))
                }
            listOf("signal_session", "conversation", "message", "outbox").forEach { table ->
                versionFour
                    .query("SELECT COUNT(*) FROM $table")
                    .use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        assertEquals(1, cursor.getInt(0))
                    }
            }
            versionFour.close()
            val versionFive = helper.runMigrationsAndValidate(name, 5, true, MIGRATION_4_5)
            versionFive
                .query("SELECT delivery_key_revision FROM contact WHERE contact_id = 'c1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getLong(0))
                }
            versionFive
                .query("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'outbox'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertTrue(cursor.getString(0).contains("CHECK (state IN (0, 1, 2))"))
                }
            assertThrows(SQLiteException::class.java) {
                versionFive.execSQL("UPDATE outbox SET state = 3 WHERE message_id = 'm1'")
            }
            versionFive.close()
            val versionSix = helper.runMigrationsAndValidate(name, 6, true, MIGRATION_5_6)
            versionSix
                .query("PRAGMA table_info(signal_session)")
                .use { cursor ->
                    var hasSessionRevision = false
                    while (cursor.moveToNext()) {
                        if (cursor.getString(1) == "session_revision") hasSessionRevision = true
                    }
                    assertTrue(hasSessionRevision)
                }
            versionSix
                .query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'quarantined_inbound'")
                .use { cursor -> assertTrue(cursor.moveToFirst()) }
            versionSix.close()
            val versionSeven = helper.runMigrationsAndValidate(name, 7, true, MIGRATION_6_7)
            versionSeven
                .query(
                    """
                    SELECT nickname, dynamic_color, accent_key, theme_mode,
                        app_lock_enabled, app_lock_timeout_minutes
                    FROM user_preferences WHERE id = 1
                    """.trimIndent(),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertNull(cursor.getString(0))
                    assertEquals(1, cursor.getInt(1))
                    assertEquals("electric", cursor.getString(2))
                    assertEquals("system", cursor.getString(3))
                    assertEquals(0, cursor.getInt(4))
                    assertEquals(0, cursor.getInt(5))
                }
            versionSeven.close()
            val versionEight = helper.runMigrationsAndValidate(name, 8, true, MIGRATION_7_8)
            versionEight
                .query("SELECT blocked FROM contact WHERE contact_id = 'c1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            versionEight.close()
            val versionNine = helper.runMigrationsAndValidate(name, 9, true, MIGRATION_8_9)
            versionNine
                .query("SELECT favorite FROM contact WHERE contact_id = 'c1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            versionNine.close()
            val versionTen = helper.runMigrationsAndValidate(name, 10, true, MIGRATION_9_10)
            versionTen.query("PRAGMA table_info(account_state)").use { cursor ->
                val columnNames = mutableSetOf<String>()
                while (cursor.moveToNext()) columnNames += cursor.getString(1)
                assertTrue("next_delivery_key_generation" in columnNames)
                assertTrue("pending_delivery_key_generation" in columnNames)
            }
            versionTen
                .query("SELECT accepted_delivery_key_generation FROM contact WHERE contact_id = 'c1'")
                .use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0L, cursor.getLong(0))
                }
            versionTen
                .query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'control_outbox'")
                .use { cursor -> assertTrue(cursor.moveToFirst()) }
            versionTen.close()
            context.deleteDatabase(name)
        }

    @Test
    fun controlOutboxSurvivesConversationDeletionAndCascadesWithContact() {
        val name = "control-outbox-cascade.db"
        val database = helper.createDatabase(name, 10)
        database.execSQL("PRAGMA foreign_keys = ON")
        database.execSQL(
            """
            INSERT INTO contact (
                contact_id, mailbox_id, display_name, identity_key, pending_identity_key,
                delivery_key, trust_state, safety_number_hash, created_at, delivery_key_revision,
                accepted_delivery_key_generation, blocked, favorite
            ) VALUES ('c1', 'mbx_1', 'Alice', NULL, NULL, X'01', 0, NULL, 1, 0, 0, 0, 0)
            """.trimIndent(),
        )
        database.execSQL(
            """
            INSERT INTO conversation (
                conversation_id, contact_id, last_message_id, last_message_at,
                unread_count, pinned, muted_until
            ) VALUES ('v1', 'c1', NULL, NULL, 0, 0, NULL)
            """.trimIndent(),
        )
        database.execSQL(
            """
            INSERT INTO control_outbox (
                control_id, contact_id, control_kind, generation, payload_blob, envelope_blob,
                state, attempt_count, next_attempt_at, expires_at, last_error
            ) VALUES ('ctrl1', 'c1', 'delivery_key_rotation', 2, X'01', NULL, 0, 0, 1, 2, NULL)
            """.trimIndent(),
        )
        database.execSQL("DELETE FROM conversation WHERE conversation_id = 'v1'")
        database.query("SELECT COUNT(*) FROM control_outbox WHERE control_id = 'ctrl1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        database.execSQL("DELETE FROM contact WHERE contact_id = 'c1'")
        database.query("SELECT COUNT(*) FROM control_outbox WHERE control_id = 'ctrl1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun preKeyReservationsAdvanceWithoutReusingIds() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                assertEquals(
                    PreKeyIdReservation.Reserved(listOf(1, 2, 3)),
                    db.keyStore.reservePreKeyIds(PreKeyNamespace.OneTime, 3),
                )
                assertEquals(
                    PreKeyIdReservation.Reserved(listOf(4, 5)),
                    db.keyStore.reservePreKeyIds(PreKeyNamespace.OneTime, 2),
                )
                assertEquals(
                    PreKeyIdReservation.Reserved(listOf(1)),
                    db.keyStore.reservePreKeyIds(PreKeyNamespace.Kyber, 1),
                )
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun atomicInboundCommitDeletesConsumedPreKeysRetainingLastResort() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                setupInboundPreKeys(db)

                val session =
                    SignalSessionStorage(
                        contactId = ContactId("c1"),
                        recordBlob = ImmutableBytes(byteArrayOf(5, 5, 5)),
                        recordIv = ImmutableBytes(byteArrayOf(6, 6, 6)),
                        recordVersion = 1,
                        updatedAtMillis = 2000L,
                    )
                val message =
                    Message(
                        id = MessageId("msg-1"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Inbound,
                        status = MessageStatus.Delivered,
                        kind = MessageKind.Text,
                        body = "Hello",
                        replyToId = null,
                        sentAtMillis = 2000L,
                        serverSeq = 1L,
                        serverTsMillis = 2005L,
                        receivedAtMillis = 2010L,
                        createdAtMillis = 2010L,
                    )
                val commit =
                    InboundMessageCommit(
                        serverSeq = 1L,
                        serverTsMillis = 2005L,
                        contactId = ContactId("c1"),
                        identityKey = ImmutableBytes(byteArrayOf(1)),
                        expectedSessionRevision = null,
                        message = message,
                        session = session,
                        disposition = InboundDisposition.Stored,
                        consumedOneTimePreKeyId = 10,
                        consumedOneTimeKyberPreKeyId = 98,
                        committedAtMillis = 2010L,
                    )

                val result = db.messageStore.commitInbound(commit)
                assertTrue(result is InboundCommitResult.Committed)
                assertEquals(
                    listOf(MessageId("msg-1")),
                    db.notificationStore
                        .observePending()
                        .first()
                        .map { it.messageId },
                )
                assertNull(db.keyStore.getOneTimePreKey(10))
                assertNull(db.keyStore.getKyberPreKey(98))
                assertNotNull(db.keyStore.getKyberPreKey(99))

                val storedSession = db.sessionStore.getSession(ContactId("c1"))
                assertNotNull(storedSession)
                assertArrayEquals(byteArrayOf(5, 5, 5), storedSession?.recordBlob?.copyBytes())

                val conv = db.conversationStore.observeConversation(ConversationId("conv1")).first()
                assertEquals(MessageId("msg-1"), conv?.lastMessageId)
                assertEquals(1, conv?.unreadCount)

                db.keyStore.putOneTimePreKeys(
                    listOf(
                        OneTimePreKeyStorage(
                            preKeyId = 11,
                            publicKey = ImmutableBytes(byteArrayOf(13)),
                            wrappedPrivateKey = ImmutableBytes(byteArrayOf(14)),
                            wrapIv = ImmutableBytes(byteArrayOf(15)),
                            uploaded = true,
                        ),
                    ),
                )
                val duplicateResult =
                    db.messageStore.commitInbound(
                        commit.copy(
                            serverSeq = 2L,
                            session = session.copy(recordBlob = ImmutableBytes(byteArrayOf(8, 8, 8))),
                            expectedSessionRevision = 0,
                            consumedOneTimePreKeyId = 11,
                            consumedOneTimeKyberPreKeyId = null,
                        ),
                    )
                assertTrue(duplicateResult is InboundCommitResult.Committed)
                assertEquals(
                    1,
                    db.notificationStore
                        .observePending()
                        .first()
                        .size,
                )
                assertNull(db.keyStore.getOneTimePreKey(11))
                assertNotNull(db.keyStore.getKyberPreKey(99))
                assertArrayEquals(
                    byteArrayOf(8, 8, 8),
                    db.sessionStore
                        .getSession(ContactId("c1"))
                        ?.recordBlob
                        ?.copyBytes(),
                )
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun inboundMessagesAtomicallyQueueDebouncedReceiptCandidatesAndIgnoreDuplicates() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val firstCandidate = receiptCandidate("receipt-1", 2_250L)
                val first = inboundCommit(1L, inboundMessage("inbound-1", 1L), firstCandidate)
                assertTrue(db.messageStore.commitInbound(first) is InboundCommitResult.Committed)

                val secondCandidate = receiptCandidate("receipt-2", 2_350L)
                val second = inboundCommit(2L, inboundMessage("inbound-2", 2L), secondCandidate, 0L)
                assertTrue(db.messageStore.commitInbound(second) is InboundCommitResult.Committed)

                assertTrue(db.outboxStore.dueControlItems(2_250L).isEmpty())
                val due = db.outboxStore.dueControlItems(2_350L)
                assertEquals(listOf(1L, 2L), due.map { it.control.generation }.sorted())
                assertEquals(setOf("receipt-1", "receipt-2"), due.map { it.control.controlId }.toSet())
                assertTrue(due.all { it.control.nextAttemptAtMillis == 2_350L })
                assertEquals(
                    2,
                    db.messageStore
                        .observeMessages(ConversationId("conv1"))
                        .first()
                        .size,
                )
                assertEquals(
                    2,
                    db.notificationStore
                        .observePending()
                        .first()
                        .size,
                )

                val duplicate =
                    db.messageStore.commitInbound(
                        inboundCommit(
                            serverSeq = 3L,
                            message = inboundMessage("inbound-1", 3L),
                            candidate = receiptCandidate("duplicate-receipt", 2_600L),
                            expectedSessionRevision = 1L,
                        ),
                    )
                assertEquals(InboundDisposition.Duplicate, (duplicate as InboundCommitResult.Committed).disposition)
                assertEquals(2, db.outboxStore.dueControlItems(2_600L).size)
                assertEquals(
                    2,
                    db.notificationStore
                        .observePending()
                        .first()
                        .size,
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun blockedInboundMessageDoesNotQueueDeliveryReceipt() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                db.contactStore.setBlocked(ContactId("c1"), true)

                val result =
                    db.messageStore.commitInbound(
                        inboundCommit(
                            serverSeq = 1L,
                            message = inboundMessage("blocked-inbound", 1L),
                            candidate = receiptCandidate("blocked-receipt", 1_250L),
                        ),
                    )

                assertEquals(InboundDisposition.Blocked, (result as InboundCommitResult.Committed).disposition)
                assertTrue(
                    db.messageStore
                        .observeMessages(ConversationId("conv1"))
                        .first()
                        .isEmpty(),
                )
                assertTrue(db.outboxStore.dueControlItems(1_250L).isEmpty())
                assertTrue(
                    db.notificationStore
                        .observePending()
                        .first()
                        .isEmpty(),
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun quarantinedMessageQueuesReceiptOnlyWhenReplayCommitsToTimeline() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val quarantined =
                    QuarantinedInboundStorage(
                        serverSeq = 5L,
                        senderMailboxId = "mb1",
                        serverTsMillis = 5_000L,
                        envelope = ImmutableBytes(byteArrayOf(5)),
                        reason = QuarantineReason.UnknownSender,
                        expiresAtMillis = 100_000L,
                    )
                db.inboundStore.quarantine(quarantined, 5_000L)
                assertTrue(db.outboxStore.dueControlItems(5_250L).isEmpty())

                val replayCommit =
                    inboundCommit(
                        serverSeq = 5L,
                        message = inboundMessage("quarantined-inbound", 5L),
                        candidate = receiptCandidate("quarantine-replay-receipt", 5_250L),
                        quarantinedServerSeq = 5L,
                        allowSettledReplay = true,
                    )
                assertTrue(db.messageStore.commitInbound(replayCommit) is InboundCommitResult.Committed)

                assertEquals(
                    1,
                    db.messageStore
                        .observeMessages(ConversationId("conv1"))
                        .first()
                        .size,
                )
                assertEquals(1, db.outboxStore.dueControlItems(5_250L).size)
                assertTrue(db.inboundStore.quarantinedForMailbox("mb1").isEmpty())
                assertEquals(
                    1,
                    db.notificationStore
                        .observePending()
                        .first()
                        .size,
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun deliveryReceiptPromotesOnlySentMessagesInTheContactConversation() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val sent = outboundMessage("sent", MessageStatus.Sent)
                val read = outboundMessage("read", MessageStatus.Read)
                val pending = outboundMessage("pending", MessageStatus.Pending)
                val failed = outboundMessage("failed", MessageStatus.Failed)
                listOf(sent, read, pending, failed).forEach { message ->
                    assertTrue(db.messageStore.enqueue(ContactId("c1"), message) is MessageEnqueueResult.Enqueued)
                }

                val result =
                    db.messageStore.commitInbound(
                        inboundCommit(
                            serverSeq = 1L,
                            message = null,
                            control =
                                PlaintextControl.DeliveryReceipt(
                                    listOf(
                                        sent.id,
                                        read.id,
                                        pending.id,
                                        failed.id,
                                        MessageId("unknown-message"),
                                    ),
                                ),
                            disposition = InboundDisposition.DeliveryReceipt,
                        ),
                    )

                assertEquals(InboundDisposition.DeliveryReceipt, (result as InboundCommitResult.Committed).disposition)
                assertEquals(MessageStatus.Delivered, db.messageStore.getMessage(sent.id)?.status)
                assertEquals(MessageStatus.Read, db.messageStore.getMessage(read.id)?.status)
                assertEquals(MessageStatus.Pending, db.messageStore.getMessage(pending.id)?.status)
                assertEquals(MessageStatus.Failed, db.messageStore.getMessage(failed.id)?.status)
                assertTrue(
                    db.notificationStore
                        .observePending()
                        .first()
                        .isEmpty(),
                )
                assertEquals(
                    4,
                    db.messageStore
                        .observeMessages(ConversationId("conv1"))
                        .first()
                        .size,
                )
                assertEquals(
                    0,
                    db.conversationStore
                        .observeConversation(ConversationId("conv1"))
                        .first()
                        ?.unreadCount,
                )
                assertTrue(db.outboxStore.dueControlItems(1_000L).isEmpty())
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun inboundDeliveryKeyRotationUpdatesContactWithoutCreatingConversationOrMessage() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                db.contactStore.putContact(
                    Contact(
                        id = ContactId("c1"),
                        mailboxId = MailboxId("mb1"),
                        displayName = "Alice",
                        createdAtMillis = 1000L,
                    ),
                    ContactKeyStorage(
                        contactId = "c1",
                        identityKey = null,
                        deliveryKey = ImmutableBytes(ByteArray(16) { 1 }),
                        safetyNumberHash = null,
                    ),
                )
                val nextKey = ByteArray(16) { 2 }
                val commit =
                    InboundMessageCommit(
                        serverSeq = 1L,
                        serverTsMillis = 1000L,
                        contactId = ContactId("c1"),
                        identityKey = ImmutableBytes(byteArrayOf(3)),
                        expectedSessionRevision = null,
                        session =
                            SignalSessionStorage(
                                contactId = ContactId("c1"),
                                recordBlob = ImmutableBytes(byteArrayOf(4)),
                                recordIv = ImmutableBytes(byteArrayOf(5)),
                                recordVersion = 1,
                                updatedAtMillis = 1000L,
                            ),
                        message = null,
                        control =
                            PlaintextControl.DeliveryKeyRotation(
                                Base64.getUrlEncoder().withoutPadding().encodeToString(nextKey),
                                2L,
                            ),
                        disposition = InboundDisposition.DeliveryKeyRotation,
                        consumedOneTimePreKeyId = null,
                        consumedOneTimeKyberPreKeyId = null,
                        committedAtMillis = 1000L,
                    )

                assertEquals(
                    InboundCommitResult.Committed(InboundDisposition.DeliveryKeyRotation, 1L),
                    db.messageStore.commitInbound(commit),
                )
                val contact = db.contactStore.getSecurityByContactId(ContactId("c1"))
                assertArrayEquals(nextKey, contact?.deliveryKey?.copyBytes())
                assertEquals(2L, contact?.acceptedDeliveryKeyGeneration)
                assertEquals(1L, contact?.deliveryKeyRevision)
                assertTrue(
                    db.conversationStore
                        .observeSummaries()
                        .first()
                        .isEmpty(),
                )

                val stale =
                    commit.copy(
                        serverSeq = 2L,
                        expectedSessionRevision = 0L,
                        session =
                            commit.session.copy(
                                recordBlob = ImmutableBytes(byteArrayOf(6)),
                                updatedAtMillis = 2000L,
                            ),
                        control =
                            PlaintextControl.DeliveryKeyRotation(
                                Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16) { 7 }),
                                1L,
                            ),
                        committedAtMillis = 2000L,
                    )
                assertEquals(
                    InboundCommitResult.Committed(InboundDisposition.StaleDeliveryKeyRotation, 2L),
                    db.messageStore.commitInbound(stale),
                )
                val afterStale = db.contactStore.getSecurityByContactId(ContactId("c1"))
                assertArrayEquals(nextKey, afterStale?.deliveryKey?.copyBytes())
                assertEquals(2L, afterStale?.acceptedDeliveryKeyGeneration)
                assertEquals(1L, afterStale?.deliveryKeyRevision)
            } finally {
                db.close()
            }
        }

    private suspend fun setupContactAndConversation(db: ValenceDatabase) {
        val contact =
            Contact(
                id = ContactId("c1"),
                mailboxId = MailboxId("mb1"),
                displayName = "Alice",
                createdAtMillis = 1000L,
            )
        val contactKeys =
            ContactKeyStorage(
                contactId = "c1",
                identityKey = ImmutableBytes(byteArrayOf(1)),
                deliveryKey = ImmutableBytes(byteArrayOf(2)),
                safetyNumberHash = null,
            )
        db.contactStore.putContact(contact, contactKeys)

        val conversation =
            Conversation(
                id = ConversationId("conv1"),
                contactId = ContactId("c1"),
                lastMessageId = null,
                lastMessageAtMillis = null,
                unreadCount = 0,
                pinned = false,
                mutedUntilMillis = null,
            )
        db.conversationStore.putConversation(conversation)
    }

    private fun receiptCandidate(
        controlId: String,
        nextAttemptAtMillis: Long,
    ) = DeliveryReceiptOutboxCandidate(
        controlId = controlId,
        payloadBlob = ImmutableBytes(byteArrayOf(1, 2, 3)),
        nextAttemptAtMillis = nextAttemptAtMillis,
        expiresAtMillis = 30L * 24 * 60 * 60 * 1000,
    )

    private fun inboundMessage(
        id: String,
        serverSeq: Long,
    ) = Message(
        id = MessageId(id),
        conversationId = ConversationId("conv1"),
        direction = MessageDirection.Inbound,
        status = MessageStatus.Delivered,
        kind = MessageKind.Text,
        body = "message-$id",
        replyToId = null,
        sentAtMillis = serverSeq * 1_000,
        serverSeq = serverSeq,
        serverTsMillis = serverSeq * 1_000,
        receivedAtMillis = serverSeq * 1_000,
        createdAtMillis = serverSeq * 1_000,
    )

    private fun outboundMessage(
        id: String,
        status: MessageStatus,
    ) = Message(
        id = MessageId(id),
        conversationId = ConversationId("conv1"),
        direction = MessageDirection.Outbound,
        status = status,
        kind = MessageKind.Text,
        body = "message-$id",
        replyToId = null,
        sentAtMillis = 1_000L,
        serverSeq = null,
        serverTsMillis = null,
        receivedAtMillis = null,
        createdAtMillis = 1_000L,
    )

    private fun inboundCommit(
        serverSeq: Long,
        message: Message?,
        candidate: DeliveryReceiptOutboxCandidate? = null,
        expectedSessionRevision: Long? = null,
        control: PlaintextControl? = null,
        disposition: InboundDisposition = InboundDisposition.Stored,
        quarantinedServerSeq: Long? = null,
        allowSettledReplay: Boolean = false,
    ) = InboundMessageCommit(
        serverSeq = serverSeq,
        serverTsMillis = serverSeq * 1_000,
        contactId = ContactId("c1"),
        identityKey = ImmutableBytes(byteArrayOf(1)),
        expectedSessionRevision = expectedSessionRevision,
        session =
            SignalSessionStorage(
                contactId = ContactId("c1"),
                recordBlob = ImmutableBytes(byteArrayOf(serverSeq.toByte())),
                recordIv = ImmutableBytes(byteArrayOf(2)),
                recordVersion = 1,
                updatedAtMillis = serverSeq * 1_000,
                sessionRevision = expectedSessionRevision ?: 0L,
            ),
        message = message,
        control = control,
        deliveryReceiptCandidate = candidate,
        disposition = disposition,
        consumedOneTimePreKeyId = null,
        consumedOneTimeKyberPreKeyId = null,
        quarantinedServerSeq = quarantinedServerSeq,
        committedAtMillis = serverSeq * 1_000,
        allowSettledReplay = allowSettledReplay,
    )

    private suspend fun openInMemory(
        provider: DatabasePassphraseProvider,
        clock: Clock = MutableClock(1_000L),
    ): ValenceDatabase =
        when (val result = ValenceDatabaseFactory.openInMemory(context, provider, dispatchers, clock)) {
            is DatabaseOpenResult.Opened -> result.database

            is DatabaseOpenResult.OpenFailed,
            DatabaseOpenResult.PassphraseUnavailable,
            -> throw AssertionError(result)
        }

    private suspend fun open(
        provider: DatabasePassphraseProvider,
        databaseName: String,
    ): ValenceDatabase =
        when (val result = ValenceDatabaseFactory.open(context, provider, dispatchers, databaseName)) {
            is DatabaseOpenResult.Opened -> result.database

            is DatabaseOpenResult.OpenFailed,
            DatabaseOpenResult.PassphraseUnavailable,
            -> throw AssertionError(result)
        }

    private suspend fun establishContactSession(
        database: ValenceDatabase,
        contactIdValue: String,
        mailboxIdValue: String,
        displayName: String,
    ) {
        val contactId = ContactId(contactIdValue)
        val identityKey = ImmutableBytes(byteArrayOf(3, 4, 5))
        database.contactStore.putContact(
            Contact(
                id = contactId,
                mailboxId = MailboxId(mailboxIdValue),
                displayName = displayName,
                createdAtMillis = 1_000L,
                trustState = ContactTrustState.TOFU,
            ),
            ContactKeyStorage(
                contactId = contactIdValue,
                identityKey = identityKey,
                deliveryKey = ImmutableBytes(ByteArray(16)),
                safetyNumberHash = null,
                trustState = ContactTrustState.TOFU,
            ),
        )
        assertEquals(
            ContactSessionCommitResult.Committed,
            database.contactStore.commitSessionSetup(
                contactId = contactId,
                session =
                    SignalSessionStorage(
                        contactId,
                        ImmutableBytes(byteArrayOf(11)),
                        ImmutableBytes(byteArrayOf(12)),
                        1,
                        2_000L,
                    ),
                identityKey = identityKey,
                conversation =
                    Conversation(
                        id = ConversationId("conversation-$contactIdValue"),
                        contactId = contactId,
                        lastMessageId = null,
                        lastMessageAtMillis = null,
                        unreadCount = 0,
                        pinned = false,
                        mutedUntilMillis = null,
                    ),
            ),
        )
    }

    private suspend fun setupInboundPreKeys(db: ValenceDatabase) {
        db.keyStore.putOneTimePreKeys(
            listOf(
                OneTimePreKeyStorage(
                    preKeyId = 10,
                    publicKey = ImmutableBytes(byteArrayOf(10)),
                    wrappedPrivateKey = ImmutableBytes(byteArrayOf(11)),
                    wrapIv = ImmutableBytes(byteArrayOf(12)),
                    uploaded = true,
                ),
            ),
        )
        db.keyStore.replaceLastResortKyberPreKey(
            KyberPreKeyStorage(
                preKeyId = 99,
                publicKey = ImmutableBytes(byteArrayOf(99)),
                wrappedPrivateKey = ImmutableBytes(byteArrayOf(98)),
                wrapIv = ImmutableBytes(byteArrayOf(97)),
                signature = ImmutableBytes(byteArrayOf(96)),
                role = KyberPreKeyRole.LastResort,
                uploaded = true,
                createdAtMillis = 1000L,
                retiredAtMillis = null,
            ),
            retiredAtMillis = 1000L,
        )
        db.keyStore.putOneTimeKyberPreKeys(
            listOf(
                KyberPreKeyStorage(
                    preKeyId = 98,
                    publicKey = ImmutableBytes(byteArrayOf(98)),
                    wrappedPrivateKey = ImmutableBytes(byteArrayOf(97)),
                    wrapIv = ImmutableBytes(byteArrayOf(96)),
                    signature = ImmutableBytes(byteArrayOf(95)),
                    role = KyberPreKeyRole.OneTime,
                    uploaded = true,
                    createdAtMillis = 1000L,
                    retiredAtMillis = null,
                ),
            ),
        )
    }

    @Test
    @Suppress("LongMethod")
    fun atomicOutboundLifecycle() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)

                val message =
                    Message(
                        id = MessageId("msg-out-1"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Outbound test",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )

                val enqueueResult = db.messageStore.enqueue(ContactId("c1"), message)
                assertEquals(message, (enqueueResult as MessageEnqueueResult.Enqueued).message)

                val session =
                    SignalSessionStorage(
                        contactId = ContactId("c1"),
                        recordBlob = ImmutableBytes(byteArrayOf(1, 1)),
                        recordIv = ImmutableBytes(byteArrayOf(2, 2)),
                        recordVersion = 1,
                        updatedAtMillis = 1050L,
                    )
                db.sessionStore.putSession(session)
                val envelope = ImmutableBytes(byteArrayOf(9, 9, 9))
                assertEquals(
                    MessageMutationResult.Updated,
                    db.messageStore.sealOutbound(message.id, session, envelope),
                )
                val advancedSession =
                    session.copy(
                        recordBlob = ImmutableBytes(byteArrayOf(8, 8)),
                        updatedAtMillis = 1060L,
                    )
                assertEquals(
                    MessageMutationResult.MissingOutbox,
                    db.messageStore.sealOutbound(message.id, advancedSession, ImmutableBytes(byteArrayOf(6))),
                )
                assertArrayEquals(
                    byteArrayOf(1, 1),
                    db.sessionStore
                        .getSession(ContactId("c1"))
                        ?.recordBlob
                        ?.copyBytes(),
                )

                val due = db.outboxStore.dueItems(2000L)
                assertEquals(1, due.size)
                assertArrayEquals(byteArrayOf(9, 9, 9), requireNotNull(due[0].envelope).copyBytes())

                val contactRevision =
                    requireNotNull(db.contactStore.getSecurityByContactId(ContactId("c1"))).deliveryKeyRevision
                val pausedCount =
                    db.outboxStore.pauseForContactAtRevision(ContactId("c1"), contactRevision)
                assertEquals(DeliveryKeyPauseResult.Paused, pausedCount)
                assertEquals(0, db.outboxStore.dueItems(2000L).size)

                val resumed =
                    db.contactStore.updateDeliveryKeyAndResumeOutbox(
                        ContactId("c1"),
                        ImmutableBytes(byteArrayOf(7, 7)),
                        2500L,
                    )
                assertEquals(ContactDeliveryKeyUpdateResult.Updated(1), resumed)
                assertEquals(
                    contactRevision + 1,
                    db.contactStore.getSecurityByContactId(ContactId("c1"))?.deliveryKeyRevision,
                )
                assertArrayEquals(
                    byteArrayOf(7, 7),
                    db.contactStore
                        .getSecurityByMailboxId("mb1")
                        ?.deliveryKey
                        ?.copyBytes(),
                )
                assertEquals(1, db.outboxStore.dueItems(3000L).size)

                assertTrue(db.outboxStore.scheduleRetry(message.id, 2, 3500L, 429))
                assertEquals(0, db.outboxStore.dueItems(3000L).size)
                assertEquals(1, db.outboxStore.dueItems(3600L).size)

                assertEquals(MessageMutationResult.Updated, db.messageStore.markSent(message.id, 3600L))
                assertEquals(0, db.outboxStore.dueItems(3000L).size)
                val updatedMsg = db.messageStore.getMessage(message.id)
                assertEquals(MessageStatus.Sent, updatedMsg?.status)
                assertEquals(3600L, updatedMsg?.serverTsMillis)
            } finally {
                db.close()
            }
        }

    @Test
    fun enqueueLazilyCreatesOneConversationAndUnsealedOutboxRow() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val contactId = ContactId("lazy-contact")
                db.contactStore.putContact(
                    Contact(
                        id = contactId,
                        mailboxId = MailboxId("mbx_lazy"),
                        displayName = "Alice",
                        createdAtMillis = 1000L,
                        trustState = ContactTrustState.PENDING_TOFU,
                    ),
                    ContactKeyStorage(
                        contactId = contactId.value,
                        identityKey = null,
                        deliveryKey = ImmutableBytes(ByteArray(16)),
                        safetyNumberHash = null,
                        trustState = ContactTrustState.PENDING_TOFU,
                    ),
                )
                val message =
                    Message(
                        id = MessageId("lazy-message"),
                        conversationId = ConversationId("candidate-conversation"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Hello",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )

                val result = db.messageStore.enqueue(contactId, message) as MessageEnqueueResult.Enqueued

                assertEquals(ConversationId("candidate-conversation"), result.message.conversationId)
                assertEquals(
                    1,
                    db.conversationStore
                        .observeConversations()
                        .first()
                        .size,
                )
                val due = db.outboxStore.dueItems(1000L).single()
                assertNull(due.envelope)
                assertEquals(OutboxState.Ready, due.outbox.state)
            } finally {
                db.close()
            }
        }

    @Test
    fun dueOutboxItemsRetainPersistedAttachmentReferencesAndLocalState() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val reference =
                    AttachmentReference(
                        blobId = "blob-outbound",
                        key = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(44)),
                        contentType = "image/jpeg",
                        sizeBytes = 42L,
                        fileName = "photo.jpg",
                    )
                val localAttachment =
                    AttachmentLocalState(
                        blobId = reference.blobId,
                        state = AttachmentState.UPLOADED,
                        localPath = "/attachments/photo.jpg",
                    )
                val message =
                    Message(
                        id = MessageId("attachment-outbox-message"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Attachment,
                        body = null,
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                        attachments = listOf(reference),
                        localAttachments = listOf(localAttachment),
                    )
                db.messageStore.enqueue(ContactId("c1"), message)

                val queued =
                    db.outboxStore
                        .dueItems(1000L)
                        .single()
                        .message

                assertEquals(listOf(reference), queued.attachments)
                assertEquals(listOf(localAttachment), queued.localAttachments)
            } finally {
                db.close()
            }
        }

    @Test
    fun staleDeliveryKeyRevisionCannotPauseMessagesUsingUpdatedKey() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val contactId = ContactId("c1")
                val message =
                    Message(
                        id = MessageId("revision-message"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Hello",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )
                db.messageStore.enqueue(contactId, message)
                val oldRevision =
                    requireNotNull(
                        db.contactStore.getSecurityByContactId(contactId),
                    ).deliveryKeyRevision
                db.contactStore.updateDeliveryKeyAndResumeOutbox(
                    contactId,
                    ImmutableBytes(ByteArray(16) { 1 }),
                    2000L,
                )

                assertEquals(
                    DeliveryKeyPauseResult.RevisionChanged,
                    db.outboxStore.pauseForContactAtRevision(contactId, oldRevision),
                )
                assertEquals(1, db.outboxStore.dueItems(2000L).size)
                assertEquals(
                    DeliveryKeyPauseResult.Paused,
                    db.outboxStore.pauseForContactAtRevision(contactId, oldRevision + 1),
                )
                assertEquals(0, db.outboxStore.dueItems(2000L).size)
            } finally {
                db.close()
            }
        }

    @Test
    fun outboundStateRollsBackWhenItsOutboxOrMessageRowIsMissing() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val session =
                    SignalSessionStorage(
                        contactId = ContactId("c1"),
                        recordBlob = ImmutableBytes(byteArrayOf(3, 3)),
                        recordIv = ImmutableBytes(byteArrayOf(4, 4)),
                        recordVersion = 1,
                        updatedAtMillis = 2000L,
                    )

                assertEquals(
                    MessageMutationResult.MissingOutbox,
                    db.messageStore.sealOutbound(
                        MessageId("missing"),
                        session,
                        ImmutableBytes(byteArrayOf(5)),
                    ),
                )
                assertNull(db.sessionStore.getSession(ContactId("c1")))

                val message =
                    Message(
                        id = MessageId("outbound-no-outbox"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Rollback",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )
                db.messageStore.enqueue(ContactId("c1"), message)
                (db as ValenceDatabaseImpl).roomDatabase.outboxDao().deleteOutbox(message.id.value)

                assertEquals(
                    MessageMutationResult.MissingOutbox,
                    db.messageStore.markSent(message.id, 3000L),
                )
                assertEquals(MessageStatus.Pending, db.messageStore.getMessage(message.id)?.status)
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun changedIdentityConfirmationPromotesPendingKeyAndDeletesOldSession() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val oldIdentity = ImmutableBytes(byteArrayOf(1, 2, 3))
                val newIdentity = ImmutableBytes(byteArrayOf(4, 5, 6))
                val contactId = ContactId("changed-contact")
                val contact =
                    Contact(
                        id = contactId,
                        mailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"),
                        displayName = "Alice",
                        createdAtMillis = 1000L,
                        trustState = ContactTrustState.TOFU,
                    )
                db.contactStore.putContact(
                    contact,
                    ContactKeyStorage(
                        contactId = contactId.value,
                        identityKey = oldIdentity,
                        deliveryKey = ImmutableBytes(ByteArray(16)),
                        safetyNumberHash = null,
                        trustState = ContactTrustState.TOFU,
                    ),
                )
                val message =
                    Message(
                        id = MessageId("changed-outbox"),
                        conversationId = ConversationId("candidate-conversation"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Held",
                        replyToId = null,
                        sentAtMillis = 1500L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1500L,
                    )
                db.messageStore.enqueue(contactId, message)
                val session =
                    SignalSessionStorage(
                        contactId = contactId,
                        recordBlob = ImmutableBytes(byteArrayOf(7)),
                        recordIv = ImmutableBytes(byteArrayOf(8)),
                        recordVersion = 1,
                        updatedAtMillis = 2000L,
                    )
                db.sessionStore.putSession(session)
                assertEquals(
                    MessageMutationResult.Updated,
                    db.messageStore.sealOutbound(
                        message.id,
                        session,
                        ImmutableBytes(byteArrayOf(9)),
                    ),
                )
                assertEquals(
                    ContactIdentityUpdateResult.Recorded,
                    db.contactStore.recordPendingIdentity(contactId, newIdentity),
                )
                assertEquals(0, db.outboxStore.dueItems(2500L).size)

                assertEquals(
                    ContactIdentityConfirmationStoreResult.Confirmed,
                    db.contactStore.confirmPendingIdentity(
                        contactId = contactId,
                        expectedIdentityKey = newIdentity,
                        trustState = ContactTrustState.VERIFIED,
                        safetyNumberHash = ImmutableBytes(ByteArray(32) { 9 }),
                        nowMillis = 3000L,
                    ),
                )
                val updated = db.contactStore.getSecurityByContactId(contactId)
                assertArrayEquals(newIdentity.copyBytes(), updated?.identityKey?.copyBytes())
                assertNull(updated?.pendingIdentityKey)
                assertEquals(ContactTrustState.VERIFIED, updated?.trustState)
                assertNull(db.sessionStore.getSession(contactId))
                val resumed = db.outboxStore.dueItems(3000L).single()
                assertEquals(OutboxState.Ready, resumed.outbox.state)
                assertNull(resumed.envelope)
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun identityConfirmationReplacesOnlyPausedRotationControlsForActiveContacts() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val room = (db as ValenceDatabaseImpl).roomDatabase
                val controls =
                    listOf(
                        Triple(ContactId("active-control"), false, true),
                        Triple(ContactId("active-no-control"), false, false),
                        Triple(ContactId("blocked-control"), true, true),
                    )
                controls.forEachIndexed { index, (contactId, blocked, hasPausedControl) ->
                    db.contactStore.putContact(
                        Contact(
                            id = contactId,
                            mailboxId = MailboxId("mbx_${index.toString().padStart(26, 'a')}"),
                            displayName = "Contact $index",
                            createdAtMillis = 1000L,
                            trustState = ContactTrustState.TOFU,
                            blocked = blocked,
                        ),
                        ContactKeyStorage(
                            contactId = contactId.value,
                            identityKey = ImmutableBytes(byteArrayOf(1)),
                            deliveryKey = ImmutableBytes(ByteArray(16)),
                            safetyNumberHash = null,
                            trustState = ContactTrustState.TOFU,
                        ),
                    )
                    assertEquals(
                        ContactIdentityUpdateResult.Recorded,
                        db.contactStore.recordPendingIdentity(contactId, ImmutableBytes(byteArrayOf(2))),
                    )
                    if (hasPausedControl) {
                        room.controlOutboxDao().insert(
                            ControlOutboxEntity(
                                controlId = "paused-$index",
                                contactId = contactId.value,
                                controlKind = "delivery_key_rotation",
                                generation = 1,
                                payloadBlob = ImmutableBytes(byteArrayOf(3)).copyBytes(),
                                envelopeBlob = null,
                                state = ControlOutboxState.PAUSED_IDENTITY_CHANGED.storageValue,
                                nextAttemptAtMillis = 1000L,
                                expiresAtMillis = 100_000L,
                                lastErrorCode = null,
                            ),
                        )
                    }
                    val replacement =
                        ControlOutboxEnqueue(
                            controlId = "replacement-$index",
                            contactId = contactId,
                            controlKind = "delivery_key_rotation",
                            generation = 2,
                            payloadBlob = ImmutableBytes(byteArrayOf(4)),
                            nextAttemptAtMillis = 2000L,
                            expiresAtMillis = 102_000L,
                        )
                    assertEquals(
                        ContactIdentityConfirmationStoreResult.Confirmed,
                        db.contactStore.confirmPendingIdentityWithRotationControl(
                            contactId = contactId,
                            expectedIdentityKey = ImmutableBytes(byteArrayOf(2)),
                            trustState = ContactTrustState.VERIFIED,
                            safetyNumberHash = null,
                            nowMillis = 2000L,
                            replacementControl = replacement,
                        ),
                    )
                    assertEquals(
                        if (hasPausedControl && !blocked) "replacement-$index" else null,
                        room.controlOutboxDao().get("replacement-$index")?.controlId,
                    )
                    if (hasPausedControl && !blocked) {
                        assertNull(room.controlOutboxDao().get("paused-$index"))
                    } else if (hasPausedControl) {
                        assertNotNull(room.controlOutboxDao().get("paused-$index"))
                    }
                }
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun firstSessionCommitPinsVerifiedIdentityAndCreatesConversation() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val contactId = ContactId("pending-contact")
                val contact =
                    Contact(
                        id = contactId,
                        mailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"),
                        displayName = "Alice",
                        createdAtMillis = 1000L,
                        trustState = ContactTrustState.PENDING_TOFU,
                    )
                db.contactStore.insertPendingContact(
                    contact,
                    ContactKeyStorage(
                        contactId = contactId.value,
                        identityKey = null,
                        deliveryKey = ImmutableBytes(ByteArray(16)),
                        safetyNumberHash = null,
                        trustState = ContactTrustState.PENDING_TOFU,
                    ),
                )
                assertNull(
                    db.conversationStore
                        .observeConversations()
                        .first()
                        .firstOrNull(),
                )

                assertEquals(
                    ContactSessionCommitResult.Committed,
                    db.contactStore.commitSessionSetup(
                        contactId = contactId,
                        session =
                            SignalSessionStorage(
                                contactId,
                                ImmutableBytes(byteArrayOf(1)),
                                ImmutableBytes(byteArrayOf(2)),
                                1,
                                2000L,
                            ),
                        identityKey = ImmutableBytes(byteArrayOf(3, 4, 5)),
                        conversation =
                            Conversation(
                                id = ConversationId("pending-conversation"),
                                contactId = contactId,
                                lastMessageId = null,
                                lastMessageAtMillis = null,
                                unreadCount = 0,
                                pinned = false,
                                mutedUntilMillis = null,
                            ),
                    ),
                )
                val stored = db.contactStore.getSecurityByContactId(contactId)
                assertArrayEquals(byteArrayOf(3, 4, 5), stored?.identityKey?.copyBytes())
                assertEquals(ContactTrustState.TOFU, stored?.trustState)
                assertNotNull(db.sessionStore.getSession(contactId))
                assertNotNull(
                    db.conversationStore
                        .observeConversation(ConversationId("pending-conversation"))
                        .first(),
                )
            } finally {
                db.close()
            }
        }

    @Test
    fun failExpiredOutboxItemsMarksMessageFailedAndDeletesOutboxRow() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val contact =
                    Contact(
                        id = ContactId("c1"),
                        mailboxId = MailboxId("mb1"),
                        displayName = "Bob",
                        createdAtMillis = 1000L,
                    )
                db.contactStore.putContact(
                    contact,
                    ContactKeyStorage("c1", ImmutableBytes(byteArrayOf(1)), ImmutableBytes(byteArrayOf(2)), null),
                )
                db.conversationStore.putConversation(
                    Conversation(ConversationId("conv1"), ContactId("c1"), null, null, 0, false, null),
                )

                val message =
                    Message(
                        id = MessageId("msg-expired"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "Expiring",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )
                db.messageStore.enqueue(ContactId("c1"), message)

                val futureMillis = 1000L + 31L * 24 * 60 * 60 * 1000L
                val failedCount = db.outboxStore.failExpired(futureMillis)
                assertEquals(1, failedCount)

                val failedMsg = db.messageStore.getMessage(message.id)
                assertEquals(MessageStatus.Failed, failedMsg?.status)
                assertEquals(0, db.outboxStore.dueItems(futureMillis).size)
            } finally {
                db.close()
            }
        }

    @Test
    fun cascadeDeletesConversationAndMessagesOnContactDelete() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val contact =
                    Contact(
                        id = ContactId("c1"),
                        mailboxId = MailboxId("mb1"),
                        displayName = "Alice",
                        createdAtMillis = 1000L,
                    )
                db.contactStore.putContact(
                    contact,
                    ContactKeyStorage("c1", ImmutableBytes(byteArrayOf(1)), ImmutableBytes(byteArrayOf(2)), null),
                )
                db.conversationStore.putConversation(
                    Conversation(ConversationId("conv1"), ContactId("c1"), null, null, 0, false, null),
                )
                db.messageStore.enqueue(
                    ContactId("c1"),
                    Message(
                        id = MessageId("m1"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "hi",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    ),
                )

                assertEquals(ContactStoreMutationResult.Updated, db.contactStore.deleteContact(ContactId("c1")))

                assertNull(db.conversationStore.observeConversation(ConversationId("conv1")).first())
                assertNull(db.messageStore.getMessage(MessageId("m1")))
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun deletingContactRetainsEstablishedSessionForValidatedRequestUntilExpiry() =
        runBlocking {
            val clock = MutableClock(5_000L)
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)), clock)
            val contactId = ContactId("deleted-contact")
            val mailboxId = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa"
            val identityKey = ImmutableBytes(byteArrayOf(3, 4, 5))
            try {
                val contact =
                    Contact(
                        id = contactId,
                        mailboxId = MailboxId(mailboxId),
                        displayName = "Alice",
                        createdAtMillis = 1_000L,
                        trustState = ContactTrustState.TOFU,
                    )
                db.contactStore.putContact(
                    contact,
                    ContactKeyStorage(
                        contactId = contactId.value,
                        identityKey = identityKey,
                        deliveryKey = ImmutableBytes(ByteArray(16)),
                        safetyNumberHash = null,
                        trustState = ContactTrustState.TOFU,
                    ),
                )
                assertEquals(
                    ContactSessionCommitResult.Committed,
                    db.contactStore.commitSessionSetup(
                        contactId = contactId,
                        session =
                            SignalSessionStorage(
                                contactId,
                                ImmutableBytes(byteArrayOf(11, 12)),
                                ImmutableBytes(byteArrayOf(13)),
                                1,
                                2_000L,
                            ),
                        identityKey = identityKey,
                        conversation =
                            Conversation(
                                id = ConversationId("deleted-conversation"),
                                contactId = contactId,
                                lastMessageId = null,
                                lastMessageAtMillis = null,
                                unreadCount = 0,
                                pinned = false,
                                mutedUntilMillis = null,
                            ),
                    ),
                )
                db.sessionStore.putSession(
                    SignalSessionStorage(
                        contactId,
                        ImmutableBytes(byteArrayOf(11, 12)),
                        ImmutableBytes(byteArrayOf(13)),
                        1,
                        2_000L,
                        sessionRevision = 7,
                    ),
                )

                assertEquals(ContactStoreMutationResult.Updated, db.contactStore.deleteContact(contactId))
                assertNull(db.contactStore.getSecurityByMailboxId(mailboxId))
                assertNull(db.sessionStore.getSession(contactId))
                assertNull(db.conversationStore.observeConversation(ConversationId("deleted-conversation")).first())

                val pending = db.messageRequestStore.pendingSessions().single()
                assertEquals(mailboxId, pending.senderMailboxId)
                assertEquals(identityKey, pending.verifiedIdentityKey)
                assertEquals(ImmutableBytes(byteArrayOf(11, 12)), pending.recordBlob)
                assertEquals(ImmutableBytes(byteArrayOf(13)), pending.recordIv)
                assertEquals(7L, pending.expectedSessionRevision)
                assertEquals(clock.currentMillis + MESSAGE_REQUEST_RETENTION_MILLIS, pending.expiresAtMillis)

                val request =
                    MessageRequestStorage(
                        requestId = "request-after-delete",
                        senderMailboxId = mailboxId,
                        serverSeq = 1L,
                        serverTsMillis = clock.currentMillis,
                        envelope = ImmutableBytes(byteArrayOf(21)),
                        plaintextPayload = ImmutableBytes(byteArrayOf(22)),
                        messageId = "message-after-delete",
                        kind = MessageKind.Text.ordinal,
                        sentAtMillis = clock.currentMillis,
                        replyToId = null,
                        body = "New message",
                        displayName = "Alice",
                        deliveryKey = ImmutableBytes(ByteArray(16)),
                        deliveryKeyGeneration = 1L,
                        receivedAtMillis = clock.currentMillis,
                        expiresAtMillis = clock.currentMillis + MESSAGE_REQUEST_RETENTION_MILLIS,
                    )
                val inbound =
                    db.inboundStore.commitPendingSenderInbound(
                        PendingSenderInboundCommit(
                            serverSeq = 1L,
                            serverTsMillis = clock.currentMillis,
                            senderMailboxId = mailboxId,
                            session =
                                pending.copy(
                                    recordBlob = ImmutableBytes(byteArrayOf(31, 32)),
                                    updatedAtMillis = clock.currentMillis,
                                ),
                            request = request,
                            consumedOneTimePreKeyId = null,
                            consumedOneTimeKyberPreKeyId = null,
                            disposition = InboundDisposition.MessageRequest,
                            committedAtMillis = clock.currentMillis,
                        ),
                    )

                assertEquals(PendingSenderInboundResult.Committed(1L), inbound)
                val summary =
                    db.messageRequestStore
                        .observeRequests()
                        .first()
                        .single()
                assertEquals(mailboxId, summary.senderMailboxId.value)
                assertEquals("Alice", summary.displayName)
                assertEquals("New message", summary.preview)

                clock.currentMillis = pending.expiresAtMillis
                assertTrue(db.messageRequestStore.pendingSessions().isEmpty())
                assertNull(db.messageRequestStore.pendingSession(mailboxId))
            } finally {
                db.close()
            }
        }

    @Test
    fun deletingBlockedOrChangedContactDoesNotRetainSession() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)), MutableClock(5_000L))
            try {
                establishContactSession(db, "blocked-contact", "mbx_blocked", "Blocked")
                establishContactSession(db, "changed-contact", "mbx_changed", "Changed")
                assertEquals(
                    ContactStoreMutationResult.Updated,
                    db.contactStore.setBlocked(ContactId("blocked-contact"), true),
                )
                assertEquals(
                    ContactIdentityUpdateResult.Recorded,
                    db.contactStore.recordPendingIdentity(
                        ContactId("changed-contact"),
                        ImmutableBytes(byteArrayOf(99)),
                    ),
                )

                assertEquals(
                    ContactStoreMutationResult.Updated,
                    db.contactStore.deleteContact(ContactId("blocked-contact")),
                )
                assertEquals(
                    ContactStoreMutationResult.Updated,
                    db.contactStore.deleteContact(ContactId("changed-contact")),
                )

                assertTrue(db.messageRequestStore.pendingSessions().isEmpty())
            } finally {
                db.close()
            }
        }

    @Test
    fun blockedContactsQueryAndDisplayNameUpdateUsePersistedContactRows() =
        runBlocking {
            val database = openInMemory(ConstantPassphrase(ByteArray(32) { 1 }))
            val ordinaryContact =
                Contact(
                    id = ContactId("ordinary"),
                    mailboxId = MailboxId("mbx_ordinary"),
                    displayName = "Ordinary",
                    createdAtMillis = 1L,
                )
            val blockedContact =
                Contact(
                    id = ContactId("blocked"),
                    mailboxId = MailboxId("mbx_blocked"),
                    displayName = "Blocked",
                    createdAtMillis = 2L,
                    blocked = true,
                )
            try {
                database.contactStore.putContact(
                    ordinaryContact,
                    ContactKeyStorage("ordinary", ImmutableBytes(byteArrayOf(1)), ImmutableBytes(byteArrayOf(2)), null),
                )
                database.contactStore.putContact(
                    blockedContact,
                    ContactKeyStorage("blocked", ImmutableBytes(byteArrayOf(3)), ImmutableBytes(byteArrayOf(4)), null),
                )

                val blockedContacts = database.contactStore.observeBlockedContacts().first()

                assertEquals(listOf(ContactId("blocked")), blockedContacts.map(Contact::id))
                assertEquals(
                    ContactStoreMutationResult.Updated,
                    database.contactStore.updateDisplayName(ContactId("blocked"), "Renamed"),
                )
                assertEquals("Renamed", database.contactStore.getContact(ContactId("blocked"))?.displayName)
            } finally {
                database.close()
            }
        }

    @Test
    fun blockingFailsAndRemovesQueuedOutboxWithoutDeletingConversation() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val message =
                    Message(
                        id = MessageId("m-blocked"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "queued",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )
                db.messageStore.enqueue(ContactId("c1"), message)

                assertEquals(ContactStoreMutationResult.Updated, db.contactStore.setBlocked(ContactId("c1"), true))

                assertEquals(MessageStatus.Failed, db.messageStore.getMessage(message.id)?.status)
                assertTrue(db.outboxStore.dueItems(1000L).isEmpty())
                assertTrue(
                    db.contactStore
                        .observeContacts()
                        .first()
                        .single()
                        .blocked,
                )
                assertNotNull(db.conversationStore.observeConversation(ConversationId("conv1")).first())

                assertEquals(ContactStoreMutationResult.Updated, db.contactStore.setBlocked(ContactId("c1"), false))
                assertTrue(db.outboxStore.dueItems(1000L).isEmpty())
            } finally {
                db.close()
            }
        }

    @Test
    fun markingConversationReadClearsUnreadAndLocalInboundStatuses() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val roomDb = (db as ValenceDatabaseImpl).roomDatabase
                roomDb.messageDao().insertMessage(
                    MessageEntity(
                        messageId = "m-inbound-read",
                        conversationId = "conv1",
                        direction = MessageDirection.Inbound.ordinal,
                        status = MessageStatus.Delivered.ordinal,
                        kind = MessageKind.Text.ordinal,
                        body = "incoming",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = 1L,
                        serverTsMillis = 1000L,
                        receivedAtMillis = 1000L,
                        createdAtMillis = 1000L,
                    ),
                )
                roomDb.conversationDao().updateSummary("conv1", "m-inbound-read", 1000L, 1)
                roomDb.notificationOutboxDao().insert(
                    NotificationOutboxEntity(
                        messageId = "m-inbound-read",
                        queuedAtMillis = 1000L,
                    ),
                )

                assertTrue(db.messageStore.markConversationRead(ConversationId("conv1")))

                assertEquals(
                    0,
                    db.conversationStore
                        .observeConversation(ConversationId("conv1"))
                        .first()
                        ?.unreadCount,
                )
                assertEquals(MessageStatus.Read.ordinal, roomDb.messageDao().getMessage("m-inbound-read")?.status)
                assertTrue(
                    db.notificationStore
                        .observePending()
                        .first()
                        .isEmpty(),
                )
            } finally {
                db.close()
            }
        }

    @Test
    @Suppress("LongMethod")
    fun blockedInboundCommitAdvancesSessionConsumesPreKeysAndStoresNoMessage() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                db.contactStore.setBlocked(ContactId("c1"), true)
                db.keyStore.putOneTimePreKeys(
                    listOf(
                        OneTimePreKeyStorage(
                            preKeyId = 51,
                            publicKey = ImmutableBytes(byteArrayOf(1)),
                            wrappedPrivateKey = ImmutableBytes(byteArrayOf(2)),
                            wrapIv = ImmutableBytes(byteArrayOf(3)),
                            uploaded = true,
                        ),
                    ),
                )
                db.keyStore.putOneTimeKyberPreKeys(
                    listOf(
                        KyberPreKeyStorage(
                            preKeyId = 52,
                            publicKey = ImmutableBytes(byteArrayOf(4)),
                            wrappedPrivateKey = ImmutableBytes(byteArrayOf(5)),
                            wrapIv = ImmutableBytes(byteArrayOf(6)),
                            signature = ImmutableBytes(byteArrayOf(7)),
                            role = KyberPreKeyRole.OneTime,
                            uploaded = true,
                            createdAtMillis = 1000L,
                            retiredAtMillis = null,
                        ),
                    ),
                )
                val commit =
                    InboundMessageCommit(
                        serverSeq = 1L,
                        serverTsMillis = 1000L,
                        contactId = ContactId("c1"),
                        identityKey = ImmutableBytes(byteArrayOf(1)),
                        expectedSessionRevision = null,
                        session =
                            SignalSessionStorage(
                                contactId = ContactId("c1"),
                                recordBlob = ImmutableBytes(byteArrayOf(8, 8)),
                                recordIv = ImmutableBytes(byteArrayOf(9, 9)),
                                recordVersion = 1,
                                updatedAtMillis = 1000L,
                            ),
                        message = null,
                        disposition = InboundDisposition.Blocked,
                        consumedOneTimePreKeyId = 51,
                        consumedOneTimeKyberPreKeyId = 52,
                        committedAtMillis = 1000L,
                    )

                val result = db.messageStore.commitInbound(commit)

                assertEquals(
                    InboundCommitResult.Committed(InboundDisposition.Blocked, 1L),
                    result,
                )
                assertNotNull(db.sessionStore.getSession(ContactId("c1")))
                assertNull(db.keyStore.getOneTimePreKey(51))
                assertNull(db.keyStore.getKyberPreKey(52))
                assertTrue(
                    db.messageStore
                        .observeMessages(ConversationId("conv1"))
                        .first()
                        .isEmpty(),
                )
                assertEquals(
                    0,
                    db.conversationStore
                        .observeConversation(ConversationId("conv1"))
                        .first()
                        ?.unreadCount,
                )
                assertTrue(db.inboundStore.isSettled(1L))
            } finally {
                db.close()
            }
        }

    @Test
    fun blockedIdentityChangeSettlesWithoutChangingTrustOrQuarantining() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                db.contactStore.setBlocked(ContactId("c1"), true)

                val result =
                    db.inboundStore.recordBlockedDisposition(
                        contactId = ContactId("c1"),
                        serverSeq = 1L,
                        createdAtMillis = 1000L,
                    )

                assertEquals(InboundDispositionResult.Settled(1L), result)
                assertEquals(ContactTrustState.PENDING_TOFU, db.contactStore.getContact(ContactId("c1"))?.trustState)
                assertTrue(db.inboundStore.isSettled(1L))
                assertEquals(0, db.inboundStore.observeUnknownSenderCount().first())
            } finally {
                db.close()
            }
        }

    @Test
    fun deletingConversationPreservesContactWhileClearingItsHistory() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                setupContactAndConversation(db)
                val message =
                    Message(
                        id = MessageId("m-delete-chat"),
                        conversationId = ConversationId("conv1"),
                        direction = MessageDirection.Outbound,
                        status = MessageStatus.Pending,
                        kind = MessageKind.Text,
                        body = "history",
                        replyToId = null,
                        sentAtMillis = 1000L,
                        serverSeq = null,
                        serverTsMillis = null,
                        receivedAtMillis = null,
                        createdAtMillis = 1000L,
                    )
                db.messageStore.enqueue(ContactId("c1"), message)

                assertEquals(
                    ConversationStoreMutationResult.Updated,
                    db.conversationStore.deleteConversation(ConversationId("conv1")),
                )

                assertNotNull(db.contactStore.getContact(ContactId("c1")))
                assertNull(db.conversationStore.observeConversation(ConversationId("conv1")).first())
                assertNull(db.messageStore.getMessage(message.id))
                assertTrue(db.outboxStore.dueItems(1000L).isEmpty())
            } finally {
                db.close()
            }
        }

    @Test
    fun unknownSenderRequestCountExcludesIdentityChangedQuarantine() =
        runBlocking {
            val db = openInMemory(ConstantPassphrase(byteArrayOf(1, 2, 3)))
            try {
                val count = db.inboundStore.observeUnknownSenderCount()
                val retentionMillis = 30L * 24 * 60 * 60 * 1000

                assertEquals(0, count.first())
                assertEquals(
                    QuarantineResult.Stored(1L),
                    db.inboundStore.quarantine(
                        QuarantinedInboundStorage(
                            serverSeq = 1,
                            senderMailboxId = "unknown-sender",
                            serverTsMillis = 1000L,
                            envelope = ImmutableBytes(byteArrayOf(1)),
                            reason = QuarantineReason.UnknownSender,
                            expiresAtMillis = 1000L + retentionMillis,
                        ),
                        createdAtMillis = 1000L,
                    ),
                )
                assertEquals(1, count.first())
                assertEquals(
                    QuarantineResult.Stored(2L),
                    db.inboundStore.quarantine(
                        QuarantinedInboundStorage(
                            serverSeq = 2,
                            senderMailboxId = "changed-sender",
                            serverTsMillis = 2000L,
                            envelope = ImmutableBytes(byteArrayOf(2)),
                            reason = QuarantineReason.IdentityChanged,
                            expiresAtMillis = 2000L + retentionMillis,
                        ),
                        createdAtMillis = 2000L,
                    ),
                )

                assertEquals(1, count.first())
            } finally {
                db.close()
            }
        }
}
