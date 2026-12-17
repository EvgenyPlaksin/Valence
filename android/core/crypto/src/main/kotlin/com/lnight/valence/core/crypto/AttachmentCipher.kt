package com.lnight.valence.core.crypto

import com.lnight.valence.core.common.DispatcherProvider
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

class AttachmentCipher
    @Inject
    constructor(
        private val dispatchers: DispatcherProvider,
    ) {
        suspend fun encrypt(
            inputStream: InputStream,
            ciphertextOutputStream: OutputStream,
        ): CryptoResult<AttachmentEncryptionMetadata> =
            withContext(dispatchers.io) {
                val key = randomBytes(KEY_SIZE_BYTES)
                val iv = randomBytes(IV_SIZE_BYTES)
                try {
                    encryptStream(inputStream, ciphertextOutputStream, key, iv)
                } finally {
                    key.fill(0)
                    iv.fill(0)
                }
            }

        suspend fun decrypt(
            cipherInputStream: InputStream,
            keyMaterial: String,
            expectedDigest: String,
            stagingDirectory: File,
            attachmentsDirectory: File,
        ): CryptoResult<File> =
            withContext(dispatchers.io) {
                val keyAndIv = decodeKeyMaterial(keyMaterial)
                val digest = decodeDigest(expectedDigest)
                if (keyAndIv == null) {
                    return@withContext CryptoResult.Failure(CryptoFailure.InvalidInput)
                }
                if (digest == null) {
                    keyAndIv.fill(0)
                    return@withContext CryptoResult.Failure(CryptoFailure.InvalidInput)
                }
                try {
                    decryptStream(cipherInputStream, keyAndIv, digest, stagingDirectory, attachmentsDirectory)
                } finally {
                    keyAndIv.fill(0)
                    digest.fill(0)
                }
            }

        @Suppress("NestedBlockDepth", "SwallowedException")
        private fun encryptStream(
            input: InputStream,
            output: OutputStream,
            key: ByteArray,
            iv: ByteArray,
        ): CryptoResult<AttachmentEncryptionMetadata> =
            try {
                val cipher = newCipher(Cipher.ENCRYPT_MODE, key, iv)
                val digest = MessageDigest.getInstance(SHA_256)
                var ciphertextBytes = 0L
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                try {
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) {
                            val encrypted = cipher.update(buffer, 0, read)
                            if (encrypted != null) {
                                ciphertextBytes += encrypted.size
                                if (ciphertextBytes > MAX_CIPHERTEXT_BYTES) {
                                    return CryptoResult.Failure(CryptoFailure.PayloadTooLarge)
                                }
                                digest.update(encrypted)
                                output.write(encrypted)
                            }
                        }
                    }
                } finally {
                    buffer.fill(0)
                }
                val finalBytes = cipher.doFinal()
                ciphertextBytes += finalBytes.size
                if (ciphertextBytes > MAX_CIPHERTEXT_BYTES) {
                    return CryptoResult.Failure(CryptoFailure.PayloadTooLarge)
                }
                digest.update(finalBytes)
                output.write(finalBytes)
                output.flush()
                val keyBundle =
                    ByteArray(key.size + iv.size).also { material ->
                        key.copyInto(material)
                        iv.copyInto(material, key.size)
                    }
                val result =
                    try {
                        CryptoResult.Success(
                            AttachmentEncryptionMetadata(
                                keyMaterial = encode(keyBundle),
                                digest = encode(digest.digest()),
                                ciphertextSizeBytes = ciphertextBytes,
                            ),
                        )
                    } finally {
                        keyBundle.fill(0)
                    }
                result
            } catch (failure: AEADBadTagException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            } catch (failure: GeneralSecurityException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            } catch (failure: IOException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }

        @Suppress("CyclomaticComplexMethod", "NestedBlockDepth", "ReturnCount", "SwallowedException")
        private fun decryptStream(
            input: InputStream,
            keyAndIv: ByteArray,
            expectedDigest: ByteArray,
            stagingDirectory: File,
            attachmentsDirectory: File,
        ): CryptoResult<File> {
            if (!stagingDirectory.mkdirs() && !stagingDirectory.isDirectory) {
                return CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
            if (!attachmentsDirectory.mkdirs() && !attachmentsDirectory.isDirectory) {
                return CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
            val ciphertextFile =
                try {
                    Files.createTempFile(stagingDirectory.toPath(), "ciphertext-", ".part").toFile()
                } catch (failure: IOException) {
                    return CryptoResult.Failure(CryptoFailure.StorageFailure)
                }
            val plaintextFile =
                try {
                    Files.createTempFile(stagingDirectory.toPath(), "plaintext-", ".part").toFile()
                } catch (failure: IOException) {
                    ciphertextFile.delete()
                    return CryptoResult.Failure(CryptoFailure.StorageFailure)
                }
            return try {
                val actualDigest =
                    ciphertextFile.outputStream().use { fileOutput ->
                        val digest = MessageDigest.getInstance(SHA_256)
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) {
                                total += read
                                if (total > MAX_CIPHERTEXT_BYTES) {
                                    return CryptoResult.Failure(CryptoFailure.PayloadTooLarge)
                                }
                                digest.update(buffer, 0, read)
                                fileOutput.write(buffer, 0, read)
                            }
                        }
                        digest.digest()
                    }
                if (!MessageDigest.isEqual(actualDigest, expectedDigest)) {
                    return CryptoResult.Failure(CryptoFailure.IntegrityCheckFailed)
                }
                decryptStagedFile(ciphertextFile, plaintextFile, keyAndIv, attachmentsDirectory)
            } catch (failure: IOException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            } catch (failure: GeneralSecurityException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            } finally {
                ciphertextFile.delete()
                plaintextFile.delete()
            }
        }

        @Suppress("NestedBlockDepth", "SwallowedException")
        private fun decryptStagedFile(
            ciphertextFile: File,
            plaintextFile: File,
            keyAndIv: ByteArray,
            attachmentsDirectory: File,
        ): CryptoResult<File> {
            val key = keyAndIv.copyOfRange(0, KEY_SIZE_BYTES)
            val iv = keyAndIv.copyOfRange(KEY_SIZE_BYTES, KEY_SIZE_BYTES + IV_SIZE_BYTES)
            return try {
                val cipher = newCipher(Cipher.DECRYPT_MODE, key, iv)
                ciphertextFile.inputStream().use { input ->
                    plaintextFile.outputStream().use { output ->
                        val buffer = ByteArray(STREAM_BUFFER_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) {
                                cipher.update(buffer, 0, read)?.let { plaintext -> writeAndClear(plaintext, output) }
                            }
                        }
                        writeAndClear(cipher.doFinal(), output)
                        output.flush()
                    }
                }
                val published =
                    attachmentsDirectory
                        .toPath()
                        .resolve("${UUID.randomUUID()}$ATTACHMENT_FILE_SUFFIX")
                Files.move(plaintextFile.toPath(), published, StandardCopyOption.ATOMIC_MOVE)
                CryptoResult.Success(published.toFile())
            } catch (failure: AEADBadTagException) {
                CryptoResult.Failure(CryptoFailure.IntegrityCheckFailed)
            } catch (failure: GeneralSecurityException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            } catch (failure: IOException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            } finally {
                key.fill(0)
                iv.fill(0)
            }
        }

        private fun newCipher(
            mode: Int,
            key: ByteArray,
            iv: ByteArray,
        ): Cipher =
            Cipher.getInstance(TRANSFORMATION).apply {
                init(mode, SecretKeySpec(key, AES_ALGORITHM), GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
            }

        @Suppress("ReturnCount")
        private fun decodeKeyMaterial(value: String): ByteArray? {
            val decoded = decodeCanonical(value) ?: return null
            if (decoded.size == KEY_SIZE_BYTES + IV_SIZE_BYTES) return decoded
            decoded.fill(0)
            return null
        }

        @Suppress("ReturnCount")
        private fun decodeDigest(value: String): ByteArray? {
            val decoded = decodeCanonical(value) ?: return null
            if (decoded.size == DIGEST_SIZE_BYTES) return decoded
            decoded.fill(0)
            return null
        }

        @Suppress("ReturnCount", "SwallowedException")
        private fun decodeCanonical(value: String): ByteArray? {
            if (value.contains('=')) return null
            val decoded =
                try {
                    Base64.getUrlDecoder().decode(value)
                } catch (failure: IllegalArgumentException) {
                    return null
                }
            if (encode(decoded) == value) return decoded
            decoded.fill(0)
            return null
        }

        private fun writeAndClear(
            bytes: ByteArray,
            output: OutputStream,
        ) {
            try {
                output.write(bytes)
            } finally {
                bytes.fill(0)
            }
        }

        private fun randomBytes(size: Int): ByteArray = ByteArray(size).also(secureRandom::nextBytes)

        private fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        private companion object {
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val AES_ALGORITHM = "AES"
            const val KEY_SIZE_BYTES = 32
            const val IV_SIZE_BYTES = 12
            const val GCM_TAG_SIZE_BITS = 128
            const val DIGEST_SIZE_BYTES = 32
            const val STREAM_BUFFER_BYTES = 8_192
            const val MAX_CIPHERTEXT_BYTES = 26_214_400L
            const val SHA_256 = "SHA-256"
            const val ATTACHMENT_FILE_SUFFIX = ".bin"
            val secureRandom = SecureRandom()
        }
    }

data class AttachmentEncryptionMetadata(
    val keyMaterial: String,
    val digest: String,
    val ciphertextSizeBytes: Long,
)
