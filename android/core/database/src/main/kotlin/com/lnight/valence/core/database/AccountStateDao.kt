package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
internal interface AccountStateDao {
    @Query("SELECT * FROM account_state WHERE id = 1")
    suspend fun get(): AccountStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AccountStateEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(entity: AccountStateEntity)

    @Query(
        """
        UPDATE account_state SET
            next_signed_prekey_id = :signed,
            next_one_time_prekey_id = :oneTime,
            next_kyber_prekey_id = :kyber
        WHERE id = 1
        """,
    )
    suspend fun updateCounters(
        signed: Long,
        oneTime: Long,
        kyber: Long,
    )

    @Query("UPDATE account_state SET registration_state = :state WHERE id = 1")
    suspend fun updateRegistrationState(state: String)

    @Query(
        """
        UPDATE account_state SET
            pending_delivery_key = :candidate,
            pending_delivery_key_hash = :hash,
            pending_delivery_key_created_at = :createdAt,
            pending_delivery_key_generation = :generation
        WHERE id = 1 AND pending_delivery_key IS NULL
            AND next_delivery_key_generation = :generation
        """,
    )
    suspend fun setPendingDeliveryKey(
        candidate: ByteArray?,
        hash: ByteArray?,
        createdAt: Long?,
        generation: Long,
    ): Int

    @Query(
        """
        UPDATE account_state SET
            next_delivery_key_generation = :nextGeneration,
            pending_delivery_key = NULL,
            pending_delivery_key_hash = NULL,
            pending_delivery_key_created_at = NULL,
            pending_delivery_key_generation = NULL
        WHERE id = 1 AND pending_delivery_key_generation = :generation
        """,
    )
    suspend fun completeDeliveryKeyRotation(
        generation: Long,
        nextGeneration: Long,
    ): Int

    @Query(
        """
        UPDATE account_state
        SET next_delivery_key_generation = 2
        WHERE id = 1 AND next_delivery_key_generation = 1
        """,
    )
    suspend fun initializeFirstDeliveryKeyGeneration(): Int

    @Transaction
    @Suppress("ReturnCount")
    suspend fun reserve(
        namespace: PreKeyNamespace,
        count: Int,
    ): PreKeyIdReservation {
        insertIfMissing(
            AccountStateEntity(
                mailboxId = null,
                registrationState = RegistrationState.Unregistered.name,
                nextSignedPreKeyId = 1,
                nextOneTimePreKeyId = 1,
                nextKyberPreKeyId = 1,
                pendingDeliveryKey = null,
                pendingDeliveryKeyHash = null,
                pendingDeliveryKeyCreatedAt = null,
            ),
        )
        val state = get() ?: return PreKeyIdReservation.Exhausted
        val current =
            when (namespace) {
                PreKeyNamespace.Signed -> state.nextSignedPreKeyId
                PreKeyNamespace.OneTime -> state.nextOneTimePreKeyId
                PreKeyNamespace.Kyber -> state.nextKyberPreKeyId
            }
        val after = current + count
        if (isExhausted(count, current, after)) {
            return PreKeyIdReservation.Exhausted
        }
        updateCounters(
            signed = if (namespace == PreKeyNamespace.Signed) after else state.nextSignedPreKeyId,
            oneTime = if (namespace == PreKeyNamespace.OneTime) after else state.nextOneTimePreKeyId,
            kyber = if (namespace == PreKeyNamespace.Kyber) after else state.nextKyberPreKeyId,
        )
        return PreKeyIdReservation.Reserved((current until after).map(Long::toInt))
    }

    private companion object {
        const val MAX_PREKEY_ID = Int.MAX_VALUE

        fun isExhausted(
            count: Int,
            current: Long,
            after: Long,
        ): Boolean =
            count < 1 ||
                current < 1 ||
                current > MAX_PREKEY_ID ||
                after > MAX_PREKEY_ID.toLong() + 1
    }
}

enum class PreKeyNamespace {
    Signed,
    OneTime,
    Kyber,
}

enum class RegistrationState {
    Unregistered,
    Pending,
    Registered,
}

sealed interface PreKeyIdReservation {
    data class Reserved(
        val ids: List<Int>,
    ) : PreKeyIdReservation

    data object Exhausted : PreKeyIdReservation
}

data class AccountStateStorage(
    val mailboxId: String?,
    val registrationState: RegistrationState,
    val nextSignedPreKeyId: Long,
    val nextOneTimePreKeyId: Long,
    val nextKyberPreKeyId: Long,
    val pendingDeliveryKey: ImmutableBytes?,
    val pendingDeliveryKeyHash: ImmutableBytes?,
    val pendingDeliveryKeyCreatedAtMillis: Long?,
    val nextDeliveryKeyGeneration: Long = 1,
    val pendingDeliveryKeyGeneration: Long? = null,
)
