package com.lnight.valence.core.database

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class DatabaseMigrationsTest {
    @Test
    fun `version one migration creates a constrained singleton registration id table`() {
        val statements = mutableListOf<String>()
        val database =
            Proxy
                .newProxyInstance(
                    SupportSQLiteDatabase::class.java.classLoader,
                    arrayOf(SupportSQLiteDatabase::class.java),
                ) { _, method, arguments ->
                    if (method.name == "execSQL") {
                        statements += arguments?.get(0) as String
                    }
                    null
                } as SupportSQLiteDatabase

        MIGRATION_1_2.migrate(database)

        assertEquals(1, statements.size)
        assertTrue(statements.single().contains("CHECK (id = 1)"))
    }

    @Test
    fun `version seven migration creates singleton preferences with requested defaults`() {
        val statements = mutableListOf<String>()
        val database =
            Proxy
                .newProxyInstance(
                    SupportSQLiteDatabase::class.java.classLoader,
                    arrayOf(SupportSQLiteDatabase::class.java),
                ) { _, method, arguments ->
                    if (method.name == "execSQL") {
                        statements += arguments?.get(0) as String
                    }
                    null
                } as SupportSQLiteDatabase

        MIGRATION_6_7.migrate(database)

        assertEquals(2, statements.size)
        assertTrue(statements[0].contains("CHECK (id = 1)"))
        assertTrue(statements[0].contains("DEFAULT 1"))
        assertTrue(statements[0].contains("DEFAULT 'electric'"))
        assertTrue(statements[0].contains("DEFAULT 'system'"))
        assertTrue(statements[1].contains("VALUES (1, NULL, 1, 'electric', 'system', 0, 0)"))
    }

    @Test
    fun `version nine migration adds a nonfavorite default to contacts`() {
        val statements = mutableListOf<String>()
        val database =
            Proxy
                .newProxyInstance(
                    SupportSQLiteDatabase::class.java.classLoader,
                    arrayOf(SupportSQLiteDatabase::class.java),
                ) { _, method, arguments ->
                    if (method.name == "execSQL") {
                        statements += arguments?.get(0) as String
                    }
                    null
                } as SupportSQLiteDatabase

        MIGRATION_8_9.migrate(database)

        assertEquals(1, statements.size)
        assertTrue(statements.single().contains("favorite INTEGER NOT NULL DEFAULT 0"))
    }
}
