package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
internal interface SessionDao {
    @Query("SELECT * FROM signal_session WHERE contact_id = :contactId")
    suspend fun getSession(contactId: String): SignalSessionEntity?

    @Query("SELECT * FROM signal_session")
    suspend fun getSessions(): List<SignalSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(entity: SignalSessionEntity)

    @Insert
    suspend fun insertSessionNew(entity: SignalSessionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessionIfAbsent(entity: SignalSessionEntity): Long

    @Query(
        """
        UPDATE signal_session
        SET record_blob = :recordBlob,
            record_iv = :recordIv,
            record_version = :recordVersion,
            updated_at = :updatedAtMillis,
            session_revision = session_revision + 1
        WHERE contact_id = :contactId AND session_revision = :expectedRevision
        """,
    )
    suspend fun updateSessionIfRevision(
        contactId: String,
        expectedRevision: Long,
        recordBlob: ByteArray,
        recordIv: ByteArray,
        recordVersion: Int,
        updatedAtMillis: Long,
    ): Int

    @Query("DELETE FROM signal_session WHERE contact_id = :contactId")
    suspend fun deleteSession(contactId: String): Int
}
