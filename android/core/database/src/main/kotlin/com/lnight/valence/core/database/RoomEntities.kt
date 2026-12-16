package com.lnight.valence.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.lnight.valence.core.model.ContactTrustState

@Entity(tableName = "user_preferences")
internal data class UserPreferencesEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(defaultValue = "NULL") val nickname: String? = null,
    @ColumnInfo(name = "dynamic_color", defaultValue = "1") val dynamicColor: Boolean = true,
    @ColumnInfo(name = "accent_key", defaultValue = "'electric'") val accentKey: String = "electric",
    @ColumnInfo(name = "theme_mode", defaultValue = "'system'") val themeMode: String = "system",
    @ColumnInfo(name = "app_lock_enabled", defaultValue = "0") val appLockEnabled: Boolean = false,
    @ColumnInfo(name = "app_lock_timeout_minutes", defaultValue = "0") val appLockTimeoutMinutes: Int = 0,
    @ColumnInfo(name = "notification_content_mode", defaultValue = "'hidden'")
    val notificationContentMode: String = "hidden",
    @ColumnInfo(name = "instant_background_delivery", defaultValue = "0")
    val instantBackgroundDelivery: Boolean = false,
)

@Entity(tableName = "identity_key")
internal data class IdentityKeyEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "public_key") val publicKey: ByteArray,
    @ColumnInfo(name = "wrapped_private") val wrappedPrivateKey: ByteArray,
    @ColumnInfo(name = "wrap_iv") val wrapIv: ByteArray,
    @ColumnInfo(name = "keystore_alias") val keyStoreAlias: String,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
)

@Entity(tableName = "signed_prekey")
internal data class SignedPreKeyEntity(
    @PrimaryKey @ColumnInfo(name = "prekey_id") val preKeyId: Int,
    @ColumnInfo(name = "public_key") val publicKey: ByteArray,
    @ColumnInfo(name = "wrapped_private") val wrappedPrivateKey: ByteArray,
    @ColumnInfo(name = "wrap_iv") val wrapIv: ByteArray,
    val signature: ByteArray,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
    @ColumnInfo(name = "retired_at") val retiredAtMillis: Long?,
)

@Entity(tableName = "kyber_prekey")
internal data class KyberPreKeyEntity(
    @PrimaryKey @ColumnInfo(name = "prekey_id") val preKeyId: Int,
    @ColumnInfo(name = "public_key") val publicKey: ByteArray,
    @ColumnInfo(name = "wrapped_private") val wrappedPrivateKey: ByteArray,
    @ColumnInfo(name = "wrap_iv") val wrapIv: ByteArray,
    val signature: ByteArray,
    val role: Int,
    val uploaded: Int,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
    @ColumnInfo(name = "retired_at") val retiredAtMillis: Long?,
)

@Entity(tableName = "one_time_prekey")
internal data class OneTimePreKeyEntity(
    @PrimaryKey @ColumnInfo(name = "prekey_id") val preKeyId: Int,
    @ColumnInfo(name = "public_key") val publicKey: ByteArray,
    @ColumnInfo(name = "wrapped_private") val wrappedPrivateKey: ByteArray,
    @ColumnInfo(name = "wrap_iv") val wrapIv: ByteArray,
    val uploaded: Int,
)

@Entity(
    tableName = "contact",
    indices = [Index(value = ["mailbox_id"], unique = true)],
)
internal data class ContactEntity(
    @PrimaryKey @ColumnInfo(name = "contact_id") val contactId: String,
    @ColumnInfo(name = "mailbox_id") val mailboxId: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "identity_key") val identityKey: ByteArray?,
    @ColumnInfo(name = "pending_identity_key") val pendingIdentityKey: ByteArray?,
    @ColumnInfo(name = "delivery_key") val deliveryKey: ByteArray?,
    @ColumnInfo(name = "trust_state") val trustState: Int = 0,
    @ColumnInfo(name = "safety_number_hash") val safetyNumberHash: ByteArray?,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
    @ColumnInfo(name = "delivery_key_revision", defaultValue = "0") val deliveryKeyRevision: Long = 0,
    @ColumnInfo(
        name = "accepted_delivery_key_generation",
        defaultValue = "0",
    ) val acceptedDeliveryKeyGeneration: Long = 0,
    @ColumnInfo(name = "blocked", defaultValue = "0") val blocked: Int = 0,
    @ColumnInfo(name = "favorite", defaultValue = "0") val favorite: Int = 0,
)

