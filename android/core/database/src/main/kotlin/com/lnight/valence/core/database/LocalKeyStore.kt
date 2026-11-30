package com.lnight.valence.core.database

interface LocalKeyStore {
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
