package com.lnight.valence.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.NotificationCandidate
import kotlinx.coroutines.flow.Flow

@Dao
internal interface NotificationOutboxDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: NotificationOutboxEntity): Long

    @Query(
        """
        SELECT
            notification_outbox.message_id AS messageId,
            conversation.conversation_id AS conversationId,
            contact.contact_id AS contactId,
            contact.display_name AS senderName,
            contact.mailbox_id AS senderMailboxId,
            message.kind AS kind,
            message.body AS body,
            message.sent_at AS sentAtMillis,
            conversation.unread_count AS unreadCount,
            conversation.muted_until AS mutedUntilMillis
        FROM notification_outbox
        INNER JOIN message ON message.message_id = notification_outbox.message_id
        INNER JOIN conversation ON conversation.conversation_id = message.conversation_id
        INNER JOIN contact ON contact.contact_id = conversation.contact_id
        WHERE contact.blocked = 0
        ORDER BY notification_outbox.queued_at ASC, message.sent_at ASC
        """,
    )
    fun observePending(): Flow<List<NotificationOutboxRow>>

    @Query("DELETE FROM notification_outbox WHERE message_id IN (:messageIds)")
    suspend fun deleteMessages(messageIds: List<String>)

    @Query(
        """
        DELETE FROM notification_outbox
        WHERE message_id IN (
            SELECT message.message_id
            FROM message
            INNER JOIN conversation ON conversation.conversation_id = message.conversation_id
            WHERE conversation.conversation_id = :conversationId
        )
        """,
    )
    suspend fun deleteForConversation(conversationId: String)

    @Query(
        """
        DELETE FROM notification_outbox
        WHERE message_id IN (
            SELECT message.message_id
            FROM message
            INNER JOIN conversation ON conversation.conversation_id = message.conversation_id
            WHERE conversation.contact_id = :contactId
        )
        """,
    )
    suspend fun deleteForContact(contactId: String)
}

internal data class NotificationOutboxRow(
    val messageId: String,
    val conversationId: String,
    val contactId: String,
    val senderName: String,
    val senderMailboxId: String,
    val kind: Int,
    val body: String?,
    val sentAtMillis: Long,
    val unreadCount: Int,
    val mutedUntilMillis: Long?,
) {
    fun toCandidate(): NotificationCandidate =
        NotificationCandidate(
            messageId = MessageId(messageId),
            conversationId = ConversationId(conversationId),
            contactId = ContactId(contactId),
            senderName = senderName,
            senderMailboxId = senderMailboxId,
            kind = MessageKind.entries.getOrElse(kind) { MessageKind.System },
            body = body,
            sentAtMillis = sentAtMillis,
            unreadCount = unreadCount,
            mutedUntilMillis = mutedUntilMillis,
        )
}
