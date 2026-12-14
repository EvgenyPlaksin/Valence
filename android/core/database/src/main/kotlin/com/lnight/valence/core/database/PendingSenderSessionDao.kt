package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface PendingSenderSessionDao {
    @Query("SELECT * FROM pending_sender_session WHERE sender_mailbox_id = :mailboxId")
    suspend fun get(mailboxId: String): PendingSenderSessionEntity?

    @Query("SELECT * FROM pending_sender_session")
    suspend fun getAll(): List<PendingSenderSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: PendingSenderSessionEntity)

    @Query("DELETE FROM pending_sender_session WHERE sender_mailbox_id = :mailboxId")
    suspend fun delete(mailboxId: String): Int

    @Query("DELETE FROM pending_sender_session WHERE expires_at <= :nowMillis")
    suspend fun pruneExpired(nowMillis: Long): Int
}
