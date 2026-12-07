package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
@Suppress("TooManyFunctions")
internal interface OutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOutbox(entity: OutboxEntity)

    @Query("SELECT * FROM outbox WHERE message_id = :messageId")
    suspend fun getOutbox(messageId: String): OutboxEntity?

    @Query(
        """
        SELECT * FROM outbox
        WHERE state = 0 AND next_attempt_at <= :nowMillis
        ORDER BY next_attempt_at ASC
        """,
    )
    suspend fun getDueOutboxItems(nowMillis: Long): List<OutboxEntity>

    @Query(
        "SELECT * FROM outbox WHERE message_id = :messageId AND state = 0 AND next_attempt_at <= :nowMillis",
    )
    suspend fun getDueOutboxItem(
        messageId: String,
        nowMillis: Long,
    ): OutboxEntity?

    @Query("SELECT MIN(next_attempt_at) FROM outbox WHERE state = 0")
    suspend fun getNextAttemptAt(): Long?

    @Query(
        """
        UPDATE outbox SET envelope_blob = :envelopeBlob
        WHERE message_id = :messageId AND envelope_blob IS NULL AND state = 0
        """,
    )
    suspend fun updateEnvelope(
        messageId: String,
        envelopeBlob: ByteArray,
    ): Int

    @Query(
        """
        UPDATE outbox
        SET attempt_count = :attemptCount,
            next_attempt_at = :nextAttemptAtMillis,
            last_error = :lastErrorCode
        WHERE message_id = :messageId
        """,
    )
    suspend fun scheduleRetry(
        messageId: String,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Int

    @Query("DELETE FROM outbox WHERE message_id = :messageId")
    suspend fun deleteOutbox(messageId: String): Int

    @Query(
        """
        UPDATE outbox
        SET state = 1
        WHERE message_id IN (
            SELECT m.message_id
            FROM message m
            JOIN conversation c ON m.conversation_id = c.conversation_id
            WHERE c.contact_id = :contactId
        ) AND state = 0
        """,
    )
    suspend fun pauseForContact(contactId: String): Int

    @Query(
        """
        UPDATE outbox
        SET state = 2
        WHERE message_id IN (
            SELECT m.message_id
            FROM message m
            JOIN conversation c ON m.conversation_id = c.conversation_id
            WHERE c.contact_id = :contactId
        ) AND state IN (0, 1)
        """,
    )
    suspend fun pauseForIdentityChange(contactId: String): Int

    @Query(
        """
        UPDATE outbox
        SET state = 0, envelope_blob = NULL, next_attempt_at = :nowMillis, last_error = NULL
        WHERE message_id IN (
            SELECT m.message_id
            FROM message m
            JOIN conversation c ON m.conversation_id = c.conversation_id
            WHERE c.contact_id = :contactId
        ) AND state IN (0, 1, 2)
        """,
    )
    suspend fun resumeAfterIdentityConfirmation(
        contactId: String,
        nowMillis: Long,
    ): Int

    @Query(
        """
        UPDATE outbox
        SET state = 0, next_attempt_at = :nowMillis, last_error = NULL
        WHERE message_id IN (
            SELECT m.message_id
            FROM message m
            JOIN conversation c ON m.conversation_id = c.conversation_id
            WHERE c.contact_id = :contactId
        ) AND state = 1
        """,
    )
    suspend fun resumeDeliveryKeyPausedForContact(
        contactId: String,
        nowMillis: Long,
    ): Int

    @Query("UPDATE message SET status = :failedStatus WHERE message_id = :messageId")
    suspend fun markMessageFailed(
        messageId: String,
        failedStatus: Int,
    ): Int

    @Query("DELETE FROM outbox WHERE message_id = :messageId")
    suspend fun deleteOutboxForMessage(messageId: String): Int

    @Transaction
    suspend fun failExpiredItems(
        nowMillis: Long,
        failedStatus: Int = 4,
    ): Int {
        val expiredIds = getExpiredOutboxMessageIds(nowMillis)
        if (expiredIds.isEmpty()) return 0
        markMessagesFailed(expiredIds, failedStatus)
        return deleteOutboxMessages(expiredIds)
    }

    @Query("SELECT message_id FROM outbox WHERE expires_at <= :nowMillis")
    suspend fun getExpiredOutboxMessageIds(nowMillis: Long): List<String>

    @Query("UPDATE message SET status = :failedStatus WHERE message_id IN (:messageIds)")
    suspend fun markMessagesFailed(
        messageIds: List<String>,
        failedStatus: Int,
    )

    @Query("DELETE FROM outbox WHERE message_id IN (:messageIds)")
    suspend fun deleteOutboxMessages(messageIds: List<String>): Int

    @Transaction
    suspend fun failAndDeleteForContact(
        contactId: String,
        failedStatus: Int = 4,
    ): Int {
        val messageIds = getOutboxMessageIdsForContact(contactId)
        if (messageIds.isEmpty()) return 0
        markMessagesFailed(messageIds, failedStatus)
        return deleteOutboxMessages(messageIds)
    }

    @Query(
        """
        SELECT outbox.message_id
        FROM outbox
        INNER JOIN message ON message.message_id = outbox.message_id
        INNER JOIN conversation ON conversation.conversation_id = message.conversation_id
        WHERE conversation.contact_id = :contactId
        """,
    )
    suspend fun getOutboxMessageIdsForContact(contactId: String): List<String>
}
