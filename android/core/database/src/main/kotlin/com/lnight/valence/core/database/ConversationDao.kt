package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions")
internal interface ConversationDao {
    @Query("SELECT * FROM conversation ORDER BY pinned DESC, last_message_at DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query(
        """
        SELECT conversation.conversation_id AS conversationId,
               conversation.contact_id AS contactId,
               contact.mailbox_id AS contactMailboxId,
               contact.display_name AS contactDisplayName,
               contact.trust_state AS contactTrustState,
               conversation.last_message_at AS lastMessageAtMillis,
               message.kind AS lastMessageKind,
               message.body AS lastMessagePreview,
               conversation.unread_count AS unreadCount,
               conversation.pinned AS pinned,
               conversation.muted_until AS mutedUntilMillis,
               contact.blocked AS isBlocked,
               EXISTS (
                   SELECT 1
                   FROM message AS queued_message
                   INNER JOIN outbox ON outbox.message_id = queued_message.message_id
                   WHERE queued_message.conversation_id = conversation.conversation_id
                     AND outbox.state = 1
               ) AS hasStaleDeliveryKey
        FROM conversation
        INNER JOIN contact ON contact.contact_id = conversation.contact_id
        LEFT JOIN message ON message.message_id = conversation.last_message_id
                         AND message.conversation_id = conversation.conversation_id
        ORDER BY conversation.pinned DESC,
                 conversation.last_message_at DESC,
                 conversation.conversation_id ASC
        """,
    )
    fun observeSummaries(): Flow<List<ConversationSummaryRow>>

    @Query("SELECT * FROM conversation WHERE conversation_id = :conversationId")
    fun observeConversation(conversationId: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversation WHERE contact_id = :contactId")
    fun observeConversationByContactId(contactId: String): Flow<ConversationEntity?>

    @Query(
        """
        SELECT EXISTS (
            SELECT 1
            FROM conversation
            INNER JOIN message ON message.conversation_id = conversation.conversation_id
            INNER JOIN outbox ON outbox.message_id = message.message_id
            WHERE conversation.contact_id = :contactId AND outbox.state = 1
        )
        """,
    )
    fun observeHasStaleDeliveryKey(contactId: String): Flow<Boolean>

    @Query("SELECT * FROM conversation WHERE conversation_id = :conversationId")
    suspend fun getConversation(conversationId: String): ConversationEntity?

    @Query("SELECT * FROM conversation WHERE contact_id = :contactId")
    suspend fun getConversationByContactId(contactId: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(entity: ConversationEntity)

    @Insert
    suspend fun insertConversationNew(entity: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConversationIfAbsent(entity: ConversationEntity): Long

    @Update
    suspend fun updateConversation(entity: ConversationEntity)

    @Query("UPDATE conversation SET pinned = :pinned WHERE conversation_id = :conversationId")
    suspend fun setPinned(
        conversationId: String,
        pinned: Boolean,
    ): Int

    @Query("UPDATE conversation SET muted_until = :mutedUntilMillis WHERE conversation_id = :conversationId")
    suspend fun setMutedUntil(
        conversationId: String,
        mutedUntilMillis: Long?,
    ): Int

    @Query("UPDATE conversation SET unread_count = 0 WHERE conversation_id = :conversationId")
    suspend fun clearUnreadCount(conversationId: String): Int

    @Query(
        """
        UPDATE conversation
        SET last_message_id = :lastMessageId,
            last_message_at = :lastMessageAtMillis,
            unread_count = unread_count + :unreadDelta
        WHERE conversation_id = :conversationId
        """,
    )
    suspend fun updateSummary(
        conversationId: String,
        lastMessageId: String,
        lastMessageAtMillis: Long,
        unreadDelta: Int,
    ): Int

    @Query(
        """
        UPDATE conversation
        SET last_message_id = :lastMessageId,
            last_message_at = :lastMessageAtMillis,
            unread_count = MAX(0, unread_count + :unreadDelta)
        WHERE conversation_id = :conversationId
        """,
    )
    suspend fun updateSummaryAfterMessageDeletion(
        conversationId: String,
        lastMessageId: String?,
        lastMessageAtMillis: Long?,
        unreadDelta: Int,
    ): Int

    @Query("DELETE FROM conversation WHERE conversation_id = :conversationId")
    suspend fun deleteConversation(conversationId: String): Int
}
