package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface MessageRequestDao {
    @Query("SELECT * FROM message_request ORDER BY received_at DESC, request_id ASC")
    fun observeAll(): Flow<List<MessageRequestEntity>>

    @Query("SELECT * FROM message_request WHERE sender_mailbox_id = :mailboxId ORDER BY received_at ASC")
    suspend fun getForMailbox(mailboxId: String): List<MessageRequestEntity>

    @Query("SELECT COUNT(*) FROM message_request")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM message_request WHERE sender_mailbox_id = :mailboxId")
    suspend fun countForMailbox(mailboxId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: MessageRequestEntity): Long

    @Query("DELETE FROM message_request WHERE sender_mailbox_id = :mailboxId")
    suspend fun deleteForMailbox(mailboxId: String): Int

    @Query("DELETE FROM message_request")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM message_request WHERE expires_at <= :nowMillis")
    suspend fun pruneExpired(nowMillis: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM message_request WHERE sender_mailbox_id = :mailboxId)")
    suspend fun hasRequests(mailboxId: String): Boolean
}
