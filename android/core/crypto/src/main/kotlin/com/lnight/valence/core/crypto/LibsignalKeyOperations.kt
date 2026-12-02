package com.lnight.valence.core.crypto

import com.lnight.valence.core.model.MailboxId
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.protocol.InvalidKeyException
import org.signal.libsignal.protocol.InvalidMessageException
import org.signal.libsignal.protocol.NoSessionException
import org.signal.libsignal.protocol.SessionBuilder
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.UntrustedIdentityException
import org.signal.libsignal.protocol.ecc.ECKeyPair
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.kem.KEMKeyPair
import org.signal.libsignal.protocol.kem.KEMKeyType
import org.signal.libsignal.protocol.kem.KEMPublicKey
import org.signal.libsignal.protocol.message.PreKeySignalMessage
import org.signal.libsignal.protocol.message.SignalMessage
import org.signal.libsignal.protocol.state.KyberPreKeyRecord
import org.signal.libsignal.protocol.state.PreKeyBundle
import org.signal.libsignal.protocol.state.PreKeyRecord
import org.signal.libsignal.protocol.state.SignedPreKeyRecord
import org.signal.libsignal.protocol.util.KeyHelper
import java.time.Instant
import javax.inject.Inject
import org.signal.libsignal.protocol.SessionCipher as SignalSessionCipher

@Suppress("SwallowedException")
internal class LibsignalKeyStore
    @Inject
    constructor() : KeyStore {
        override fun createIdentityKeyPair(stateStore: SignalStateStore): CryptoResult<CryptoBytes> =
            try {
                val keyPair =
                    stateStore.getIdentityKeyPair()?.copyBytes()?.let(::IdentityKeyPair)
                        ?: IdentityKeyPair.generate().also { generated ->
                            stateStore.putIdentityKeyPair(CryptoBytes(generated.serialize()))
                            stateStore.putRegistrationId(KeyHelper.generateRegistrationId(false))
                        }
                CryptoResult.Success(CryptoBytes(keyPair.publicKey.serialize()))
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }

        override fun identityPublicKey(stateStore: SignalStateStore): CryptoResult<CryptoBytes> =
            stateStore
                .getIdentityKeyPair()
                ?.copyBytes()
                ?.let { serialized ->
                    try {
                        CryptoResult.Success(CryptoBytes(IdentityKeyPair(serialized).publicKey.serialize()))
                    } catch (failure: InvalidKeyException) {
                        CryptoResult.Failure(CryptoFailure.InvalidKey)
                    }
                } ?: CryptoResult.Failure(CryptoFailure.MissingState)
    }

@Suppress("ReturnCount", "SwallowedException")
internal class LibsignalIdentitySigner
    @Inject
    constructor() : IdentitySigner {
        override fun sign(
            payload: ByteArray,
            stateStore: SignalStateStore,
        ): CryptoResult<ByteArray> {
            if (payload.isEmpty()) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val serialized =
                stateStore.getIdentityKeyPair()?.copyBytes()
                    ?: return CryptoResult.Failure(CryptoFailure.MissingState)
            return try {
                val keyPair = IdentityKeyPair(serialized)
                CryptoResult.Success(keyPair.privateKey.calculateSignature(payload.copyOf()))
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } finally {
                serialized.fill(0)
            }
        }
    }

