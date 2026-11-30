package com.lnight.valence.core.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CryptoBytesTest {
    @Test
    fun `equality compares contents without exposing bytes in string form`() {
        val value = CryptoBytes(byteArrayOf(1, 2, 3))

        assertEquals(CryptoBytes(byteArrayOf(1, 2, 3)), value)
        assertNotEquals(CryptoBytes(byteArrayOf(1, 2, 4)), value)
        assertEquals("CryptoBytes(size=3)", value.toString())
    }
}
