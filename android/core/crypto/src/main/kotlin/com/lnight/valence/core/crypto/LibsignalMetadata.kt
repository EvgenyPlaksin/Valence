package com.lnight.valence.core.crypto

import com.lnight.valence.core.model.MailboxId
import org.signal.libsignal.metadata.InvalidMetadataMessageException
import org.signal.libsignal.metadata.ProtocolDuplicateMessageException
import org.signal.libsignal.metadata.ProtocolInvalidMessageException
import org.signal.libsignal.metadata.ProtocolNoSessionException
import org.signal.libsignal.metadata.ProtocolUntrustedIdentityException
import org.signal.libsignal.metadata.certificate.CertificateValidator
import org.signal.libsignal.metadata.certificate.InvalidCertificateException
import org.signal.libsignal.metadata.certificate.SenderCertificate
import org.signal.libsignal.protocol.IdentityKey
import org.signal.libsignal.protocol.InvalidKeyException
import org.signal.libsignal.protocol.InvalidMessageException
import org.signal.libsignal.protocol.NoSessionException
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.UntrustedIdentityException
import org.signal.libsignal.protocol.ecc.ECPublicKey
import org.signal.libsignal.protocol.fingerprint.FingerprintParsingException
import org.signal.libsignal.protocol.fingerprint.FingerprintVersionMismatchException
import org.signal.libsignal.protocol.fingerprint.NumericFingerprintGenerator
import org.signal.libsignal.protocol.state.SignalProtocolStore
import java.util.Base64
import javax.inject.Inject
import org.signal.libsignal.metadata.SealedSessionCipher as SignalSealedSessionCipher

@Suppress("ReturnCount", "SwallowedException")
internal class LibsignalSenderCertificateValidator
    @Inject
    constructor(
        private val trustRootProvider: TrustRootProvider,
        private val mailboxUuidMapper: MailboxUuidMapper,
    ) : SenderCertificateValidator {
        override fun validate(
            certificate: ByteArray,
            nowMillis: Long,
        ): CryptoResult<VerifiedSender> {
            val trustRoot =
                trustRoot()
                    ?: return CryptoResult.Failure(CryptoFailure.InvalidKey)
            return try {
                val senderCertificate = SenderCertificate(certificate.copyOf())
                if (nowMillis >= senderCertificate.expiration) {
                    return CryptoResult.Failure(CryptoFailure.ExpiredCertificate)
                }
                val validator = CertificateValidator(trustRoot)
                validator.validate(senderCertificate, nowMillis)
                val mailboxId =
                    mailboxUuidMapper.fromUuid(senderCertificate.senderUuid)
                        ?: return CryptoResult.Failure(CryptoFailure.InvalidCertificate)
                CryptoResult.Success(
                    VerifiedSender(
                        mailboxId = mailboxId,
                        identityKey = CryptoBytes(senderCertificate.key.serialize()),
                        expiresAtMillis = senderCertificate.expiration,
                    ),
                )
            } catch (failure: InvalidCertificateException) {
                CryptoResult.Failure(CryptoFailure.InvalidCertificate)
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            }
        }

        fun signalValidator(): CertificateValidator? = trustRoot()?.let(::CertificateValidator)

        private fun trustRoot(): ECPublicKey? =
            try {
                ECPublicKey(trustRootProvider.publicKey().copyBytes())
            } catch (failure: InvalidKeyException) {
                null
            } catch (failure: IllegalStateException) {
                null
            }
    }

