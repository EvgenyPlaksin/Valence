package com.lnight.valence.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomV10ToV11MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            RoomValenceDatabase::class.java,
            emptyList(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    @Test
    fun migrationMakesContactDeliveryKeyNullableAndCreatesRequestTablesAndIndexes() {
        helper.createDatabase(TEST_DATABASE, 10).close()
        val database =
            helper.runMigrationsAndValidate(
                TEST_DATABASE,
                11,
                true,
                MIGRATION_10_11,
            )
        val contactColumns = database.query("PRAGMA table_info(contact)")
        var deliveryKeyNotNull: Int? = null
        while (contactColumns.moveToNext()) {
            if (contactColumns.getString(1) == "delivery_key") {
                deliveryKeyNotNull = contactColumns.getInt(3)
            }
        }
        contactColumns.close()
        assertEquals(0, deliveryKeyNotNull)
        assertTableExists(database, "message_request")
        assertTableExists(database, "pending_sender_session")
        assertIndexExists(database, "index_message_request_sender_mailbox_id_received_at")
        assertIndexExists(database, "index_message_request_expires_at")
        assertIndexExists(database, "index_pending_sender_session_expires_at")
        database.close()
    }

    private fun assertTableExists(
        database: androidx.sqlite.db.SupportSQLiteDatabase,
        tableName: String,
    ) {
        database.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = '$tableName'").use {
            assertNotNull(it)
            assertEquals(true, it.moveToFirst())
        }
    }

    private fun assertIndexExists(
        database: androidx.sqlite.db.SupportSQLiteDatabase,
        indexName: String,
    ) {
        database.query("SELECT name FROM sqlite_master WHERE type = 'index' AND name = '$indexName'").use {
            assertEquals(true, it.moveToFirst())
        }
    }

    private companion object {
        const val TEST_DATABASE = "room-v10-to-v11-migration"
    }
}
