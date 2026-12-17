package com.lnight.valence.core.crypto

import com.lnight.valence.core.common.DispatcherProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import kotlin.coroutines.CoroutineContext

class AttachmentCipherTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val cipher = AttachmentCipher(testDispatchers)

    @Test
    fun `encrypts and decrypts large content through bounded streams`() =
        runBlocking {
            val plaintext = ByteArray(512 * 1_024) { (it % 251).toByte() }
            val encryptedBytes = ByteArrayOutputStream()

            val encryption =
                cipher.encrypt(ByteArrayInputStream(plaintext), encryptedBytes) as
                    CryptoResult.Success<AttachmentEncryptionMetadata>
            val directories = createDirectories()
            val decryption =
                cipher.decrypt(
                    ByteArrayInputStream(encryptedBytes.toByteArray()),
                    encryption.value.keyMaterial,
                    encryption.value.digest,
                    directories.first,
                    directories.second,
                ) as CryptoResult.Success<java.io.File>

            assertEquals(plaintext.size.toLong() + GCM_TAG_SIZE_BYTES, encryption.value.ciphertextSizeBytes)
            assertArrayEquals(plaintext, decryption.value.readBytes())
            assertTrue(directories.first.listFiles().isNullOrEmpty())
        }

    @Test
    fun `rejects ciphertext digest mismatch before publishing plaintext`() =
        runBlocking {
            val encrypted = encrypt("private attachment".encodeToByteArray())
            val corruptedDigest =
                encrypted.metadata.digest
                    .replaceFirstChar { if (it == 'A') 'B' else 'A' }
            val directories = createDirectories()

            val result =
                cipher.decrypt(
                    ByteArrayInputStream(encrypted.bytes),
                    encrypted.metadata.keyMaterial,
                    corruptedDigest,
                    directories.first,
                    directories.second,
                )

            assertEquals(CryptoResult.Failure(CryptoFailure.IntegrityCheckFailed), result)
            assertTrue(directories.second.listFiles().isNullOrEmpty())
            assertTrue(directories.first.listFiles().isNullOrEmpty())
        }

    @Test
    fun `deletes temporary plaintext when GCM authentication fails`() =
        runBlocking {
            val encrypted = encrypt("private attachment".encodeToByteArray())
            encrypted.bytes[encrypted.bytes.lastIndex] = (encrypted.bytes.last().toInt() xor 1).toByte()
            val digest =
                Base64.getUrlEncoder().withoutPadding().encodeToString(
                    java.security.MessageDigest
                        .getInstance("SHA-256")
                        .digest(encrypted.bytes),
                )
            val directories = createDirectories()

            val result =
                cipher.decrypt(
                    ByteArrayInputStream(encrypted.bytes),
                    encrypted.metadata.keyMaterial,
                    digest,
                    directories.first,
                    directories.second,
                )

            assertEquals(CryptoResult.Failure(CryptoFailure.IntegrityCheckFailed), result)
            assertTrue(directories.second.listFiles().isNullOrEmpty())
            assertTrue(directories.first.listFiles().isNullOrEmpty())
        }

    private suspend fun encrypt(plaintext: ByteArray): EncryptedFixture {
        val output = ByteArrayOutputStream()
        val metadata =
            cipher.encrypt(
                ByteArrayInputStream(plaintext),
                output,
            ) as CryptoResult.Success<AttachmentEncryptionMetadata>
        return EncryptedFixture(output.toByteArray(), metadata.value)
    }

    private fun createDirectories(): Pair<java.io.File, java.io.File> {
        val staging = temporaryFolder.newFolder("staging-${System.nanoTime()}")
        val attachments = temporaryFolder.newFolder("attachments-${System.nanoTime()}")
        return staging to attachments
    }

    private data class EncryptedFixture(
        val bytes: ByteArray,
        val metadata: AttachmentEncryptionMetadata,
    )

    private companion object {
        const val GCM_TAG_SIZE_BYTES = 16
        val testDispatchers =
            object : DispatcherProvider {
                override val main: CoroutineContext = Dispatchers.Unconfined
                override val io: CoroutineContext = Dispatchers.Unconfined
                override val default: CoroutineContext = Dispatchers.Unconfined
            }
    }
}
