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
class RoomV12ToV13MigrationTest {
    @get:Rule
    val helper =
        MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            RoomValenceDatabase::class.java,
            emptyList(),
            FrameworkSQLiteOpenHelperFactory(),
        )

    @Test
    fun migrationAddsDisabledInstantBackgroundDeliveryPreference() {
        helper.createDatabase(TEST_DATABASE, 12).apply {
            execSQL(
                """
                INSERT INTO user_preferences (
                    id, nickname, dynamic_color, accent_key, theme_mode,
                    app_lock_enabled, app_lock_timeout_minutes, notification_content_mode
                ) VALUES (1, NULL, 1, 'electric', 'system', 0, 0, 'hidden')
                """.trimIndent(),
            )
            close()
        }

        val database =
            helper.runMigrationsAndValidate(
                TEST_DATABASE,
                13,
                true,
                MIGRATION_12_13,
            )
        database.query("SELECT instant_background_delivery FROM user_preferences WHERE id = 1").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        database.close()
    }

    private companion object {
        const val TEST_DATABASE = "room-v12-to-v13-migration"
    }
}
