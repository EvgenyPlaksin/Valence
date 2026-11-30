package com.lnight.valence.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

@Suppress("ReturnCount", "SwallowedException")
internal class AndroidKeyMaterialWrapper
    @Inject
    constructor() : KeyMaterialWrapper {
        override fun wrap(
            alias: String,
            plaintext: ByteArray,
        ): CryptoResult<WrappedKeyMaterial> {
            if (alias.isBlank() || plaintext.isEmpty()) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            return try {
                val key = getOrCreateKey(alias) ?: return CryptoResult.Failure(CryptoFailure.CryptographicOperation)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val input = plaintext.copyOf()
                val encrypted =
                    try {
                        cipher.doFinal(input)
                    } finally {
                        input.fill(0)
                    }
                val iv = cipher.iv ?: return CryptoResult.Failure(CryptoFailure.CryptographicOperation)
                if (iv.size != GCM_IV_SIZE) return CryptoResult.Failure(CryptoFailure.CryptographicOperation)
                CryptoResult.Success(WrappedKeyMaterial(alias, CryptoBytes(encrypted), CryptoBytes(iv)))
            } catch (failure: GeneralSecurityException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            }
        }

        override fun unwrap(material: WrappedKeyMaterial): CryptoResult<ByteArray> {
            if (material.alias.isBlank()) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val keyStore = loadKeyStore() ?: return CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            if (!keyStore.containsAlias(material.alias)) {
                return CryptoResult.Failure(CryptoFailure.MissingKeyAlias)
            }
            val iv = material.iv.copyBytes()
            if (iv.size != GCM_IV_SIZE) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            return try {
                val key =
                    keyStore.getKey(material.alias, null) as? SecretKey
                        ?: return CryptoResult.Failure(CryptoFailure.MissingKeyAlias)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
                CryptoResult.Success(cipher.doFinal(material.ciphertext.copyBytes()))
            } catch (failure: GeneralSecurityException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            }
        }

        private fun getOrCreateKey(alias: String): SecretKey? {
            val keyStore = loadKeyStore() ?: return null
            if (keyStore.containsAlias(alias)) return keyStore.getKey(alias, null) as? SecretKey
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    return generateKey(alias, true)
                } catch (failure: StrongBoxUnavailableException) {
                    return generateKey(alias, false)
                } catch (failure: GeneralSecurityException) {
                    return null
                }
            }
            return try {
                generateKey(alias, false)
            } catch (failure: GeneralSecurityException) {
                null
            }
        }

        private fun generateKey(
            alias: String,
            strongBox: Boolean,
        ): SecretKey {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec =
                KeyGenParameterSpec
                    .Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .setUserAuthenticationRequired(false)
                    .apply {
                        if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            setIsStrongBoxBacked(true)
                        }
                    }.build()
            generator.init(spec)
            return generator.generateKey()
        }

        private fun loadKeyStore(): KeyStore? =
            try {
                KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            } catch (failure: GeneralSecurityException) {
                null
            } catch (failure: java.io.IOException) {
                null
            }

        private companion object {
            const val ANDROID_KEYSTORE = "AndroidKeyStore"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val KEY_SIZE_BITS = 256
            const val GCM_TAG_SIZE_BITS = 128
            const val GCM_IV_SIZE = 12
        }
    }
