package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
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

    @Query("SELECT COUNT(*) FROM quarantined_inbound")
    suspend fun quarantineCount(): Int

    @Query("SELECT COUNT(*) FROM quarantined_inbound WHERE sender_mailbox_id = :mailboxId")
    suspend fun quarantineCountForMailbox(mailboxId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuarantine(entity: QuarantinedInboundEntity): Long

    @Query("DELETE FROM quarantined_inbound WHERE server_seq = :serverSeq")
    suspend fun deleteQuarantine(serverSeq: Long): Int

    @Query("DELETE FROM quarantined_inbound WHERE expires_at <= :nowMillis")
    suspend fun pruneExpiredQuarantine(nowMillis: Long): Int
}