@Entity(
    tableName = "signal_session",
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["contact_id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class SignalSessionEntity(
    @PrimaryKey @ColumnInfo(name = "contact_id") val contactId: String,
    @ColumnInfo(name = "record_blob") val recordBlob: ByteArray,
    @ColumnInfo(name = "record_iv") val recordIv: ByteArray,
    @ColumnInfo(name = "record_version") val recordVersion: Int,
    @ColumnInfo(name = "updated_at") val updatedAtMillis: Long,
    @ColumnInfo(name = "session_revision", defaultValue = "0") val sessionRevision: Long = 0,
)

@Entity(tableName = "delivery_key")
internal data class DeliveryKeyEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "key_bytes") val keyBytes: ByteArray,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
)

@Entity(tableName = "sender_certificate")
internal data class SenderCertificateEntity(
    @PrimaryKey val id: Int = 1,
    val certificate: ByteArray,
    @ColumnInfo(name = "expires_at") val expiresAtMillis: Long,
)

@Entity(
    tableName = "conversation",
    indices = [
        Index(value = ["contact_id"], unique = true, name = "index_conversation_contact_id"),
        Index(
            value = ["pinned", "last_message_at"],
            name = "idx_conversation_recent",
            orders = [Index.Order.DESC, Index.Order.DESC],
        ),
    ],
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["contact_id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class ConversationEntity(
    @PrimaryKey @ColumnInfo(name = "conversation_id") val conversationId: String,
    @ColumnInfo(name = "contact_id") val contactId: String,
    @ColumnInfo(name = "last_message_id") val lastMessageId: String?,
    @ColumnInfo(name = "last_message_at") val lastMessageAtMillis: Long?,
    @ColumnInfo(name = "unread_count") val unreadCount: Int = 0,
    val pinned: Int = 0,
    @ColumnInfo(name = "muted_until") val mutedUntilMillis: Long?,
)

@Entity(
    tableName = "message",
    indices = [
        Index(
            value = ["conversation_id", "sent_at", "message_id"],
            name = "idx_message_timeline",
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.DESC],
        ),
        Index(value = ["server_seq"], unique = true, name = "idx_message_server_seq"),
    ],
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["conversation_id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class MessageEntity(
    @PrimaryKey @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    val direction: Int,
    val status: Int,
    val kind: Int,
    val body: String?,
    @ColumnInfo(name = "reply_to_id") val replyToId: String?,
    @ColumnInfo(name = "sent_at") val sentAtMillis: Long,
    @ColumnInfo(name = "server_seq") val serverSeq: Long?,
    @ColumnInfo(name = "server_ts") val serverTsMillis: Long?,
    @ColumnInfo(name = "received_at") val receivedAtMillis: Long?,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
)

@Entity(
    tableName = "outbox",
    indices = [Index(value = ["state", "next_attempt_at"], name = "idx_outbox_due")],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["message_id"],
            childColumns = ["message_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class OutboxEntity(
    @PrimaryKey @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "envelope_blob") val envelopeBlob: ByteArray?,
    @ColumnInfo(name = "attempt_count") val attemptCount: Int = 0,
    @ColumnInfo(name = "next_attempt_at") val nextAttemptAtMillis: Long,
    val state: Int = 0,
    @ColumnInfo(name = "expires_at") val expiresAtMillis: Long,
    @ColumnInfo(name = "last_error") val lastErrorCode: Int?,
)

@Entity(
    tableName = "notification_outbox",
    indices = [Index(value = ["queued_at"], name = "idx_notification_outbox_queued_at")],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["message_id"],
            childColumns = ["message_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class NotificationOutboxEntity(
    @PrimaryKey @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "queued_at") val queuedAtMillis: Long,
)

@Entity(
    tableName = "control_outbox",
    indices = [
        Index(value = ["state", "next_attempt_at"], name = "idx_control_outbox_due"),
        Index(value = ["contact_id"], name = "index_control_outbox_contact_id"),
        Index(
            value = ["contact_id", "control_kind", "generation"],
            unique = true,
            name = "index_control_outbox_contact_id_control_kind_generation",
        ),
    ],
    foreignKeys = [
        ForeignKey(
            entity = ContactEntity::class,
            parentColumns = ["contact_id"],
            childColumns = ["contact_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class ControlOutboxEntity(
    @PrimaryKey @ColumnInfo(name = "control_id") val controlId: String,
    @ColumnInfo(name = "contact_id") val contactId: String,
    @ColumnInfo(name = "control_kind") val controlKind: String,
    val generation: Long,
    @ColumnInfo(name = "payload_blob") val payloadBlob: ByteArray?,
    @ColumnInfo(name = "envelope_blob") val envelopeBlob: ByteArray?,
    val state: Int = 0,
    @ColumnInfo(name = "attempt_count") val attemptCount: Int = 0,
    @ColumnInfo(name = "next_attempt_at") val nextAttemptAtMillis: Long,
    @ColumnInfo(name = "expires_at") val expiresAtMillis: Long,
    @ColumnInfo(name = "last_error") val lastErrorCode: Int?,
)

@Entity(tableName = "sync_cursor")
internal data class SyncCursorEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "last_confirmed_seq") val lastConfirmedSeq: Long,
)

@Entity(tableName = "inbound_disposition")
internal data class InboundDispositionEntity(
    @PrimaryKey @ColumnInfo(name = "server_seq") val serverSeq: Long,
    val disposition: Int,
    @ColumnInfo(name = "created_at") val createdAtMillis: Long,
)

@Entity(
    tableName = "quarantined_inbound",
    indices = [
        Index(
            value = ["sender_mailbox_id", "server_seq"],
            unique = true,
            name = "index_quarantined_inbound_sender_mailbox_id_server_seq",
        ),
        Index(value = ["expires_at"]),
    ],
)
internal data class QuarantinedInboundEntity(
    @PrimaryKey @ColumnInfo(name = "server_seq") val serverSeq: Long,
    @ColumnInfo(name = "sender_mailbox_id") val senderMailboxId: String,
    @ColumnInfo(name = "server_ts") val serverTsMillis: Long,
    val envelope: ByteArray,
    val reason: Int,
    @ColumnInfo(name = "expires_at") val expiresAtMillis: Long,
)

@Entity(
    tableName = "message_request",
    indices = [
        Index(
            value = ["sender_mailbox_id", "received_at"],
            name = "index_message_request_sender_mailbox_id_received_at",
        ),
        Index(value = ["expires_at"], name = "index_message_request_expires_at"),
    ],
)
internal data class MessageRequestEntity(
    @PrimaryKey @ColumnInfo(name = "request_id") val requestId: String,
    @ColumnInfo(name = "sender_mailbox_id") val senderMailboxId: String,
    @ColumnInfo(name = "server_seq") val serverSeq: Long?,
    @ColumnInfo(name = "server_ts") val serverTsMillis: Long?,
    val envelope: ByteArray,
    @ColumnInfo(name = "plaintext_payload") val plaintextPayload: ByteArray,
    @ColumnInfo(name = "message_id") val messageId: String,
    val kind: Int,
    @ColumnInfo(name = "sent_at") val sentAtMillis: Long,
    @ColumnInfo(name = "reply_to_id") val replyToId: String?,
    val body: String?,
    @ColumnInfo(name = "display_name") val displayName: String?,
    @ColumnInfo(name = "delivery_key") val deliveryKey: ByteArray?,
    @ColumnInfo(name = "delivery_key_generation") val deliveryKeyGeneration: Long?,
    @ColumnInfo(name = "received_at") val receivedAtMillis: Long,
    @ColumnInfo(name = "expires_at") val expiresAtMillis: Long,
)

@Entity(
    tableName = "pending_sender_session",
    indices = [Index(value = ["expires_at"], name = "index_pending_sender_session_expires_at")],
)
internal data class PendingSenderSessionEntity(
    @PrimaryKey @ColumnInfo(name = "sender_mailbox_id") val senderMailboxId: String,
    @ColumnInfo(name = "verified_identity_key") val verifiedIdentityKey: ByteArray,
    @ColumnInfo(name = "record_blob") val recordBlob: ByteArray,
    @ColumnInfo(name = "record_iv") val recordIv: ByteArray,
    @ColumnInfo(name = "record_version") val recordVersion: Int,
    @ColumnInfo(name = "session_revision", defaultValue = "0") val sessionRevision: Long = 0,
    @ColumnInfo(name = "updated_at") val updatedAtMillis: Long,
    @ColumnInfo(name = "expires_at") val expiresAtMillis: Long,
)

@Entity(tableName = "registration_id")
internal data class RegistrationIdEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "registration_id") val registrationId: Int,
)

@Entity(tableName = "account_state")
internal data class AccountStateEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "mailbox_id") val mailboxId: String?,
    @ColumnInfo(name = "registration_state") val registrationState: String,
    @ColumnInfo(name = "next_signed_prekey_id") val nextSignedPreKeyId: Long,
    @ColumnInfo(name = "next_one_time_prekey_id") val nextOneTimePreKeyId: Long,
    @ColumnInfo(name = "next_kyber_prekey_id") val nextKyberPreKeyId: Long,
    @ColumnInfo(name = "next_delivery_key_generation", defaultValue = "1") val nextDeliveryKeyGeneration: Long = 1,
    @ColumnInfo(name = "pending_delivery_key") val pendingDeliveryKey: ByteArray?,
    @ColumnInfo(name = "pending_delivery_key_hash") val pendingDeliveryKeyHash: ByteArray?,
    @ColumnInfo(name = "pending_delivery_key_created_at") val pendingDeliveryKeyCreatedAt: Long?,
    @ColumnInfo(name = "pending_delivery_key_generation") val pendingDeliveryKeyGeneration: Long? = null,
)
