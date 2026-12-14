package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
internal interface InboundDao {
    @Query("SELECT * FROM inbound_disposition WHERE server_seq = :serverSeq")
    suspend fun getDisposition(serverSeq: Long): InboundDispositionEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDisposition(entity: InboundDispositionEntity): Long

    @Query("DELETE FROM inbound_disposition WHERE server_seq = :serverSeq")
    suspend fun deleteDisposition(serverSeq: Long): Int

    @Query("DELETE FROM inbound_disposition WHERE server_seq <= :serverSeq")
    suspend fun deleteDispositionsThrough(serverSeq: Long): Int

    @Query("SELECT * FROM quarantined_inbound WHERE server_seq = :serverSeq")
    suspend fun getQuarantine(serverSeq: Long): QuarantinedInboundEntity?

    @Query("SELECT * FROM quarantined_inbound WHERE sender_mailbox_id = :mailboxId ORDER BY server_seq ASC")
    suspend fun getQuarantineForMailbox(mailboxId: String): List<QuarantinedInboundEntity>

    @Query("SELECT * FROM quarantined_inbound WHERE reason = :reason ORDER BY server_ts DESC")
    fun observeQuarantineRequests(reason: Int): Flow<List<QuarantinedInboundEntity>>

    @Query("SELECT COUNT(*) FROM quarantined_inbound WHERE (:mailboxId IS NULL OR sender_mailbox_id = :mailboxId)")
    suspend fun quarantineCount(mailboxId: String? = null): Int

    @Query("SELECT COUNT(*) FROM quarantined_inbound WHERE sender_mailbox_id = :mailboxId")
    suspend fun quarantineCountForMailbox(mailboxId: String): Int

    @Query("SELECT COUNT(*) FROM quarantined_inbound WHERE reason = :reason")
    fun observeQuarantineCount(reason: Int): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuarantine(entity: QuarantinedInboundEntity): Long

    @Query("DELETE FROM quarantined_inbound WHERE server_seq = :serverSeq")
    suspend fun deleteQuarantine(serverSeq: Long): Int

    @Query("DELETE FROM quarantined_inbound WHERE sender_mailbox_id = :mailboxId")
    suspend fun deleteQuarantineForMailbox(mailboxId: String): Int

    @Query("DELETE FROM quarantined_inbound WHERE reason = :reason")
    suspend fun deleteQuarantineForReason(reason: Int): Int

    @Query("DELETE FROM quarantined_inbound WHERE expires_at <= :nowMillis")
    suspend fun pruneExpiredQuarantine(nowMillis: Long): Int
}