@Suppress("ReturnCount", "SwallowedException", "CyclomaticComplexMethod")
internal class LibsignalSealedSender
    @Inject
    constructor(
        private val certificateValidator: LibsignalSenderCertificateValidator,
        private val mailboxUuidMapper: MailboxUuidMapper,
    ) : SealedSender {
        override fun seal(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            senderCertificate: ByteArray,
            plaintext: ByteArray,
        ): CryptoResult<ByteArray> {
            if (plaintext.isEmpty()) return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val localUuid =
                mailboxUuidMapper.toUuid(localMailboxId)
                    ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            val remoteUuid =
                mailboxUuidMapper.toUuid(remoteMailboxId)
                    ?: return CryptoResult.Failure(CryptoFailure.InvalidInput)
            return try {
                val store = LibsignalProtocolStoreAdapter(stateStore)
                val parsedCertificate = SenderCertificate(senderCertificate.copyOf())
                val cipher = SignalSealedSessionCipher(store, localUuid, null, 1)
                val envelope =
                    cipher.encrypt(
                        SignalProtocolAddress(remoteUuid.toString(), 1),
                        parsedCertificate,
                        plaintext.copyOf(),
                    )
                CryptoResult.Success(envelope)
            } catch (failure: InvalidCertificateException) {
                CryptoResult.Failure(CryptoFailure.InvalidCertificate)
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            } catch (failure: NoSessionException) {
                CryptoResult.Failure(CryptoFailure.MissingState)
            } catch (failure: UntrustedIdentityException) {
                CryptoResult.Failure(CryptoFailure.IdentityChanged)
            } catch (failure: IllegalStateException) {
                CryptoResult.Failure(CryptoFailure.StorageFailure)
            }
        }

        override fun unseal(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            envelope: ByteArray,
            serverTsMillis: Long,
        ): SealedUnsealResult {
            if (envelope.isEmpty()) return SealedUnsealResult.Rejected(CryptoFailure.InvalidInput)
            val localUuid =
                mailboxUuidMapper.toUuid(localMailboxId)
                    ?: return SealedUnsealResult.Rejected(CryptoFailure.InvalidInput)
            val validator =
                certificateValidator.signalValidator()
                    ?: return SealedUnsealResult.Rejected(CryptoFailure.InvalidKey)
            return try {
                val cipher = SignalSealedSessionCipher(LibsignalProtocolStoreAdapter(stateStore), localUuid, null, 1)
                val decrypted = cipher.decrypt(validator, envelope.copyOf(), serverTsMillis)
                val mailboxId =
                    mailboxUuidMapper.fromUuid(decrypted.senderUuid)
                        ?: return SealedUnsealResult.Rejected(CryptoFailure.InvalidCertificate)
                val identityKey =
                    stateStore.getRemoteIdentity(decrypted.senderUuid)?.copyBytes()
                        ?: return SealedUnsealResult.Rejected(CryptoFailure.MissingState)
                SealedUnsealResult.Decrypted(
                    UnsealedMessage(
                        senderMailboxId = mailboxId,
                        senderIdentityKey = CryptoBytes(identityKey),
                        plaintext = CryptoBytes(decrypted.paddedMessage),
                    ),
                )
            } catch (failure: ProtocolUntrustedIdentityException) {
                val content = failure.unidentifiedSenderMessageContent.orElse(null)
                val certificate = content?.senderCertificate
                val mailboxId =
                    certificate?.senderUuid?.let(mailboxUuidMapper::fromUuid)
                if (certificate == null || mailboxId == null) {
                    SealedUnsealResult.Rejected(CryptoFailure.UntrustedIdentity)
                } else {
                    SealedUnsealResult.IdentityChanged(
                        senderMailboxId = mailboxId,
                        verifiedIdentityKey = CryptoBytes(certificate.key.serialize()),
                    )
                }
            } catch (failure: ProtocolDuplicateMessageException) {
                SealedUnsealResult.Duplicate
            } catch (failure: InvalidMetadataMessageException) {
                SealedUnsealResult.Rejected(CryptoFailure.InvalidCertificate)
            } catch (failure: ProtocolInvalidMessageException) {
                rejectedInvalidMessage(failure)
            } catch (failure: ProtocolNoSessionException) {
                SealedUnsealResult.Rejected(CryptoFailure.MissingState)
            } catch (failure: InvalidMessageException) {
                SealedUnsealResult.Rejected(CryptoFailure.InvalidInput)
            } catch (failure: InvalidKeyException) {
                SealedUnsealResult.Rejected(CryptoFailure.InvalidKey)
            } catch (failure: NoSessionException) {
                SealedUnsealResult.Rejected(CryptoFailure.MissingState)
            } catch (failure: UntrustedIdentityException) {
                SealedUnsealResult.Rejected(CryptoFailure.UntrustedIdentity)
            } catch (failure: IllegalStateException) {
                SealedUnsealResult.Rejected(CryptoFailure.StorageFailure)
            }
        }

        internal companion object {
            @Suppress("UNUSED_PARAMETER")
            fun rejectedInvalidMessage(failure: ProtocolInvalidMessageException): SealedUnsealResult =
                SealedUnsealResult.Rejected(CryptoFailure.InvalidInput)
        }
    }

