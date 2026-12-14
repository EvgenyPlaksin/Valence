package com.lnight.valence.core.database

interface LocalKeyStore {
    suspend fun getAccountState(): AccountStateStorage?

    suspend fun persistRegistrationState(
        mailboxId: String,
        registrationState: RegistrationState,
    )

    suspend fun updateRegistrationState(registrationState: RegistrationState)

    suspend fun reservePreKeyIds(
        namespace: PreKeyNamespace,
        count: Int,
    ): PreKeyIdReservation

    suspend fun setPendingDeliveryKey(
        key: ImmutableBytes,
        hash: ImmutableBytes,
        createdAtMillis: Long,
        generation: Long,
    ): Boolean

    suspend fun promotePendingDeliveryKeyAndEnqueueNotices(
        generation: Long,
        notices: List<ControlOutboxEnqueue>,
    ): Boolean

    suspend fun getIdentityKey(): IdentityKeyStorage?

    suspend fun putIdentityKey(key: IdentityKeyStorage)

    suspend fun getRegistrationId(): Int?

    suspend fun putRegistrationId(registrationId: Int)

    suspend fun putRegistrationKeySet(keys: RegistrationKeySetStorage)

    suspend fun putSignedPreKey(preKey: SignedPreKeyStorage)

    suspend fun getSignedPreKey(preKeyId: Int): SignedPreKeyStorage?

    suspend fun getSignedPreKeys(): List<SignedPreKeyStorage>

    suspend fun replaceLastResortKyberPreKey(
        preKey: KyberPreKeyStorage,
        retiredAtMillis: Long,
    )

    suspend fun putOneTimeKyberPreKeys(preKeys: List<KyberPreKeyStorage>)

    suspend fun putOneTimePreKeys(preKeys: List<OneTimePreKeyStorage>)

    suspend fun markOneTimePreKeysUploaded(preKeyIds: List<Int>)

    suspend fun markOneTimeKyberPreKeysUploaded(preKeyIds: List<Int>)

    suspend fun replaceSignedKeyPair(
        signedPreKey: SignedPreKeyStorage,
        lastResortKyberPreKey: KyberPreKeyStorage,
        retiredAtMillis: Long,
    )

    suspend fun putPendingSignedKeyPair(
        signedPreKey: SignedPreKeyStorage,
        lastResortKyberPreKey: KyberPreKeyStorage,
    )

    suspend fun activateSignedKeyPair(
        signedPreKeyId: Int,
        kyberPreKeyId: Int,
        retiredAtMillis: Long,
    )

    suspend fun getOneTimePreKey(preKeyId: Int): OneTimePreKeyStorage?

    suspend fun getOneTimePreKeys(): List<OneTimePreKeyStorage>

    suspend fun getKyberPreKey(preKeyId: Int): KyberPreKeyStorage?

    suspend fun getKyberPreKeys(): List<KyberPreKeyStorage>

    suspend fun getDeliveryKey(): DeliveryKeyStorage?

    suspend fun putDeliveryKey(key: DeliveryKeyStorage)

    suspend fun getSenderCertificate(): SenderCertificateStorage?

    suspend fun putSenderCertificate(certificate: SenderCertificateStorage)

    suspend fun deleteOneTimePreKey(preKeyId: Int)

    suspend fun deleteOneTimeKyberPreKey(preKeyId: Int)

    suspend fun purgeRetiredKyberPreKeys(retiredBeforeMillis: Long): Int

    suspend fun purgeRetiredSignedPreKeys(retiredBeforeMillis: Long): Int
}
