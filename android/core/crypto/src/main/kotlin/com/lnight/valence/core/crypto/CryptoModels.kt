package com.lnight.valence.core.crypto

import com.lnight.valence.core.model.MailboxId

data class PublicPreKey(
    val id: Int,
    val publicKey: CryptoBytes,
    val signature: CryptoBytes?,
)

data class RegistrationKeyMaterial(
    val identityKey: CryptoBytes,
    val registrationId: Int,
    val createdAtMillis: Long,
    val signedPreKey: PublicPreKey,
    val lastResortKyberPreKey: PublicPreKey,
    val oneTimePreKeys: List<PublicPreKey>,
    val oneTimeKyberPreKeys: List<PublicPreKey>,
)

data class SignedKeyPairMaterial(
    val signedPreKey: PublicPreKey,
    val lastResortKyberPreKey: PublicPreKey,
    val createdAtMillis: Long,
)

data class RemotePreKeyBundle(
    val registrationId: Int,
    val deviceId: Int,
    val oneTimePreKey: PublicPreKey?,
    val signedPreKey: PublicPreKey,
    val identityKey: CryptoBytes,
    val kyberPreKey: PublicPreKey,
)

data class SafetyNumber(
    val digits: String,
    val qrPayload: CryptoBytes,
)

sealed interface ScannedSafetyNumberMatch {
    data class Match(
        val scannableFingerprintBytes: CryptoBytes,
    ) : ScannedSafetyNumberMatch

    data object Mismatch : ScannedSafetyNumberMatch

    data object InvalidFormat : ScannedSafetyNumberMatch
}

data class WrappedKeyMaterial(
    val alias: String,
    val ciphertext: CryptoBytes,
    val iv: CryptoBytes,
)

data class VerifiedSender(
    val mailboxId: MailboxId,
    val identityKey: CryptoBytes,
    val expiresAtMillis: Long,
)

data class GeneratedDeliveryKey(
    val key: CryptoBytes,
    val sha256: CryptoBytes,
)
