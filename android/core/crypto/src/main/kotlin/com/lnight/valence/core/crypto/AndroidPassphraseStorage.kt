package com.lnight.valence.core.crypto

import android.content.Context
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.inject.Inject

@Suppress("ReturnCount", "SwallowedException")
internal class AndroidPassphraseStorage
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val wrapper: KeyMaterialWrapper,
    ) : PassphraseStorage {
        private val file = AtomicFile(File(context.noBackupFilesDir, FILE_NAME))

        override fun loadOrCreate(): CryptoResult<ByteArray> {
            if (file.baseFile.exists()) return readStoredPassphrase()
            val passphrase = ByteArray(PASSPHRASE_SIZE).also(SecureRandom()::nextBytes)
            return try {
                when (val wrapped = wrapper.wrap(KEY_ALIAS, passphrase)) {
                    is CryptoResult.Failure -> {
                        wrapped
                    }

                    is CryptoResult.Success -> {
                        val encoded = encode(wrapped.value)
                        val output = file.startWrite()
                        try {
                            output.write(encoded)
                            file.finishWrite(output)
                        } catch (failure: IOException) {
                            file.failWrite(output)
                            return CryptoResult.Failure(CryptoFailure.StorageFailure)
                        }
                        when (val stored = readStoredPassphrase()) {
                            is CryptoResult.Success -> CryptoResult.Success(stored.value)
                            is CryptoResult.Failure -> stored
                        }
                    }
                }
            } catch (failure: IOException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            } finally {
                passphrase.fill(0)
            }
        }

        private fun readStoredPassphrase(): CryptoResult<ByteArray> =
            try {
                val encoded = file.openRead().use { it.readBytes() }
                val material = decode(encoded) ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
                wrapper.unwrap(material)
            } catch (failure: FileNotFoundException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            } catch (failure: IOException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }

        private fun encode(material: WrappedKeyMaterial): ByteArray {
            val iv = material.iv.copyBytes()
            val ciphertext = material.ciphertext.copyBytes()
            return ByteBuffer
                .allocate(HEADER_SIZE + iv.size + ciphertext.size)
                .put(FILE_VERSION)
                .put(iv.size.toByte())
                .put(iv)
                .put(ciphertext)
                .array()
        }

        private fun decode(encoded: ByteArray): WrappedKeyMaterial? {
            if (encoded.size <= HEADER_SIZE || encoded[0] != FILE_VERSION) return null
            val ivSize = encoded[1].toInt() and 0xff
            if (ivSize != GCM_IV_SIZE || encoded.size <= HEADER_SIZE + ivSize) return null
            val buffer = ByteBuffer.wrap(encoded)
            buffer.position(HEADER_SIZE)
            val iv = ByteArray(ivSize).also(buffer::get)
            val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)
            return WrappedKeyMaterial(KEY_ALIAS, CryptoBytes(ciphertext), CryptoBytes(iv))
        }

        private companion object {
            const val FILE_NAME = "database-passphrase.bin"
            const val KEY_ALIAS = "valence.database.passphrase"
            const val PASSPHRASE_SIZE = 32
            const val GCM_IV_SIZE = 12
            const val HEADER_SIZE = 2
            const val FILE_VERSION: Byte = 1
        }
    }
