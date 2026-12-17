package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
internal interface MessageDao {
    @Query("SELECT * FROM message WHERE conversation_id = :conversationId ORDER BY sent_at DESC, message_id DESC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Transaction
    @Query("SELECT * FROM message WHERE conversation_id = :conversationId ORDER BY sent_at DESC, message_id DESC")
    fun observeMessagesWithAttachments(conversationId: String): Flow<List<MessageWithAttachments>>

    @Query("SELECT * FROM message WHERE message_id = :messageId")
    suspend fun getMessage(messageId: String): MessageEntity?

    @Transaction
    @Query("SELECT * FROM message WHERE message_id = :messageId")
    suspend fun getMessageWithAttachments(messageId: String): MessageWithAttachments?

    @Query(
        "SELECT * FROM message WHERE conversation_id = :conversationId ORDER BY sent_at DESC, message_id DESC LIMIT 1",
    )
    suspend fun getLatestMessage(conversationId: String): MessageEntity?

    @Query("SELECT * FROM message WHERE server_seq = :serverSeq")
    suspend fun getMessageByServerSeq(serverSeq: Long): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(entity: MessageEntity): Long

    @Query("UPDATE message SET status = :status, server_ts = :serverTsMillis WHERE message_id = :messageId")
    suspend fun updateSentStatus(
        messageId: String,
        status: Int,
        serverTsMillis: Long,
    ): Int

    @Query("UPDATE message SET status = :status WHERE message_id = :messageId")
    suspend fun updateStatus(
        messageId: String,
        status: Int,
    )

    @Query(
        """
        UPDATE message
        SET status = :deliveredStatus
        WHERE conversation_id = :conversationId
            AND direction = :outboundDirection
            AND status = :sentStatus
            AND message_id IN (:messageIds)
        """,
    )
    suspend fun markOutboundDelivered(
        conversationId: String,
        messageIds: List<String>,
        outboundDirection: Int,
        sentStatus: Int,
        deliveredStatus: Int,
    ): Int

    @Query(
        """
        UPDATE message
        SET status = :readStatus
        WHERE conversation_id = :conversationId
            AND direction = :inboundDirection
            AND status != :readStatus
        """,
    )
    suspend fun markInboundRead(
        conversationId: String,
        inboundDirection: Int,
        readStatus: Int,
    ): Int

    @Query(
        """
        UPDATE message
        SET status = :pendingStatus
        WHERE message_id = :messageId AND status = :failedStatus
        """,
    )
    suspend fun retryFailedMessage(
        messageId: String,
        failedStatus: Int,
        pendingStatus: Int,
    ): Int

    @Query("DELETE FROM message WHERE message_id = :messageId")
    suspend fun deleteMessage(messageId: String): Int
}
