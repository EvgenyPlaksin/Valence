package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface AttachmentDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttachments(attachments: List<MessageAttachmentEntity>)

    @Query("SELECT * FROM message_attachment WHERE message_id = :messageId ORDER BY id")
    suspend fun getForMessage(messageId: String): List<MessageAttachmentEntity>

    @Query(
        """
        SELECT message_attachment.*
        FROM message_attachment
        INNER JOIN message ON message.message_id = message_attachment.message_id
        WHERE message.conversation_id = :conversationId
        ORDER BY message.sent_at, message.message_id, message_attachment.id
        """,
    )
    fun observeForConversation(conversationId: String): Flow<List<MessageAttachmentEntity>>

    @Query(
        "SELECT * FROM message_attachment WHERE transfer_state = :transferState ORDER BY id LIMIT :limit",
    )
    suspend fun getByTransferState(
        transferState: Int,
        limit: Int,
    ): List<MessageAttachmentEntity>

    @Query("SELECT local_path FROM message_attachment WHERE message_id = :messageId AND local_path IS NOT NULL")
    suspend fun getLocalPaths(messageId: String): List<String>

    @Query(
        "UPDATE message_attachment SET transfer_state = :transferState, local_path = :localPath WHERE id = :id",
    )
    suspend fun updateTransfer(
        id: String,
        transferState: Int,
        localPath: String?,
    ): Int

    @Query("SELECT COUNT(*) FROM message_attachment WHERE message_id = :messageId")
    suspend fun countForMessage(messageId: String): Int
}
