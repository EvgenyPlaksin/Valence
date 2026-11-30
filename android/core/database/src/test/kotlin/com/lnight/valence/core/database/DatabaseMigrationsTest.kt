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
}
