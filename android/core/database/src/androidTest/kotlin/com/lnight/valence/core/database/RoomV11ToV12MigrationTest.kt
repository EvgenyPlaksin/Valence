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
class RoomV11ToV12MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            RoomValenceDatabase::class.java,
            emptyList(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    @Test
    fun migrationAddsHiddenContentPreferenceAndEmptyNotificationOutbox() {
        helper.createDatabase(TEST_DATABASE, 11).apply {
            execSQL(
                """
                INSERT INTO user_preferences (
                    id, nickname, dynamic_color, accent_key, theme_mode,
                    app_lock_enabled, app_lock_timeout_minutes
                ) VALUES (1, NULL, 1, 'electric', 'system', 0, 0)
                """.trimIndent(),
            )
            close()
        }

        val database =
            helper.runMigrationsAndValidate(
                TEST_DATABASE,
                12,
                true,
                MIGRATION_11_12,
            )
        database.query("SELECT notification_content_mode FROM user_preferences WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals("hidden", it.getString(0))
        }
        database.query("SELECT COUNT(*) FROM notification_outbox").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        database.close()
    }

    private companion object {
        const val TEST_DATABASE = "room-v11-to-v12-migration"
    }
}
