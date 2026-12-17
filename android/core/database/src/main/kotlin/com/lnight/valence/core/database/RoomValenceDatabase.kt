package com.lnight.valence.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        IdentityKeyEntity::class,
        SignedPreKeyEntity::class,
        KyberPreKeyEntity::class,
        OneTimePreKeyEntity::class,
        SignalSessionEntity::class,
        DeliveryKeyEntity::class,
        SenderCertificateEntity::class,
        ContactEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        OutboxEntity::class,
        NotificationOutboxEntity::class,
        ControlOutboxEntity::class,
        SyncCursorEntity::class,
        InboundDispositionEntity::class,
        QuarantinedInboundEntity::class,
        MessageRequestEntity::class,
        PendingSenderSessionEntity::class,
        RegistrationIdEntity::class,
        AccountStateEntity::class,
        UserPreferencesEntity::class,
        MessageAttachmentEntity::class,
    ],
    version = 14,
    exportSchema = true,
)
@TypeConverters(
    IdentifierTypeConverters::class,
    EnumTypeConverters::class,
)
@Suppress("TooManyFunctions")
internal abstract class RoomValenceDatabase : RoomDatabase() {
    abstract fun keyDao(): KeyDao

    abstract fun sessionDao(): SessionDao

    abstract fun contactDao(): ContactDao

    abstract fun conversationDao(): ConversationDao

    abstract fun messageDao(): MessageDao

    abstract fun attachmentDao(): AttachmentDao

    abstract fun outboxDao(): OutboxDao

    abstract fun notificationOutboxDao(): NotificationOutboxDao

    abstract fun controlOutboxDao(): ControlOutboxDao

    abstract fun syncCursorDao(): SyncCursorDao

    abstract fun inboundDao(): InboundDao

    abstract fun messageRequestDao(): MessageRequestDao

    abstract fun pendingSenderSessionDao(): PendingSenderSessionDao

    abstract fun registrationIdDao(): RegistrationIdDao

    abstract fun accountStateDao(): AccountStateDao

    abstract fun userPreferencesDao(): UserPreferencesDao
}
