package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoKeyAliases
import com.lnight.valence.core.crypto.CryptoResult.Failure
import com.lnight.valence.core.crypto.CryptoResult.Success
import com.lnight.valence.core.crypto.KeyMaterialWrapper
import com.lnight.valence.core.crypto.PublicPreKey
import com.lnight.valence.core.crypto.WrappedKeyMaterial
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.SignedPreKeyStorage
import javax.inject.Inject

internal class CryptoRecordStorageMapper
    @Inject
    constructor(
        private val wrapper: KeyMaterialWrapper,
    ) {
        fun wrap(value: CryptoBytes): WrappedKeyMaterial? {
            val plaintext = value.copyBytes()
            return try {
                when (val result = wrapper.wrap(CryptoKeyAliases.MASTER_WRAPPING_KEY, plaintext)) {
                    is Failure -> null
                    is Success -> result.value
                }
            } finally {
                plaintext.fill(0)
            }
        }

        fun toSignedPreKeyStorage(
            id: Int,
            publicKey: CryptoBytes,
            signature: CryptoBytes?,
            serializedRecord: CryptoBytes?,
            createdAtMillis: Long,
        ): SignedPreKeyStorage? =
            signature?.let { signed ->
                serializedRecord?.let { record ->
                    wrap(record)?.let { wrapped ->
                        SignedPreKeyStorage(
                            preKeyId = id,
                            publicKey = ImmutableBytes(publicKey.copyBytes()),
                            wrappedPrivateKey = ImmutableBytes(wrapped.ciphertext.copyBytes()),
                            wrapIv = ImmutableBytes(wrapped.iv.copyBytes()),
                            signature = ImmutableBytes(signed.copyBytes()),
                            createdAtMillis = createdAtMillis,
                            retiredAtMillis = null,
                        )
                    }
                }
            }

        fun toKyberPreKeyStorage(
            key: PublicPreKey,
            role: KyberPreKeyRole,
            serializedRecord: CryptoBytes?,
            createdAtMillis: Long,
        ): KyberPreKeyStorage? =
            key.signature?.let { signature ->
                serializedRecord?.let { record ->
                    wrap(record)?.let { wrapped ->
                        KyberPreKeyStorage(
                            preKeyId = key.id,
                            publicKey = ImmutableBytes(key.publicKey.copyBytes()),
                            wrappedPrivateKey = ImmutableBytes(wrapped.ciphertext.copyBytes()),
                            wrapIv = ImmutableBytes(wrapped.iv.copyBytes()),
                            signature = ImmutableBytes(signature.copyBytes()),
                            role = role,
                            uploaded = false,
                            createdAtMillis = createdAtMillis,
                            retiredAtMillis = null,
                        )
                    }
                }
            }

        fun toOneTimePreKeyStorage(
            key: PublicPreKey,
            serializedRecord: CryptoBytes?,
        ): OneTimePreKeyStorage? =
            serializedRecord?.let { record ->
                wrap(record)?.let { wrapped ->
                    OneTimePreKeyStorage(
                        preKeyId = key.id,
                        publicKey = ImmutableBytes(key.publicKey.copyBytes()),
                        wrappedPrivateKey = ImmutableBytes(wrapped.ciphertext.copyBytes()),
                        wrapIv = ImmutableBytes(wrapped.iv.copyBytes()),
                        uploaded = false,
                    )
                }
            }
    }