@Suppress("ReturnCount", "SwallowedException")
internal class LibsignalPreKeyProvider
    @Inject
    constructor() : PreKeyProvider {
        override fun createOneTimePreKeys(
            stateStore: SignalStateStore,
            ids: List<Int>,
        ): CryptoResult<List<PublicPreKey>> =
            if (ids.any { it <= 0 } || ids.size != ids.toSet().size) {
                CryptoResult.Failure(CryptoFailure.InvalidInput)
            } else {
                try {
                    val identityPair =
                        ensureIdentityPair(stateStore)
                            ?: return CryptoResult.Failure(CryptoFailure.MissingState)
                    CryptoResult.Success(
                        ids.map { id ->
                            val record = PreKeyRecord(id, ECKeyPair.generate())
                            stateStore.putPreKey(id, CryptoBytes(record.serialize()))
                            PublicPreKey(id, CryptoBytes(record.keyPair.publicKey.serialize()), null)
                        },
                    )
                } catch (failure: InvalidKeyException) {
                    CryptoResult.Failure(CryptoFailure.InvalidKey)
                } catch (failure: IllegalStateException) {
                    CryptoResult.Failure(CryptoFailure.StorageFailure)
                }
            }

        override fun createOneTimeKyberPreKeys(
            stateStore: SignalStateStore,
            ids: List<Int>,
            createdAtMillis: Long,
        ): CryptoResult<List<PublicPreKey>> =
            if (ids.any { it <= 0 } || ids.size != ids.toSet().size || createdAtMillis <= 0) {
                CryptoResult.Failure(CryptoFailure.InvalidInput)
            } else {
                try {
                    val identityPair =
                        ensureIdentityPair(stateStore)
                            ?: return CryptoResult.Failure(CryptoFailure.MissingState)
                    CryptoResult.Success(ids.map { createKyberPreKey(stateStore, it, createdAtMillis, identityPair) })
                } catch (failure: InvalidKeyException) {
                    CryptoResult.Failure(CryptoFailure.InvalidKey)
                } catch (failure: IllegalStateException) {
                    CryptoResult.Failure(CryptoFailure.StorageFailure)
                }
            }

        override fun createSignedKeyPair(
            stateStore: SignalStateStore,
            signedPreKeyId: Int,
            lastResortKyberPreKeyId: Int,
            createdAtMillis: Long,
        ): CryptoResult<SignedKeyPairMaterial> {
            if (signedPreKeyId <= 0 || lastResortKyberPreKeyId <= 0 || createdAtMillis <= 0) {
                return CryptoResult.Failure(CryptoFailure.InvalidInput)
            }
            return try {
                val identityPair =
                    ensureIdentityPair(stateStore)
                        ?: return CryptoResult.Failure(CryptoFailure.MissingState)
                CryptoResult.Success(
                    SignedKeyPairMaterial(
                        createSignedPreKey(stateStore, signedPreKeyId, createdAtMillis, identityPair),
                        createKyberPreKey(stateStore, lastResortKyberPreKeyId, createdAtMillis, identityPair),
                        createdAtMillis,
                    ),
                )
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
        }

        override fun createRegistrationMaterial(
            stateStore: SignalStateStore,
            signedPreKeyId: Int,
            lastResortKyberPreKeyId: Int,
            oneTimePreKeyIds: List<Int>,
            oneTimeKyberPreKeyIds: List<Int>,
            createdAtMillis: Long,
        ): CryptoResult<RegistrationKeyMaterial> {
            if (
                !validIds(
                    signedPreKeyId,
                    lastResortKyberPreKeyId,
                    oneTimePreKeyIds,
                    oneTimeKyberPreKeyIds,
                    createdAtMillis,
                )
            ) {
                return CryptoResult.Failure(CryptoFailure.InvalidInput)
            }
            return try {
                val identityPair = ensureIdentityPair(stateStore)
                if (identityPair == null) return CryptoResult.Failure(CryptoFailure.MissingState)
                val signedPreKey = createSignedPreKey(stateStore, signedPreKeyId, createdAtMillis, identityPair)
                val lastResortKyberPreKey =
                    createKyberPreKey(stateStore, lastResortKyberPreKeyId, createdAtMillis, identityPair)
                val oneTimePreKeys = createRegistrationOneTimePreKeys(stateStore, oneTimePreKeyIds)
                val oneTimeKyberPreKeys =
                    oneTimeKyberPreKeyIds.map { id ->
                        createKyberPreKey(stateStore, id, createdAtMillis, identityPair)
                    }
                CryptoResult.Success(
                    RegistrationKeyMaterial(
                        identityKey = CryptoBytes(identityPair.publicKey.serialize()),
                        registrationId =
                            stateStore.getRegistrationId()
                                ?: return CryptoResult.Failure(CryptoFailure.MissingState),
                        createdAtMillis = createdAtMillis,
                        signedPreKey = signedPreKey,
                        lastResortKyberPreKey = lastResortKyberPreKey,
                        oneTimePreKeys = oneTimePreKeys,
                        oneTimeKyberPreKeys = oneTimeKyberPreKeys,
                    ),
                )
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
        }

        private fun createSignedPreKey(
            stateStore: SignalStateStore,
            id: Int,
            createdAtMillis: Long,
            identityPair: IdentityKeyPair,
        ): PublicPreKey {
            val keyPair = ECKeyPair.generate()
            val signature = identityPair.privateKey.calculateSignature(keyPair.publicKey.serialize())
            val record = SignedPreKeyRecord(id, createdAtMillis, keyPair, signature)
            stateStore.putSignedPreKey(id, CryptoBytes(record.serialize()))
            return PublicPreKey(id, CryptoBytes(keyPair.publicKey.serialize()), CryptoBytes(signature))
        }

        private fun createKyberPreKey(
            stateStore: SignalStateStore,
            id: Int,
            createdAtMillis: Long,
            identityPair: IdentityKeyPair,
        ): PublicPreKey {
            val keyPair = KEMKeyPair.generate(KEMKeyType.KYBER_1024)
            val signature = identityPair.privateKey.calculateSignature(keyPair.publicKey.serialize())
            val record = KyberPreKeyRecord(id, createdAtMillis, keyPair, signature)
            stateStore.putKyberPreKey(id, CryptoBytes(record.serialize()))
            return PublicPreKey(id, CryptoBytes(keyPair.publicKey.serialize()), CryptoBytes(signature))
        }

        private fun createRegistrationOneTimePreKeys(
            stateStore: SignalStateStore,
            ids: List<Int>,
        ): List<PublicPreKey> =
            ids.map { id ->
                val record = PreKeyRecord(id, ECKeyPair.generate())
                stateStore.putPreKey(id, CryptoBytes(record.serialize()))
                PublicPreKey(id, CryptoBytes(record.keyPair.publicKey.serialize()), null)
            }

        private fun validIds(
            signedPreKeyId: Int,
            lastResortKyberPreKeyId: Int,
            oneTimePreKeyIds: List<Int>,
            oneTimeKyberPreKeyIds: List<Int>,
            createdAtMillis: Long,
        ): Boolean =
            signedPreKeyId > 0 &&
                lastResortKyberPreKeyId > 0 &&
                createdAtMillis > 0 &&
                oneTimePreKeyIds.all { it > 0 } &&
                oneTimeKyberPreKeyIds.all { it > 0 } &&
                oneTimePreKeyIds.size == oneTimePreKeyIds.toSet().size &&
                oneTimeKyberPreKeyIds.size == oneTimeKyberPreKeyIds.toSet().size &&
                lastResortKyberPreKeyId !in oneTimeKyberPreKeyIds

        private fun ensureIdentityPair(stateStore: SignalStateStore): IdentityKeyPair? {
            val existing = stateStore.getIdentityKeyPair()?.copyBytes()?.let(::IdentityKeyPair)
            if (existing != null) return existing
            val created = IdentityKeyPair.generate()
            stateStore.putIdentityKeyPair(CryptoBytes(created.serialize()))
            stateStore.putRegistrationId(KeyHelper.generateRegistrationId(false))
            return created
        }
    }

@Suppress("SwallowedException")
internal class LibsignalPreKeyBundleValidator
    @Inject
    constructor() : PreKeyBundleValidator {
        override fun validate(bundle: RemotePreKeyBundle): CryptoResult<Unit> {
            val signedSignature = bundle.signedPreKey.signature
            val kyberSignature = bundle.kyberPreKey.signature
            if (signedSignature == null || kyberSignature == null) {
                return CryptoResult.Failure(CryptoFailure.InvalidInput)
            }
            return try {
                val identity = IdentityKey(ECPublicKey(bundle.identityKey.copyBytes()))
                val validSigned =
                    identity.publicKey.verifySignature(
                        bundle.signedPreKey.publicKey.copyBytes(),
                        signedSignature.copyBytes(),
                    )
                val validKyber =
                    identity.publicKey.verifySignature(
                        bundle.kyberPreKey.publicKey.copyBytes(),
                        kyberSignature.copyBytes(),
                    )
                if (validSigned && validKyber) {
                    CryptoResult.Success(Unit)
                } else {
                    CryptoResult.Failure(CryptoFailure.InvalidSignature)
                }
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: IllegalArgumentException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            }
        }
    }

@Suppress("ReturnCount", "SwallowedException")
internal class LibsignalSessionCipher
    @Inject
    constructor(
        private val mailboxUuidMapper: MailboxUuidMapper,
    ) : SessionCipher {
        override fun processPreKeyBundle(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            bundle: RemotePreKeyBundle,
            nowMillis: Long,
        ): CryptoResult<Unit> {
            val localAddress = address(localMailboxId) ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val remoteAddress =
                address(remoteMailboxId, bundle.deviceId)
                    ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            if (bundle.signedPreKey.signature == null || bundle.kyberPreKey.signature == null) {
                return CryptoResult.Failure(CryptoFailure.InvalidInput)
            }
            return try {
                val store = LibsignalProtocolStoreAdapter(stateStore)
                val preKeyBundle =
                    bundle.toSignalBundle() ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
                SessionBuilder(store, remoteAddress, localAddress)
                    .process(preKeyBundle, Instant.ofEpochMilli(nowMillis))
                CryptoResult.Success(Unit)
            } catch (failure: UntrustedIdentityException) {
                CryptoResult.Failure(CryptoFailure.IdentityChanged)
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
        }

        override fun encrypt(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            plaintext: ByteArray,
            nowMillis: Long,
        ): CryptoResult<ByteArray> {
            if (plaintext.isEmpty()) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val localAddress = address(localMailboxId) ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val remoteAddress =
                address(remoteMailboxId) ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            return try {
                val signalCipher =
                    SignalSessionCipher(LibsignalProtocolStoreAdapter(stateStore), localAddress, remoteAddress)
                CryptoResult.Success(
                    signalCipher.encrypt(plaintext.copyOf(), Instant.ofEpochMilli(nowMillis)).serialize(),
                )
            } catch (failure: UntrustedIdentityException) {
                CryptoResult.Failure(CryptoFailure.IdentityChanged)
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: NoSessionException) {
                CryptoResult.Failure(CryptoFailure.MissingState)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
        }

        override fun decrypt(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            ciphertext: ByteArray,
            nowMillis: Long,
        ): CryptoResult<ByteArray> {
            if (ciphertext.isEmpty()) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val localAddress = address(localMailboxId) ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val remoteAddress =
                address(remoteMailboxId) ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            return try {
                val signalCipher =
                    SignalSessionCipher(LibsignalProtocolStoreAdapter(stateStore), localAddress, remoteAddress)
                val plaintext =
                    try {
                        signalCipher.decrypt(PreKeySignalMessage(ciphertext.copyOf()))
                    } catch (failure: InvalidMessageException) {
                        signalCipher.decrypt(SignalMessage(ciphertext.copyOf()))
                    }
                CryptoResult.Success(plaintext)
            } catch (failure: UntrustedIdentityException) {
                CryptoResult.Failure(CryptoFailure.IdentityChanged)
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: InvalidMessageException) {
                CryptoResult.Failure(CryptoFailure.InvalidInput)
            } catch (failure: NoSessionException) {
                CryptoResult.Failure(CryptoFailure.MissingState)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
        }

        private fun address(
            mailboxId: MailboxId,
            deviceId: Int = 1,
        ): SignalProtocolAddress? =
            mailboxUuidMapper.toUuid(mailboxId)?.let { uuid -> SignalProtocolAddress(uuid.toString(), deviceId) }

        private fun RemotePreKeyBundle.toSignalBundle(): PreKeyBundle? {
            val signedPreKeySignature = signedPreKey.signature ?: return null
            val kyberPreKeySignature = kyberPreKey.signature ?: return null
            return PreKeyBundle(
                registrationId,
                deviceId,
                oneTimePreKey?.id ?: PreKeyBundle.NULL_PRE_KEY_ID,
                oneTimePreKey?.publicKey?.copyBytes()?.let(::ECPublicKey),
                signedPreKey.id,
                ECPublicKey(signedPreKey.publicKey.copyBytes()),
                signedPreKeySignature.copyBytes(),
                IdentityKey(ECPublicKey(identityKey.copyBytes())),
                kyberPreKey.id,
                KEMPublicKey(kyberPreKey.publicKey.copyBytes()),
                kyberPreKeySignature.copyBytes(),
            )
        }
    }
