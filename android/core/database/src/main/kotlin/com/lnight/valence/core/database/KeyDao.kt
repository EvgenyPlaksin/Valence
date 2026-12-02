package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
internal interface KeyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIdentityKey(entity: IdentityKeyEntity)

    @Query("SELECT * FROM identity_key WHERE id = 1")
    suspend fun getIdentityKey(): IdentityKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSignedPreKey(entity: SignedPreKeyEntity)

    @Query("SELECT * FROM signed_prekey WHERE prekey_id = :preKeyId")
    suspend fun getSignedPreKey(preKeyId: Int): SignedPreKeyEntity?

    @Query("SELECT * FROM signed_prekey")
    suspend fun getSignedPreKeys(): List<SignedPreKeyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKyberPreKey(entity: KyberPreKeyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKyberPreKeys(entities: List<KyberPreKeyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOneTimeKyberPreKeys(entities: List<KyberPreKeyEntity>)

    @Query("SELECT * FROM kyber_prekey WHERE prekey_id = :preKeyId")
    suspend fun getKyberPreKey(preKeyId: Int): KyberPreKeyEntity?

    @Query("SELECT * FROM kyber_prekey WHERE prekey_id = :preKeyId AND role = 1")
    suspend fun getOneTimeKyberPreKey(preKeyId: Int): KyberPreKeyEntity?

    @Query("SELECT * FROM kyber_prekey")
    suspend fun getKyberPreKeys(): List<KyberPreKeyEntity>

    @Query("SELECT * FROM kyber_prekey WHERE role = 0 AND retired_at IS NULL LIMIT 1")
    suspend fun getActiveLastResortKyberPreKey(): KyberPreKeyEntity?

    @Query("UPDATE kyber_prekey SET retired_at = :retiredAtMillis WHERE role = 0 AND retired_at IS NULL")
    suspend fun retireActiveLastResortKyberPreKeys(retiredAtMillis: Long)

    @Query("UPDATE signed_prekey SET retired_at = :retiredAtMillis WHERE retired_at IS NULL")
    suspend fun retireActiveSignedPreKeys(retiredAtMillis: Long)

    @Query("UPDATE signed_prekey SET retired_at = NULL WHERE prekey_id = :preKeyId")
    suspend fun activateSignedPreKey(preKeyId: Int)

    @Query("UPDATE kyber_prekey SET retired_at = NULL WHERE prekey_id = :preKeyId AND role = 0")
    suspend fun activateLastResortKyberPreKey(preKeyId: Int)

    @Transaction
    suspend fun replaceLastResortKyberPreKey(
        newKey: KyberPreKeyEntity,
        retiredAtMillis: Long,
    ) {
        retireActiveLastResortKyberPreKeys(retiredAtMillis)
        insertKyberPreKey(newKey)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOneTimePreKeys(entities: List<OneTimePreKeyEntity>)

    @Query("UPDATE one_time_prekey SET uploaded = 1 WHERE prekey_id IN (:preKeyIds)")
    suspend fun markOneTimePreKeysUploaded(preKeyIds: List<Int>)

    @Query("UPDATE kyber_prekey SET uploaded = 1 WHERE prekey_id IN (:preKeyIds) AND role = 1")
    suspend fun markOneTimeKyberPreKeysUploaded(preKeyIds: List<Int>)

    @Query("SELECT * FROM one_time_prekey WHERE prekey_id = :preKeyId")
    suspend fun getOneTimePreKey(preKeyId: Int): OneTimePreKeyEntity?

    @Query("SELECT * FROM one_time_prekey")
    suspend fun getOneTimePreKeys(): List<OneTimePreKeyEntity>

    @Query("DELETE FROM one_time_prekey WHERE prekey_id = :preKeyId")
    suspend fun deleteOneTimePreKey(preKeyId: Int): Int

    @Query("DELETE FROM kyber_prekey WHERE prekey_id = :preKeyId AND role = 1")
    suspend fun deleteOneTimeKyberPreKey(preKeyId: Int): Int

    @Query(
        """
        DELETE FROM kyber_prekey
        WHERE role = 0
          AND retired_at IS NOT NULL
          AND retired_at != -9223372036854775808
          AND retired_at < :retiredBeforeMillis
        """,
    )
    suspend fun purgeRetiredKyberPreKeys(retiredBeforeMillis: Long): Int

    @Query(
        """
        DELETE FROM signed_prekey
        WHERE retired_at IS NOT NULL
          AND retired_at != -9223372036854775808
          AND retired_at < :retiredBeforeMillis
        """,
    )
    suspend fun purgeRetiredSignedPreKeys(retiredBeforeMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeliveryKey(entity: DeliveryKeyEntity)

    @Query("SELECT * FROM delivery_key WHERE id = 1")
    suspend fun getDeliveryKey(): DeliveryKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSenderCertificate(entity: SenderCertificateEntity)

    @Query("SELECT * FROM sender_certificate WHERE id = 1")
    suspend fun getSenderCertificate(): SenderCertificateEntity?
}
