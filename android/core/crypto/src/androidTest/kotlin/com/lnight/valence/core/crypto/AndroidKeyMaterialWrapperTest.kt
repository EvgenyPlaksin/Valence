package com.lnight.valence.core.crypto

import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AndroidKeyMaterialWrapperTest {
    private val wrapper = AndroidKeyMaterialWrapper()

    @Test
    fun wrapsAndUnwrapsMaterialAndRejectsTampering() {
        val alias = "valence.test.${UUID.randomUUID()}"
        val plaintext = byteArrayOf(3, 17, 29, 41)
        try {
            val wrapped = wrapper.wrap(alias, plaintext)
            assertTrue(wrapped is CryptoResult.Success)
            val material = (wrapped as CryptoResult.Success).value
            assertEquals(12, material.iv.copyBytes().size)

            val unwrapped = wrapper.unwrap(material)
            assertTrue(unwrapped is CryptoResult.Success)
            assertArrayEquals(plaintext, (unwrapped as CryptoResult.Success).value)

            val alteredCiphertext = material.ciphertext.copyBytes().also { it[0] = (it[0].toInt() xor 1).toByte() }
            val tampered = wrapper.unwrap(material.copy(ciphertext = CryptoBytes(alteredCiphertext)))
            assertEquals(CryptoResult.Failure(CryptoFailure.CryptographicOperation), tampered)
        } finally {
            KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                deleteEntry(alias)
            }
        }
    }

    @Test
    fun reportsMissingKeystoreAlias() {
        val material =
            WrappedKeyMaterial("valence.test.missing", CryptoBytes(byteArrayOf(1)), CryptoBytes(ByteArray(12)))
        assertEquals(CryptoResult.Failure(CryptoFailure.MissingKeyAlias), wrapper.unwrap(material))
    }

    @Test
    fun persistsPassphraseInNoBackupStorageAndReturnsFreshArrays() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "passphrase-${UUID.randomUUID()}")
        assertTrue(directory.mkdirs())
        val isolatedContext =
            object : ContextWrapper(context) {
                override fun getNoBackupFilesDir(): File = directory
            }
        try {
            val first = AndroidPassphraseStorage(isolatedContext, wrapper).loadOrCreate()
            assertTrue(first is CryptoResult.Success)
            val firstBytes = (first as CryptoResult.Success).value
            assertEquals(32, firstBytes.size)

            val second = AndroidPassphraseStorage(isolatedContext, wrapper).loadOrCreate()
            assertTrue(second is CryptoResult.Success)
            val secondBytes = (second as CryptoResult.Success).value
            assertNotSame(firstBytes, secondBytes)
            assertArrayEquals(firstBytes, secondBytes)
            assertTrue(File(directory, "database-passphrase.bin").exists())

            firstBytes.fill(0)
            val third = AndroidPassphraseStorage(isolatedContext, wrapper).loadOrCreate()
            assertTrue(third is CryptoResult.Success)
            val thirdBytes = (third as CryptoResult.Success).value
            assertArrayEquals(secondBytes, thirdBytes)
            secondBytes.fill(0)
            thirdBytes.fill(0)
        } finally {
            directory.deleteRecursively()
        }
    }
}