@Suppress("SwallowedException")
internal class LibsignalSafetyNumberGenerator
    @Inject
    constructor() : SafetyNumberGenerator {
        override fun generate(
            localStableId: ByteArray,
            localIdentityKey: ByteArray,
            remoteStableId: ByteArray,
            remoteIdentityKey: ByteArray,
        ): CryptoResult<SafetyNumber> =
            when (
                val fingerprint =
                    createFingerprint(
                        localStableId,
                        localIdentityKey,
                        remoteStableId,
                        remoteIdentityKey,
                    )
            ) {
                is CryptoResult.Failure -> {
                    fingerprint
                }

                is CryptoResult.Success -> {
                    CryptoResult.Success(
                        SafetyNumber(
                            digits = fingerprint.value.displayableFingerprint.displayText,
                            qrPayload = CryptoBytes(fingerprint.value.scannableFingerprint.serialized),
                        ),
                    )
                }
            }

        override fun verifyScanned(
            localStableId: ByteArray,
            localIdentityKey: ByteArray,
            remoteStableId: ByteArray,
            remoteIdentityKey: ByteArray,
            scannedPayload: String,
        ): CryptoResult<ScannedSafetyNumberMatch> {
            val scannedBytes =
                decodeScannedPayload(scannedPayload)
                    ?: return CryptoResult.Success(ScannedSafetyNumberMatch.InvalidFormat)
            return try {
                when (
                    val fingerprint =
                        createFingerprint(
                            localStableId,
                            localIdentityKey,
                            remoteStableId,
                            remoteIdentityKey,
                        )
                ) {
                    is CryptoResult.Failure -> {
                        fingerprint
                    }

                    is CryptoResult.Success -> {
                        val localFingerprintBytes = fingerprint.value.scannableFingerprint.serialized
                        if (fingerprint.value.scannableFingerprint.compareTo(scannedBytes)) {
                            CryptoResult.Success(
                                ScannedSafetyNumberMatch.Match(CryptoBytes(localFingerprintBytes)),
                            )
                        } else {
                            CryptoResult.Success(ScannedSafetyNumberMatch.Mismatch)
                        }
                    }
                }
            } catch (failure: FingerprintVersionMismatchException) {
                CryptoResult.Success(ScannedSafetyNumberMatch.InvalidFormat)
            } catch (failure: FingerprintParsingException) {
                CryptoResult.Success(ScannedSafetyNumberMatch.InvalidFormat)
            } finally {
                scannedBytes.fill(0)
            }
        }

        private fun createFingerprint(
            localStableId: ByteArray,
            localIdentityKey: ByteArray,
            remoteStableId: ByteArray,
            remoteIdentityKey: ByteArray,
        ): CryptoResult<org.signal.libsignal.protocol.fingerprint.Fingerprint> {
            if (localStableId.isEmpty() || remoteStableId.isEmpty()) {
                return CryptoResult.Failure(CryptoFailure.InvalidInput)
            }
            return try {
                val localKey = IdentityKey(ECPublicKey(localIdentityKey.copyOf()))
                val remoteKey = IdentityKey(ECPublicKey(remoteIdentityKey.copyOf()))
                CryptoResult.Success(
                    NumericFingerprintGenerator(SAFETY_NUMBER_ITERATIONS)
                        .createFor(
                            FINGERPRINT_VERSION,
                            localStableId.copyOf(),
                            localKey,
                            remoteStableId.copyOf(),
                            remoteKey,
                        ),
                )
            } catch (failure: InvalidKeyException) {
                CryptoResult.Failure(CryptoFailure.InvalidKey)
            }
        }

        @Suppress("ReturnCount")
        private fun decodeScannedPayload(payload: String): ByteArray? {
            if (payload.length > MAX_SCANNED_PAYLOAD_LENGTH || !payload.startsWith(SCANNED_PAYLOAD_PREFIX)) {
                return null
            }
            val encoded = payload.removePrefix(SCANNED_PAYLOAD_PREFIX)
            if (encoded.isEmpty() || '=' in encoded) return null
            return try {
                Base64.getDecoder().decode(encoded).takeIf {
                    Base64.getEncoder().withoutPadding().encodeToString(it) == encoded
                }
            } catch (failure: IllegalArgumentException) {
                null
            }
        }

        private companion object {
            const val SAFETY_NUMBER_ITERATIONS = 5200
            const val FINGERPRINT_VERSION = 1
            const val MAX_SCANNED_PAYLOAD_LENGTH = 512
            const val SCANNED_PAYLOAD_PREFIX = "VALENCE-SN:v1:"
        }
    }

