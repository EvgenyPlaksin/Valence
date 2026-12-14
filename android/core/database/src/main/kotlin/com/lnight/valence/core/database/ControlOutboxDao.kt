package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
@Suppress("TooManyFunctions")
internal interface ControlOutboxDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: ControlOutboxEntity): Long

    @Query(
        """
        SELECT * FROM control_outbox
        WHERE state = 0 AND next_attempt_at <= :nowMillis
        ORDER BY next_attempt_at ASC
        """,
    )
    suspend fun getDue(nowMillis: Long): List<ControlOutboxEntity>

    @Query(
        """
        SELECT * FROM control_outbox
        WHERE control_id = :controlId AND state = 0 AND next_attempt_at <= :nowMillis
        """,
    )
    suspend fun getDue(
        controlId: String,
        nowMillis: Long,
    ): ControlOutboxEntity?

    @Query("SELECT * FROM control_outbox WHERE control_id = :controlId")
    suspend fun get(controlId: String): ControlOutboxEntity?

    @Query(
        """
        SELECT * FROM control_outbox
        WHERE contact_id = :contactId AND control_kind = 'delivery_key_rotation'
            AND state = 2 AND expires_at > :nowMillis
        """,
    )
    suspend fun getPausedRotationControls(
        contactId: String,
        nowMillis: Long,
    ): List<ControlOutboxEntity>

    @Query(
        """
        DELETE FROM control_outbox
        WHERE contact_id = :contactId AND control_kind = 'delivery_key_rotation'
            AND state = 2 AND expires_at > :nowMillis
        """,
    )
    suspend fun deletePausedRotationControls(
        contactId: String,
        nowMillis: Long,
    ): Int

    @Query(
        """
        UPDATE control_outbox
        SET envelope_blob = :envelope, payload_blob = NULL
        WHERE control_id = :controlId AND state = 0 AND payload_blob IS NOT NULL
        """,
    )
    suspend fun storeEnvelope(
        controlId: String,
        envelope: ByteArray,
    ): Int

    @Query("DELETE FROM control_outbox WHERE control_id = :controlId")
    suspend fun delete(controlId: String): Int

    @Query("SELECT MIN(next_attempt_at) FROM control_outbox WHERE state = 0")
    suspend fun getNextAttemptAt(): Long?

    @Query(
        """
        UPDATE control_outbox
        SET attempt_count = :attemptCount,
            next_attempt_at = :nextAttemptAtMillis,
            last_error = :lastErrorCode
        WHERE control_id = :controlId AND state = 0
        """,
    )
    suspend fun scheduleRetry(
        controlId: String,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Int

    @Query(
        """
        UPDATE control_outbox
        SET state = 1
        WHERE contact_id = :contactId AND state = 0
        """,
    )
    suspend fun pauseForDeliveryKey(contactId: String): Int

    @Query(
        """
        UPDATE control_outbox
        SET state = 2
        WHERE contact_id = :contactId AND state IN (0, 1)
        """,
    )
    suspend fun pauseForIdentityChange(contactId: String): Int

    @Query(
        """
        UPDATE control_outbox
        SET state = 0, next_attempt_at = :nowMillis, last_error = NULL
        WHERE contact_id = :contactId AND state = 1
        """,
    )
    suspend fun resumeDeliveryKeyPaused(
        contactId: String,
        nowMillis: Long,
    ): Int

    @Query("DELETE FROM control_outbox WHERE contact_id = :contactId")
    suspend fun deleteForContact(contactId: String): Int

    @Query("DELETE FROM control_outbox WHERE expires_at <= :nowMillis")
    suspend fun deleteExpired(nowMillis: Long): Int
}
