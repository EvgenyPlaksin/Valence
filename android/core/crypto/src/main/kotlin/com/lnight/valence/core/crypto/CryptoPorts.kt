package com.lnight.valence.core.crypto

import com.lnight.valence.core.model.MailboxId

interface KeyStore {
    fun createIdentityKeyPair(stateStore: SignalStateStore): CryptoResult<CryptoBytes>

    fun identityPublicKey(stateStore: SignalStateStore): CryptoResult<CryptoBytes>
}

interface IdentitySigner {
    fun sign(
        payload: ByteArray,
        stateStore: SignalStateStore,
    ): CryptoResult<ByteArray>
}

interface PreKeyProvider {
    fun createRegistrationMaterial(
        stateStore: SignalStateStore,
        signedPreKeyId: Int,
        lastResortKyberPreKeyId: Int,
        oneTimePreKeyIds: List<Int>,
        oneTimeKyberPreKeyIds: List<Int>,
        createdAtMillis: Long,
    ): CryptoResult<RegistrationKeyMaterial>

    fun createOneTimePreKeys(
        stateStore: SignalStateStore,
        ids: List<Int>,
    ): CryptoResult<List<PublicPreKey>>

    fun createOneTimeKyberPreKeys(
        stateStore: SignalStateStore,
        ids: List<Int>,
        createdAtMillis: Long,
    ): CryptoResult<List<PublicPreKey>>

    fun createSignedKeyPair(
        stateStore: SignalStateStore,
        signedPreKeyId: Int,
        lastResortKyberPreKeyId: Int,
        createdAtMillis: Long,
    ): CryptoResult<SignedKeyPairMaterial>
}

interface SessionCipher {
    fun processPreKeyBundle(
        stateStore: SignalStateStore,
        localMailboxId: MailboxId,
        remoteMailboxId: MailboxId,
        bundle: RemotePreKeyBundle,
        nowMillis: Long,
    ): CryptoResult<Unit>

    fun encrypt(
        stateStore: SignalStateStore,
        localMailboxId: MailboxId,
        remoteMailboxId: MailboxId,
        plaintext: ByteArray,
        nowMillis: Long,
    ): CryptoResult<ByteArray>

    fun decrypt(
        stateStore: SignalStateStore,
        localMailboxId: MailboxId,
        remoteMailboxId: MailboxId,
        ciphertext: ByteArray,
        nowMillis: Long,
    ): CryptoResult<ByteArray>
}

interface PreKeyBundleValidator {
    fun validate(bundle: RemotePreKeyBundle): CryptoResult<Unit>
}

interface SealedSender {
    fun seal(
        stateStore: SignalStateStore,
        localMailboxId: MailboxId,
        remoteMailboxId: MailboxId,
        senderCertificate: ByteArray,
        plaintext: ByteArray,
    ): CryptoResult<ByteArray>

    fun unseal(
        stateStore: SignalStateStore,
        localMailboxId: MailboxId,
        envelope: ByteArray,
        serverTsMillis: Long,
    ): SealedUnsealResult
}

sealed interface SealedUnsealResult {
    data class Decrypted(
        val message: UnsealedMessage,
    ) : SealedUnsealResult

    data class IdentityChanged(
        val senderMailboxId: MailboxId,
        val verifiedIdentityKey: CryptoBytes,
    ) : SealedUnsealResult

    data object Duplicate : SealedUnsealResult

    data class Rejected(
        val reason: CryptoFailure,
    ) : SealedUnsealResult
}

data class UnsealedMessage(
    val senderMailboxId: MailboxId,
    val senderIdentityKey: CryptoBytes,
    val plaintext: CryptoBytes,
)

interface SafetyNumberGenerator {
    fun generate(
        localStableId: ByteArray,
        localIdentityKey: ByteArray,
        remoteStableId: ByteArray,
        remoteIdentityKey: ByteArray,
    ): CryptoResult<SafetyNumber>

    fun verifyScanned(
        localStableId: ByteArray,
        localIdentityKey: ByteArray,
        remoteStableId: ByteArray,
        remoteIdentityKey: ByteArray,
        scannedPayload: String,
    ): CryptoResult<ScannedSafetyNumberMatch> = CryptoResult.Failure(CryptoFailure.InvalidInput)
}

interface SafetyNumberFingerprintHasher {
    fun sha256(scannableFingerprintBytes: ByteArray): CryptoResult<CryptoBytes>
}

interface SenderCertificateValidator {
    fun validate(
        certificate: ByteArray,
        nowMillis: Long,
    ): CryptoResult<VerifiedSender>
}

interface TrustRootProvider {
    fun publicKey(): CryptoBytes
}

object CryptoKeyAliases {
    const val MASTER_WRAPPING_KEY = "valence.crypto.master-wrapping"
}

@Suppress("TooManyFunctions")
interface SignalStateStore {
    fun getIdentityKeyPair(): CryptoBytes?

    fun putIdentityKeyPair(serialized: CryptoBytes)

    fun getRegistrationId(): Int?

    fun putRegistrationId(registrationId: Int)

    fun getRemoteIdentity(address: String): CryptoBytes?

    fun saveRemoteIdentity(
        address: String,
        identityKey: CryptoBytes,
    ): Boolean

    fun getSession(address: String): CryptoBytes?

    fun putSession(
        address: String,
        serialized: CryptoBytes,
    )

    fun deleteSession(address: String)

    fun getPreKey(id: Int): CryptoBytes?

    fun putPreKey(
        id: Int,
        serialized: CryptoBytes,
    )

    fun removePreKey(id: Int)

    fun getSignedPreKey(id: Int): CryptoBytes?

    fun getSignedPreKeys(): List<CryptoBytes>

    fun putSignedPreKey(
        id: Int,
        serialized: CryptoBytes,
    )

    fun removeSignedPreKey(id: Int)

    fun getKyberPreKey(id: Int): CryptoBytes?

    fun getKyberPreKeys(): List<CryptoBytes>

    fun putKyberPreKey(
        id: Int,
        serialized: CryptoBytes,
    )

    fun markKyberPreKeyUsed(
        id: Int,
        signedPreKeyId: Int,
        baseKey: CryptoBytes,
    )
}

interface DeliveryKeyGenerator {
    fun generate(): CryptoResult<GeneratedDeliveryKey>

    fun hash(key: ByteArray): CryptoResult<CryptoBytes>

    fun verify(
        key: ByteArray,
        expectedSha256: ByteArray,
    ): Boolean
}

interface KeyMaterialWrapper {
    fun wrap(
        alias: String,
        plaintext: ByteArray,
    ): CryptoResult<WrappedKeyMaterial>

    fun unwrap(material: WrappedKeyMaterial): CryptoResult<ByteArray>
}

interface PassphraseStorage {
    fun loadOrCreate(): CryptoResult<ByteArray>
}