@Suppress("SwallowedException")
internal class LibsignalSafetyNumberFingerprintHasher
    @Inject
    constructor() : SafetyNumberFingerprintHasher {
        override fun sha256(scannableFingerprintBytes: ByteArray): CryptoResult<CryptoBytes> =
            if (scannableFingerprintBytes.isEmpty()) {
                CryptoResult.Failure(CryptoFailure.InvalidInput)
            } else {
                try {
                    CryptoResult.Success(
                        CryptoBytes(
                            java.security.MessageDigest
                                .getInstance("SHA-256")
                                .digest(scannableFingerprintBytes.copyOf()),
                        ),
                    )
                } catch (failure: java.security.GeneralSecurityException) {
                    CryptoResult.Failure(CryptoFailure.CryptographicOperation)
                }
            }
    }

@Suppress("SwallowedException")
internal class LibsignalDeliveryKeyGenerator
    @Inject
    constructor() : DeliveryKeyGenerator {
        override fun generate(): CryptoResult<GeneratedDeliveryKey> =
            try {
                val key = ByteArray(DELIVERY_KEY_SIZE).also(SecureRandomHolder.random::nextBytes)
                CryptoResult.Success(GeneratedDeliveryKey(CryptoBytes(key), CryptoBytes(sha256(key))))
            } catch (failure: java.security.GeneralSecurityException) {
                CryptoResult.Failure(CryptoFailure.CryptographicOperation)
            }

        override fun verify(
            key: ByteArray,
            expectedSha256: ByteArray,
        ): Boolean {
            if (key.size != DELIVERY_KEY_SIZE || expectedSha256.size != SHA256_SIZE) return false
            return java.security.MessageDigest.isEqual(sha256(key), expectedSha256)
        }

        override fun hash(key: ByteArray): CryptoResult<CryptoBytes> =
            if (key.size != DELIVERY_KEY_SIZE) {
                CryptoResult.Failure(CryptoFailure.InvalidInput)
            } else {
                try {
                    CryptoResult.Success(CryptoBytes(sha256(key)))
                } catch (failure: java.security.GeneralSecurityException) {
                    CryptoResult.Failure(CryptoFailure.CryptographicOperation)
                }
            }

        private fun sha256(bytes: ByteArray): ByteArray =
            java.security.MessageDigest
                .getInstance("SHA-256")
                .digest(bytes)

        private companion object {
            const val DELIVERY_KEY_SIZE = 16
            const val SHA256_SIZE = 32
        }
    }

private object SecureRandomHolder {
    val random = java.security.SecureRandom()
}
