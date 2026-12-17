package com.lnight.valence.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomV13ToV14MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            RoomValenceDatabase::class.java,
            emptyList(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    @Test
    fun migrationCreatesAttachmentTableAndIndexes() {
        helper.createDatabase(TEST_DATABASE, 13).close()

        val database =
            helper.runMigrationsAndValidate(
                TEST_DATABASE,
                14,
                true,
                MIGRATION_13_14,
            )
        database.query("PRAGMA table_info(message_attachment)").use { cursor ->
            val columns = mutableMapOf<String, Pair<String, Int>>()
            while (cursor.moveToNext()) {
                columns[cursor.getString(1)] = cursor.getString(2) to cursor.getInt(3)
            }
            assertEquals("TEXT" to 1, columns["message_id"])
            assertEquals("BLOB" to 1, columns["encryption_key"])
            assertEquals("BLOB" to 0, columns["waveform"])
            assertEquals("INTEGER" to 1, columns["transfer_state"])
        }
        database.query("PRAGMA index_list(message_attachment)").use { cursor ->
            val indexes =
                buildSet {
                    while (cursor.moveToNext()) add(cursor.getString(1))
                }
            assertTrue("index_message_attachment_message_id" in indexes)
            assertTrue("index_message_attachment_blob_id" in indexes)
        }
        database.close()
    }

    private companion object {
        const val TEST_DATABASE = "room-v13-to-v14-migration"
    }
}
