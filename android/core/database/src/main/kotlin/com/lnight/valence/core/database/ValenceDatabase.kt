package com.lnight.valence.core.database

import androidx.room.withTransaction
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.AttachmentReference
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactDirectoryEntry
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.NotificationContentMode
import com.lnight.valence.core.model.Outbox
import com.lnight.valence.core.model.OutboxState
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.ThemeMode
import com.lnight.valence.core.model.repository.MessageDeletionResult
import com.lnight.valence.core.model.repository.MessageEnqueueFailure
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import com.lnight.valence.core.model.repository.MessageRetryResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val DELIVERY_KEY_SIZE_BYTES = 16

interface ValenceDatabase {
    val keyStore: LocalKeyStore
    val preferencesStore: LocalPreferencesStore
    val sessionStore: LocalSessionStore
    val contactStore: LocalContactStore
    val conversationStore: LocalConversationStore
    val messageStore: LocalMessageStore
    val attachmentStore: LocalAttachmentStore
    val inboundStore: LocalInboundStore
    val messageRequestStore: LocalMessageRequestStore
    val outboxStore: LocalOutboxStore
    val notificationStore: LocalNotificationStore

    fun close()
}

internal class ValenceDatabaseImpl(
    val roomDatabase: RoomValenceDatabase,
    private val ownedPassphrase: ByteArray,
    attachmentsDirectory: File,
    clock: Clock,
) : ValenceDatabase {
    private val closed = AtomicBoolean(false)
    private val contactMapper = ContactEntityMapper()
    private val conversationMapper = ConversationEntityMapper()
    private val messageMapper = MessageEntityMapper()
    private val outboxMapper = OutboxEntityMapper()
    private val attachmentStoreImpl =
        AttachmentStoreImpl(
            roomDatabase.attachmentDao(),
            attachmentsDirectory,
        )

    override val keyStore: LocalKeyStore =
        KeyStoreImpl(
            roomDatabase,
            roomDatabase.keyDao(),
            roomDatabase.registrationIdDao(),
            roomDatabase.accountStateDao(),
            roomDatabase.contactDao(),
            roomDatabase.controlOutboxDao(),
        )
    override val preferencesStore: LocalPreferencesStore =
        PreferencesStoreImpl(
            roomDatabase.userPreferencesDao(),
        )
    override val sessionStore: LocalSessionStore = SessionStoreImpl(roomDatabase.sessionDao())
    override val contactStore: LocalContactStore =
        ContactStoreImpl(
            roomDatabase,
            roomDatabase.contactDao(),
            roomDatabase.sessionDao(),
            roomDatabase.conversationDao(),
            roomDatabase.outboxDao(),
            contactMapper,
            conversationMapper,
            ContactDirectoryEntryMapper(contactMapper),
            roomDatabase.pendingSenderSessionDao(),
            clock,
        )
    override val conversationStore: LocalConversationStore =
        ConversationStoreImpl(
            roomDatabase,
            roomDatabase.conversationDao(),
            roomDatabase.messageDao(),
            conversationMapper,
            ConversationSummaryMapper(ContactEntityMapper()),
        )
    override val messageStore: LocalMessageStore =
        MessageStoreImpl(roomDatabase, messageMapper, attachmentStoreImpl)
    override val attachmentStore: LocalAttachmentStore = attachmentStoreImpl
    override val inboundStore: LocalInboundStore = InboundStoreImpl(roomDatabase)
    override val messageRequestStore: LocalMessageRequestStore =
        MessageRequestStoreImpl(
            roomDatabase,
            ContactEntityMapper(),
            ConversationEntityMapper(),
            MessageEntityMapper(),
            attachmentStoreImpl,
            clock,
        )
    override val outboxStore: LocalOutboxStore =
        OutboxStoreImpl(
            roomDatabase,
            roomDatabase.outboxDao(),
            roomDatabase.controlOutboxDao(),
            roomDatabase.contactDao(),
            messageMapper,
            outboxMapper,
            attachmentStoreImpl,
        )
    override val notificationStore: LocalNotificationStore =
        NotificationStoreImpl(roomDatabase.notificationOutboxDao())

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            try {
                roomDatabase.close()
            } finally {
                ownedPassphrase.fill(0)
            }
        }
    }
}

internal class PreferencesStoreImpl(
    private val dao: UserPreferencesDao,
) : LocalPreferencesStore {
    override fun observe(): Flow<AppPreferences?> = dao.observe().map { it?.toModel() }

    override suspend fun get(): AppPreferences? = dao.get()?.toModel()

    override suspend fun put(preferences: AppPreferences) {
        dao.put(preferences.toEntity())
    }

    private fun UserPreferencesEntity.toModel(): AppPreferences =
        AppPreferences(
            nickname = nickname,
            dynamicColor = dynamicColor,
            accentKey = AccentKey.entries.firstOrNull { it.storageKey == accentKey } ?: error("Unknown accent key"),
            themeMode = ThemeMode.entries.firstOrNull { it.storageKey == themeMode } ?: error("Unknown theme mode"),
            appLockEnabled = appLockEnabled,
            appLockTimeoutMinutes = appLockTimeoutMinutes,
            notificationContentMode =
                NotificationContentMode.entries.firstOrNull { it.storageKey == notificationContentMode }
                    ?: NotificationContentMode.HIDDEN_CONTENT,
            instantBackgroundDelivery = instantBackgroundDelivery,
        )

    private fun AppPreferences.toEntity(): UserPreferencesEntity =
        UserPreferencesEntity(
            nickname = nickname,
            dynamicColor = dynamicColor,
            accentKey = accentKey.storageKey,
            themeMode = themeMode.storageKey,
            appLockEnabled = appLockEnabled,
            appLockTimeoutMinutes = appLockTimeoutMinutes,
            notificationContentMode = notificationContentMode.storageKey,
            instantBackgroundDelivery = instantBackgroundDelivery,
        )
}

internal class NotificationStoreImpl(
    private val dao: NotificationOutboxDao,
) : LocalNotificationStore {
    override fun observePending(): Flow<List<NotificationCandidate>> =
        dao.observePending().map { rows -> rows.map(NotificationOutboxRow::toCandidate) }

    override suspend fun acknowledge(messageIds: List<MessageId>) {
        if (messageIds.isNotEmpty()) dao.deleteMessages(messageIds.map { it.value })
    }

    override suspend fun clearConversation(conversationId: ConversationId) {
        dao.deleteForConversation(conversationId.value)
    }

    override suspend fun clearContact(contactId: ContactId) {
        dao.deleteForContact(contactId.value)
    }
}

internal class KeyStoreImpl(
    private val roomDatabase: RoomValenceDatabase,
    private val dao: KeyDao,
    private val registrationIdDao: RegistrationIdDao,
    private val accountStateDao: AccountStateDao,
    private val contactDao: ContactDao,
    private val controlOutboxDao: ControlOutboxDao,
) : LocalKeyStore {
    override suspend fun getAccountState(): AccountStateStorage? = accountStateDao.get()?.toStorage()

    override suspend fun persistRegistrationState(
        mailboxId: String,
        registrationState: RegistrationState,
    ) {
        roomDatabase.withTransaction {
            val existing = accountStateDao.get()
            accountStateDao.put(
                (
                    existing ?: AccountStateEntity(
                        mailboxId = null,
                        registrationState = RegistrationState.Unregistered.name,
                        nextSignedPreKeyId = 1,
                        nextOneTimePreKeyId = 1,
                        nextKyberPreKeyId = 1,
                        pendingDeliveryKey = null,
                        pendingDeliveryKeyHash = null,
                        pendingDeliveryKeyCreatedAt = null,
                    )
                ).copy(mailboxId = mailboxId, registrationState = registrationState.name),
            )
        }
    }

    override suspend fun updateRegistrationState(registrationState: RegistrationState) {
        roomDatabase.withTransaction {
            accountStateDao.updateRegistrationState(registrationState.name)
            val account = accountStateDao.get()
            if (registrationState != RegistrationState.Registered) return@withTransaction
            if (account == null || account.nextDeliveryKeyGeneration != 1L) return@withTransaction
            if (account.pendingDeliveryKey != null || dao.getDeliveryKey() == null) return@withTransaction
            accountStateDao.initializeFirstDeliveryKeyGeneration()
        }
    }

    override suspend fun reservePreKeyIds(
        namespace: PreKeyNamespace,
        count: Int,
    ): PreKeyIdReservation = accountStateDao.reserve(namespace, count)

    override suspend fun setPendingDeliveryKey(
        key: ImmutableBytes,
        hash: ImmutableBytes,
        createdAtMillis: Long,
        generation: Long,
    ): Boolean =
        accountStateDao.setPendingDeliveryKey(
            key.copyBytes(),
            hash.copyBytes(),
            createdAtMillis,
            generation,
        ) == 1

    override suspend fun promotePendingDeliveryKeyAndEnqueueNotices(
        generation: Long,
        notices: List<ControlOutboxEnqueue>,
    ): Boolean =
        roomDatabase.withTransaction {
            if (generation == Long.MAX_VALUE) return@withTransaction false
            val account = accountStateDao.get() ?: return@withTransaction false
            val pending = account.pendingDeliveryKey ?: return@withTransaction false
            val createdAt = account.pendingDeliveryKeyCreatedAt ?: return@withTransaction false
            if (
                account.pendingDeliveryKeyGeneration != generation ||
                account.nextDeliveryKeyGeneration != generation
            ) {
                return@withTransaction false
            }
            if (accountStateDao.completeDeliveryKeyRotation(generation, generation + 1) != 1) {
                return@withTransaction false
            }
            dao.insertDeliveryKey(DeliveryKeyEntity(id = 1, keyBytes = pending, createdAtMillis = createdAt))
            notices.forEach { notice ->
                val contact = contactDao.getContact(notice.contactId.value)
                if (contact != null && contact.blocked == 0) {
                    val state =
                        if (contact.trustState == ContactTrustState.CHANGED.ordinal) {
                            ControlOutboxState.PAUSED_IDENTITY_CHANGED.storageValue
                        } else {
                            ControlOutboxState.READY.storageValue
                        }
                    controlOutboxDao.insert(
                        ControlOutboxEntity(
                            controlId = notice.controlId,
                            contactId = notice.contactId.value,
                            controlKind = notice.controlKind,
                            generation = notice.generation,
                            payloadBlob = notice.payloadBlob.copyBytes(),
                            envelopeBlob = null,
                            state = state,
                            attemptCount = 0,
                            nextAttemptAtMillis = notice.nextAttemptAtMillis,
                            expiresAtMillis = notice.expiresAtMillis,
                            lastErrorCode = null,
                        ),
                    )
                }
            }
            true
        }

    override suspend fun replaceSignedKeyPair(
        signedPreKey: SignedPreKeyStorage,
        lastResortKyberPreKey: KyberPreKeyStorage,
        retiredAtMillis: Long,
    ) {
        roomDatabase.withTransaction {
            dao.retireActiveSignedPreKeys(retiredAtMillis)
            dao.insertSignedPreKey(
                SignedPreKeyEntity(
                    preKeyId = signedPreKey.preKeyId,
                    publicKey = signedPreKey.publicKey.copyBytes(),
                    wrappedPrivateKey = signedPreKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = signedPreKey.wrapIv.copyBytes(),
                    signature = signedPreKey.signature.copyBytes(),
                    createdAtMillis = signedPreKey.createdAtMillis,
                    retiredAtMillis = null,
                ),
            )
            dao.replaceLastResortKyberPreKey(
                KyberPreKeyEntity(
                    preKeyId = lastResortKyberPreKey.preKeyId,
                    publicKey = lastResortKyberPreKey.publicKey.copyBytes(),
                    wrappedPrivateKey = lastResortKyberPreKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = lastResortKyberPreKey.wrapIv.copyBytes(),
                    signature = lastResortKyberPreKey.signature.copyBytes(),
                    role = KyberPreKeyRole.LastResort.ordinal,
                    uploaded = 1,
                    createdAtMillis = lastResortKyberPreKey.createdAtMillis,
                    retiredAtMillis = null,
                ),
                retiredAtMillis,
            )
        }
    }

    override suspend fun putPendingSignedKeyPair(
        signedPreKey: SignedPreKeyStorage,
        lastResortKyberPreKey: KyberPreKeyStorage,
    ) {
        roomDatabase.withTransaction {
            dao.insertSignedPreKey(
                SignedPreKeyEntity(
                    preKeyId = signedPreKey.preKeyId,
                    publicKey = signedPreKey.publicKey.copyBytes(),
                    wrappedPrivateKey = signedPreKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = signedPreKey.wrapIv.copyBytes(),
                    signature = signedPreKey.signature.copyBytes(),
                    createdAtMillis = signedPreKey.createdAtMillis,
                    retiredAtMillis = Long.MIN_VALUE,
                ),
            )
            dao.insertKyberPreKey(
                KyberPreKeyEntity(
                    preKeyId = lastResortKyberPreKey.preKeyId,
                    publicKey = lastResortKyberPreKey.publicKey.copyBytes(),
                    wrappedPrivateKey = lastResortKyberPreKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = lastResortKyberPreKey.wrapIv.copyBytes(),
                    signature = lastResortKyberPreKey.signature.copyBytes(),
                    role = KyberPreKeyRole.LastResort.ordinal,
                    uploaded = 0,
                    createdAtMillis = lastResortKyberPreKey.createdAtMillis,
                    retiredAtMillis = Long.MIN_VALUE,
                ),
            )
        }
    }

    override suspend fun activateSignedKeyPair(
        signedPreKeyId: Int,
        kyberPreKeyId: Int,
        retiredAtMillis: Long,
    ) {
        roomDatabase.withTransaction {
            dao.retireActiveSignedPreKeys(retiredAtMillis)
            dao.retireActiveLastResortKyberPreKeys(retiredAtMillis)
            dao.activateSignedPreKey(signedPreKeyId)
            dao.activateLastResortKyberPreKey(kyberPreKeyId)
        }
    }

    override suspend fun markOneTimePreKeysUploaded(preKeyIds: List<Int>) {
        if (preKeyIds.isNotEmpty()) dao.markOneTimePreKeysUploaded(preKeyIds)
    }

    override suspend fun markOneTimeKyberPreKeysUploaded(preKeyIds: List<Int>) {
        if (preKeyIds.isNotEmpty()) dao.markOneTimeKyberPreKeysUploaded(preKeyIds)
    }

    private fun AccountStateEntity.toStorage(): AccountStateStorage =
        AccountStateStorage(
            mailboxId = mailboxId,
            registrationState = RegistrationState.valueOf(registrationState),
            nextSignedPreKeyId = nextSignedPreKeyId,
            nextOneTimePreKeyId = nextOneTimePreKeyId,
            nextKyberPreKeyId = nextKyberPreKeyId,
            pendingDeliveryKey = pendingDeliveryKey?.let(::ImmutableBytes),
            pendingDeliveryKeyHash = pendingDeliveryKeyHash?.let(::ImmutableBytes),
            pendingDeliveryKeyCreatedAtMillis = pendingDeliveryKeyCreatedAt,
            nextDeliveryKeyGeneration = nextDeliveryKeyGeneration,
            pendingDeliveryKeyGeneration = pendingDeliveryKeyGeneration,
        )

    override suspend fun getIdentityKey(): IdentityKeyStorage? {
        val entity = dao.getIdentityKey() ?: return null
        return IdentityKeyStorage(
            publicKey = ImmutableBytes(entity.publicKey),
            wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
            wrapIv = ImmutableBytes(entity.wrapIv),
            keyStoreAlias = entity.keyStoreAlias,
            createdAtMillis = entity.createdAtMillis,
        )
    }

    override suspend fun putIdentityKey(key: IdentityKeyStorage) {
        dao.insertIdentityKey(
            IdentityKeyEntity(
                id = 1,
                publicKey = key.publicKey.copyBytes(),
                wrappedPrivateKey = key.wrappedPrivateKey.copyBytes(),
                wrapIv = key.wrapIv.copyBytes(),
                keyStoreAlias = key.keyStoreAlias,
                createdAtMillis = key.createdAtMillis,
            ),
        )
    }

    override suspend fun getRegistrationId(): Int? = registrationIdDao.getRegistrationId()

    override suspend fun putRegistrationId(registrationId: Int) {
        registrationIdDao.putRegistrationId(RegistrationIdEntity(registrationId = registrationId))
    }

    @Suppress("LongMethod")
    override suspend fun putRegistrationKeySet(keys: RegistrationKeySetStorage) {
        roomDatabase.withTransaction {
            dao.insertIdentityKey(
                IdentityKeyEntity(
                    id = 1,
                    publicKey = keys.identityKey.publicKey.copyBytes(),
                    wrappedPrivateKey = keys.identityKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = keys.identityKey.wrapIv.copyBytes(),
                    keyStoreAlias = keys.identityKey.keyStoreAlias,
                    createdAtMillis = keys.identityKey.createdAtMillis,
                ),
            )
            registrationIdDao.putRegistrationId(
                RegistrationIdEntity(registrationId = keys.registrationId),
            )
            dao.retireActiveSignedPreKeys(keys.retiredAtMillis)
            dao.insertSignedPreKey(
                SignedPreKeyEntity(
                    preKeyId = keys.signedPreKey.preKeyId,
                    publicKey = keys.signedPreKey.publicKey.copyBytes(),
                    wrappedPrivateKey = keys.signedPreKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = keys.signedPreKey.wrapIv.copyBytes(),
                    signature = keys.signedPreKey.signature.copyBytes(),
                    createdAtMillis = keys.signedPreKey.createdAtMillis,
                    retiredAtMillis = null,
                ),
            )
            dao.retireActiveLastResortKyberPreKeys(keys.retiredAtMillis)
            dao.insertKyberPreKeys(
                keys.kyberPreKeys.map { key ->
                    KyberPreKeyEntity(
                        preKeyId = key.preKeyId,
                        publicKey = key.publicKey.copyBytes(),
                        wrappedPrivateKey = key.wrappedPrivateKey.copyBytes(),
                        wrapIv = key.wrapIv.copyBytes(),
                        signature = key.signature.copyBytes(),
                        role = key.role.ordinal,
                        uploaded = if (key.uploaded) 1 else 0,
                        createdAtMillis = key.createdAtMillis,
                        retiredAtMillis = null,
                    )
                },
            )
            dao.insertOneTimePreKeys(
                keys.oneTimePreKeys.map { key ->
                    OneTimePreKeyEntity(
                        preKeyId = key.preKeyId,
                        publicKey = key.publicKey.copyBytes(),
                        wrappedPrivateKey = key.wrappedPrivateKey.copyBytes(),
                        wrapIv = key.wrapIv.copyBytes(),
                        uploaded = if (key.uploaded) 1 else 0,
                    )
                },
            )
            dao.insertDeliveryKey(
                DeliveryKeyEntity(
                    id = 1,
                    keyBytes = keys.deliveryKey.copyBytes(),
                    createdAtMillis = keys.retiredAtMillis,
                ),
            )
            val currentAccountState = accountStateDao.get()
            accountStateDao.put(
                (
                    currentAccountState ?: AccountStateEntity(
                        mailboxId = null,
                        registrationState = RegistrationState.Unregistered.name,
                        nextSignedPreKeyId = 1,
                        nextOneTimePreKeyId = 1,
                        nextKyberPreKeyId = 1,
                        pendingDeliveryKey = null,
                        pendingDeliveryKeyHash = null,
                        pendingDeliveryKeyCreatedAt = null,
                    )
                ).copy(
                    mailboxId = keys.mailboxId,
                    registrationState = RegistrationState.Pending.name,
                    nextDeliveryKeyGeneration = 2,
                    pendingDeliveryKey = null,
                    pendingDeliveryKeyHash = null,
                    pendingDeliveryKeyCreatedAt = null,
                    pendingDeliveryKeyGeneration = null,
                ),
            )
        }
    }

    override suspend fun putSignedPreKey(preKey: SignedPreKeyStorage) {
        dao.insertSignedPreKey(
            SignedPreKeyEntity(
                preKeyId = preKey.preKeyId,
                publicKey = preKey.publicKey.copyBytes(),
                wrappedPrivateKey = preKey.wrappedPrivateKey.copyBytes(),
                wrapIv = preKey.wrapIv.copyBytes(),
                signature = preKey.signature.copyBytes(),
                createdAtMillis = preKey.createdAtMillis,
                retiredAtMillis = preKey.retiredAtMillis,
            ),
        )
    }

    override suspend fun getSignedPreKey(preKeyId: Int): SignedPreKeyStorage? =
        dao.getSignedPreKey(preKeyId)?.let { entity ->
            SignedPreKeyStorage(
                preKeyId = entity.preKeyId,
                publicKey = ImmutableBytes(entity.publicKey),
                wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
                wrapIv = ImmutableBytes(entity.wrapIv),
                signature = ImmutableBytes(entity.signature),
                createdAtMillis = entity.createdAtMillis,
                retiredAtMillis = entity.retiredAtMillis,
            )
        }

    override suspend fun getSignedPreKeys(): List<SignedPreKeyStorage> =
        dao.getSignedPreKeys().map { entity ->
            SignedPreKeyStorage(
                preKeyId = entity.preKeyId,
                publicKey = ImmutableBytes(entity.publicKey),
                wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
                wrapIv = ImmutableBytes(entity.wrapIv),
                signature = ImmutableBytes(entity.signature),
                createdAtMillis = entity.createdAtMillis,
                retiredAtMillis = entity.retiredAtMillis,
            )
        }

    override suspend fun replaceLastResortKyberPreKey(
        preKey: KyberPreKeyStorage,
        retiredAtMillis: Long,
    ) {
        val entity =
            KyberPreKeyEntity(
                preKeyId = preKey.preKeyId,
                publicKey = preKey.publicKey.copyBytes(),
                wrappedPrivateKey = preKey.wrappedPrivateKey.copyBytes(),
                wrapIv = preKey.wrapIv.copyBytes(),
                signature = preKey.signature.copyBytes(),
                role = KyberPreKeyRole.LastResort.ordinal,
                uploaded = if (preKey.uploaded) 1 else 0,
                createdAtMillis = preKey.createdAtMillis,
                retiredAtMillis = null,
            )
        dao.replaceLastResortKyberPreKey(entity, retiredAtMillis)
    }

    override suspend fun putOneTimeKyberPreKeys(preKeys: List<KyberPreKeyStorage>) {
        dao.insertOneTimeKyberPreKeys(
            preKeys.map { preKey ->
                KyberPreKeyEntity(
                    preKeyId = preKey.preKeyId,
                    publicKey = preKey.publicKey.copyBytes(),
                    wrappedPrivateKey = preKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = preKey.wrapIv.copyBytes(),
                    signature = preKey.signature.copyBytes(),
                    role = KyberPreKeyRole.OneTime.ordinal,
                    uploaded = if (preKey.uploaded) 1 else 0,
                    createdAtMillis = preKey.createdAtMillis,
                    retiredAtMillis = null,
                )
            },
        )
    }

    override suspend fun putOneTimePreKeys(preKeys: List<OneTimePreKeyStorage>) {
        dao.insertOneTimePreKeys(
            preKeys.map { preKey ->
                OneTimePreKeyEntity(
                    preKeyId = preKey.preKeyId,
                    publicKey = preKey.publicKey.copyBytes(),
                    wrappedPrivateKey = preKey.wrappedPrivateKey.copyBytes(),
                    wrapIv = preKey.wrapIv.copyBytes(),
                    uploaded = if (preKey.uploaded) 1 else 0,
                )
            },
        )
    }

    override suspend fun getOneTimePreKeys(): List<OneTimePreKeyStorage> =
        dao.getOneTimePreKeys().map { entity ->
            OneTimePreKeyStorage(
                preKeyId = entity.preKeyId,
                publicKey = ImmutableBytes(entity.publicKey),
                wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
                wrapIv = ImmutableBytes(entity.wrapIv),
                uploaded = entity.uploaded != 0,
            )
        }

    override suspend fun getOneTimePreKey(preKeyId: Int): OneTimePreKeyStorage? {
        val entity = dao.getOneTimePreKey(preKeyId) ?: return null
        return OneTimePreKeyStorage(
            preKeyId = entity.preKeyId,
            publicKey = ImmutableBytes(entity.publicKey),
            wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
            wrapIv = ImmutableBytes(entity.wrapIv),
            uploaded = entity.uploaded != 0,
        )
    }

    override suspend fun getKyberPreKey(preKeyId: Int): KyberPreKeyStorage? {
        val entity = dao.getKyberPreKey(preKeyId) ?: return null
        return KyberPreKeyStorage(
            preKeyId = entity.preKeyId,
            publicKey = ImmutableBytes(entity.publicKey),
            wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
            wrapIv = ImmutableBytes(entity.wrapIv),
            signature = ImmutableBytes(entity.signature),
            role = KyberPreKeyRole.entries[entity.role],
            uploaded = entity.uploaded != 0,
            createdAtMillis = entity.createdAtMillis,
            retiredAtMillis = entity.retiredAtMillis,
        )
    }

    override suspend fun getKyberPreKeys(): List<KyberPreKeyStorage> =
        dao.getKyberPreKeys().map { entity ->
            KyberPreKeyStorage(
                preKeyId = entity.preKeyId,
                publicKey = ImmutableBytes(entity.publicKey),
                wrappedPrivateKey = ImmutableBytes(entity.wrappedPrivateKey),
                wrapIv = ImmutableBytes(entity.wrapIv),
                signature = ImmutableBytes(entity.signature),
                role = KyberPreKeyRole.entries[entity.role],
                uploaded = entity.uploaded != 0,
                createdAtMillis = entity.createdAtMillis,
                retiredAtMillis = entity.retiredAtMillis,
            )
        }

    override suspend fun getDeliveryKey(): DeliveryKeyStorage? {
        val entity = dao.getDeliveryKey() ?: return null
        return DeliveryKeyStorage(
            keyBytes = ImmutableBytes(entity.keyBytes),
            createdAtMillis = entity.createdAtMillis,
        )
    }

    override suspend fun putDeliveryKey(key: DeliveryKeyStorage) {
        dao.insertDeliveryKey(
            DeliveryKeyEntity(
                id = 1,
                keyBytes = key.keyBytes.copyBytes(),
                createdAtMillis = key.createdAtMillis,
            ),
        )
    }

    override suspend fun getSenderCertificate(): SenderCertificateStorage? {
        val entity = dao.getSenderCertificate() ?: return null
        return SenderCertificateStorage(
            certificate = ImmutableBytes(entity.certificate),
            expiresAtMillis = entity.expiresAtMillis,
        )
    }

    override suspend fun putSenderCertificate(certificate: SenderCertificateStorage) {
        dao.insertSenderCertificate(
            SenderCertificateEntity(
                id = 1,
                certificate = certificate.certificate.copyBytes(),
                expiresAtMillis = certificate.expiresAtMillis,
            ),
        )
    }

    override suspend fun deleteOneTimePreKey(preKeyId: Int) {
        dao.deleteOneTimePreKey(preKeyId)
    }

    override suspend fun deleteOneTimeKyberPreKey(preKeyId: Int) {
        dao.deleteOneTimeKyberPreKey(preKeyId)
    }

    override suspend fun purgeRetiredKyberPreKeys(retiredBeforeMillis: Long): Int =
        dao.purgeRetiredKyberPreKeys(retiredBeforeMillis)

    override suspend fun purgeRetiredSignedPreKeys(retiredBeforeMillis: Long): Int =
        dao.purgeRetiredSignedPreKeys(retiredBeforeMillis)
}

internal class SessionStoreImpl(
    private val dao: SessionDao,
) : LocalSessionStore {
    override suspend fun getSession(contactId: ContactId): SignalSessionStorage? {
        val entity = dao.getSession(contactId.value) ?: return null
        return SignalSessionStorage(
            contactId = ContactId(entity.contactId),
            recordBlob = ImmutableBytes(entity.recordBlob),
            recordIv = ImmutableBytes(entity.recordIv),
            recordVersion = entity.recordVersion,
            updatedAtMillis = entity.updatedAtMillis,
            sessionRevision = entity.sessionRevision,
        )
    }

    override suspend fun getSessions(): List<SignalSessionStorage> =
        dao.getSessions().map { entity ->
            SignalSessionStorage(
                contactId = ContactId(entity.contactId),
                recordBlob = ImmutableBytes(entity.recordBlob),
                recordIv = ImmutableBytes(entity.recordIv),
                recordVersion = entity.recordVersion,
                updatedAtMillis = entity.updatedAtMillis,
                sessionRevision = entity.sessionRevision,
            )
        }

    override suspend fun putSession(session: SignalSessionStorage) {
        dao.insertSession(
            SignalSessionEntity(
                contactId = session.contactId.value,
                recordBlob = session.recordBlob.copyBytes(),
                recordIv = session.recordIv.copyBytes(),
                recordVersion = session.recordVersion,
                updatedAtMillis = session.updatedAtMillis,
                sessionRevision = session.sessionRevision,
            ),
        )
    }
}

internal class ContactStoreImpl(
    private val roomDatabase: RoomValenceDatabase,
    private val dao: ContactDao,
    private val sessionDao: SessionDao,
    private val conversationDao: ConversationDao,
    private val outboxDao: OutboxDao,
    private val mapper: ContactEntityMapper,
    private val conversationMapper: ConversationEntityMapper,
    private val directoryMapper: ContactDirectoryEntryMapper,
    private val pendingSenderSessionDao: PendingSenderSessionDao,
    private val clock: Clock,
) : LocalContactStore {
    override fun observeContacts(): Flow<List<Contact>> =
        dao.observeContacts().map { list -> list.map { mapper.toDomain(it) } }

    override fun observeDirectory(): Flow<List<ContactDirectoryEntry>> =
        dao.observeDirectory().map(directoryMapper::toDomain)

    override fun observeBlockedContacts(): Flow<List<Contact>> =
        dao.observeBlockedContacts().map { list -> list.map { mapper.toDomain(it) } }

    override fun observeContact(contactId: ContactId): Flow<Contact?> =
        dao.observeContact(contactId.value).map { it?.let(mapper::toDomain) }

    override suspend fun getContact(contactId: ContactId): Contact? =
        dao.getContact(contactId.value)?.let { mapper.toDomain(it) }

    override suspend fun updateDisplayName(
        contactId: ContactId,
        newName: String,
    ): ContactStoreMutationResult =
        if (dao.updateDisplayName(contactId.value, newName) == 1) {
            ContactStoreMutationResult.Updated
        } else {
            ContactStoreMutationResult.NotFound
        }

    override suspend fun getSecurityByMailboxId(mailboxId: String): ContactSecurityStorage? {
        val entity = dao.getContactByMailboxId(mailboxId) ?: return null
        return mapper.toSecurityStorage(entity)
    }

    override suspend fun getSecurityByContactId(contactId: ContactId): ContactSecurityStorage? =
        dao.getContact(contactId.value)?.let(mapper::toSecurityStorage)

    override suspend fun getAllSecurity(): List<ContactSecurityStorage> =
        dao.getAllContacts().map(mapper::toSecurityStorage)

    override suspend fun putContact(
        contact: Contact,
        keys: ContactKeyStorage,
    ) {
        dao.insertContact(mapper.toEntity(contact, keys))
    }

    override suspend fun insertPendingContact(
        contact: Contact,
        keys: ContactKeyStorage,
    ): ContactInsertResult =
        if (dao.insertContactIfAbsent(mapper.toEntity(contact, keys)) == -1L) {
            ContactInsertResult.Duplicate
        } else {
            ContactInsertResult.Inserted
        }

    override suspend fun commitSessionSetup(
        contactId: ContactId,
        session: SignalSessionStorage,
        identityKey: ImmutableBytes,
        conversation: Conversation,
    ): ContactSessionCommitResult =
        roomDatabase.withTransaction {
            val contact =
                dao.getContact(contactId.value) ?: return@withTransaction ContactSessionCommitResult.UnknownContact
            if (mapper.toContactTrustState(contact.trustState) == ContactTrustState.CHANGED) {
                return@withTransaction ContactSessionCommitResult.Blocked
            }
            if (sessionDao.getSession(contactId.value) != null) {
                return@withTransaction ContactSessionCommitResult.AlreadyEstablished
            }
            val pinnedIdentity = contact.identityKey
            if (pinnedIdentity != null && !pinnedIdentity.contentEquals(identityKey.copyBytes())) {
                return@withTransaction ContactSessionCommitResult.IdentityChanged
            }
            if (pinnedIdentity == null) {
                val updated =
                    dao.pinFirstIdentity(
                        contactId = contactId.value,
                        identityKey = identityKey.copyBytes(),
                        trustState = mapper.toStorageValue(ContactTrustState.TOFU),
                        pendingState = mapper.toStorageValue(ContactTrustState.PENDING_TOFU),
                    )
                if (updated != 1) return@withTransaction ContactSessionCommitResult.IdentityChanged
            }
            sessionDao.insertSessionNew(
                SignalSessionEntity(
                    contactId = session.contactId.value,
                    recordBlob = session.recordBlob.copyBytes(),
                    recordIv = session.recordIv.copyBytes(),
                    recordVersion = session.recordVersion,
                    updatedAtMillis = session.updatedAtMillis,
                    sessionRevision = 0,
                ),
            )
            pendingSenderSessionDao.delete(contact.mailboxId)
            if (conversationDao.getConversationByContactId(contactId.value) == null) {
                conversationDao.insertConversationNew(conversationMapper.toEntity(conversation))
            }
            ContactSessionCommitResult.Committed
        }

    override suspend fun commitControlSessionSetup(
        contactId: ContactId,
        session: SignalSessionStorage,
        identityKey: ImmutableBytes,
    ): ContactSessionCommitResult =
        roomDatabase.withTransaction {
            val contact =
                dao.getContact(contactId.value) ?: return@withTransaction ContactSessionCommitResult.UnknownContact
            if (contact.blocked == 1 || mapper.toContactTrustState(contact.trustState) == ContactTrustState.CHANGED) {
                return@withTransaction ContactSessionCommitResult.Blocked
            }
            if (sessionDao.getSession(contactId.value) != null) {
                return@withTransaction ContactSessionCommitResult.AlreadyEstablished
            }
            val pinnedIdentity = contact.identityKey
            if (pinnedIdentity != null && !pinnedIdentity.contentEquals(identityKey.copyBytes())) {
                return@withTransaction ContactSessionCommitResult.IdentityChanged
            }
            if (pinnedIdentity == null) {
                val updated =
                    dao.pinFirstIdentity(
                        contactId = contactId.value,
                        identityKey = identityKey.copyBytes(),
                        trustState = mapper.toStorageValue(ContactTrustState.TOFU),
                        pendingState = mapper.toStorageValue(ContactTrustState.PENDING_TOFU),
                    )
                if (updated != 1) return@withTransaction ContactSessionCommitResult.IdentityChanged
            }
            sessionDao.insertSessionNew(
                SignalSessionEntity(
                    contactId = session.contactId.value,
                    recordBlob = session.recordBlob.copyBytes(),
                    recordIv = session.recordIv.copyBytes(),
                    recordVersion = session.recordVersion,
                    updatedAtMillis = session.updatedAtMillis,
                    sessionRevision = 0,
                ),
            )
            pendingSenderSessionDao.delete(contact.mailboxId)
            ContactSessionCommitResult.Committed
        }

    override suspend fun recordPendingIdentity(
        contactId: ContactId,
        identityKey: ImmutableBytes,
    ): ContactIdentityUpdateResult =
        roomDatabase.withTransaction {
            val contact =
                dao.getContact(contactId.value) ?: return@withTransaction ContactIdentityUpdateResult.UnknownContact
            if (mapper.toContactTrustState(contact.trustState) == ContactTrustState.CHANGED) {
                return@withTransaction ContactIdentityUpdateResult.AlreadyChanged
            }
            val identity = contact.identityKey ?: return@withTransaction ContactIdentityUpdateResult.IdentityNotPinned
            if (identity.contentEquals(identityKey.copyBytes())) {
                return@withTransaction ContactIdentityUpdateResult.IdentityUnchanged
            }
            val updated =
                dao.markIdentityChanged(
                    contactId.value,
                    identityKey.copyBytes(),
                    mapper.toStorageValue(ContactTrustState.CHANGED),
                )
            if (updated == 1) {
                outboxDao.pauseForIdentityChange(contactId.value)
                ContactIdentityUpdateResult.Recorded
            } else {
                ContactIdentityUpdateResult.AlreadyChanged
            }
        }

    override suspend fun confirmPendingIdentity(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        trustState: ContactTrustState,
        safetyNumberHash: ImmutableBytes?,
        nowMillis: Long,
    ): ContactIdentityConfirmationStoreResult =
        confirmPendingIdentityInternal(
            contactId,
            expectedIdentityKey,
            trustState,
            safetyNumberHash,
            nowMillis,
            null,
        )

    override suspend fun confirmPendingIdentityWithRotationControl(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        trustState: ContactTrustState,
        safetyNumberHash: ImmutableBytes?,
        nowMillis: Long,
        replacementControl: ControlOutboxEnqueue?,
    ): ContactIdentityConfirmationStoreResult =
        confirmPendingIdentityInternal(
            contactId,
            expectedIdentityKey,
            trustState,
            safetyNumberHash,
            nowMillis,
            replacementControl,
        )

    private suspend fun confirmPendingIdentityInternal(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        trustState: ContactTrustState,
        safetyNumberHash: ImmutableBytes?,
        nowMillis: Long,
        replacementControl: ControlOutboxEnqueue?,
    ): ContactIdentityConfirmationStoreResult =
        try {
            roomDatabase.withTransaction {
                confirmPendingIdentityInTransaction(
                    contactId,
                    expectedIdentityKey,
                    trustState,
                    safetyNumberHash,
                    nowMillis,
                    replacementControl,
                )
            }
        } catch (_: IdentityControlReplacementFailure) {
            ContactIdentityConfirmationStoreResult.PersistenceFailure
        }

    @Suppress("ReturnCount")
    private suspend fun confirmPendingIdentityInTransaction(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        trustState: ContactTrustState,
        safetyNumberHash: ImmutableBytes?,
        nowMillis: Long,
        replacementControl: ControlOutboxEnqueue?,
    ): ContactIdentityConfirmationStoreResult {
        val contact = dao.getContact(contactId.value) ?: return ContactIdentityConfirmationStoreResult.UnknownContact
        if (!contact.hasPendingIdentityChange()) return ContactIdentityConfirmationStoreResult.NoPendingIdentity
        val pausedControls = pausedRotationControls(contact, nowMillis)
        if (pausedControls.isNotEmpty() && !replacementControl.matches(contactId)) {
            return ContactIdentityConfirmationStoreResult.PersistenceFailure
        }
        val updated =
            dao.promotePendingIdentity(
                contactId = contactId.value,
                expectedIdentityKey = expectedIdentityKey.copyBytes(),
                trustState = mapper.toStorageValue(trustState),
                safetyNumberHash = safetyNumberHash?.copyBytes(),
                changedState = mapper.toStorageValue(ContactTrustState.CHANGED),
            )
        if (updated != 1) return ContactIdentityConfirmationStoreResult.NoPendingIdentity
        sessionDao.deleteSession(contactId.value)
        outboxDao.resumeAfterIdentityConfirmation(contactId.value, nowMillis)
        if (pausedControls.isNotEmpty()) {
            replacePausedRotationControls(
                contact,
                pausedControls,
                replacementControl,
                nowMillis,
            )
        }
        return ContactIdentityConfirmationStoreResult.Confirmed
    }

    private suspend fun pausedRotationControls(
        contact: ContactEntity,
        nowMillis: Long,
    ): List<ControlOutboxEntity> =
        if (contact.blocked == 0) {
            roomDatabase.controlOutboxDao().getPausedRotationControls(contact.contactId, nowMillis)
        } else {
            emptyList()
        }

    private suspend fun replacePausedRotationControls(
        contact: ContactEntity,
        pausedControls: List<ControlOutboxEntity>,
        replacementControl: ControlOutboxEnqueue?,
        nowMillis: Long,
    ) {
        val controlDao = roomDatabase.controlOutboxDao()
        if (controlDao.deletePausedRotationControls(contact.contactId, nowMillis) != pausedControls.size) {
            throw IdentityControlReplacementFailure()
        }
        val replacement = checkNotNull(replacementControl)
        if (
            controlDao.insert(
                ControlOutboxEntity(
                    controlId = replacement.controlId,
                    contactId = replacement.contactId.value,
                    controlKind = replacement.controlKind,
                    generation = replacement.generation,
                    payloadBlob = replacement.payloadBlob.copyBytes(),
                    envelopeBlob = null,
                    state = ControlOutboxState.READY.storageValue,
                    attemptCount = 0,
                    nextAttemptAtMillis = replacement.nextAttemptAtMillis,
                    expiresAtMillis = replacement.expiresAtMillis,
                    lastErrorCode = null,
                ),
            ) == -1L
        ) {
            throw IdentityControlReplacementFailure()
        }
    }

    private fun ContactEntity.hasPendingIdentityChange(): Boolean =
        mapper.toContactTrustState(trustState) == ContactTrustState.CHANGED && pendingIdentityKey != null

    private fun ControlOutboxEnqueue?.matches(contactId: ContactId): Boolean =
        this != null && this.contactId == contactId && controlKind == "delivery_key_rotation"

    override suspend fun verifyTofuSafetyNumber(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        safetyNumberHash: ImmutableBytes,
    ): ContactSafetyNumberVerificationStoreResult =
        roomDatabase.withTransaction {
            val contact =
                dao.getContact(contactId.value)
                    ?: return@withTransaction ContactSafetyNumberVerificationStoreResult.UnknownContact
            if (mapper.toContactTrustState(contact.trustState) != ContactTrustState.TOFU) {
                return@withTransaction ContactSafetyNumberVerificationStoreResult.NotTofu
            }
            if (contact.identityKey?.contentEquals(expectedIdentityKey.copyBytes()) != true) {
                return@withTransaction ContactSafetyNumberVerificationStoreResult.IdentityChanged
            }
            val updated =
                dao.verifyTofuIdentity(
                    contactId = contactId.value,
                    expectedIdentityKey = expectedIdentityKey.copyBytes(),
                    safetyNumberHash = safetyNumberHash.copyBytes(),
                    tofuState = mapper.toStorageValue(ContactTrustState.TOFU),
                    verifiedState = mapper.toStorageValue(ContactTrustState.VERIFIED),
                )
            if (updated == 1) {
                ContactSafetyNumberVerificationStoreResult.Verified
            } else {
                ContactSafetyNumberVerificationStoreResult.IdentityChanged
            }
        }

    override suspend fun verifySafetyNumber(
        contactId: ContactId,
        expectedIdentityKey: ImmutableBytes,
        safetyNumberHash: ImmutableBytes,
    ): ContactSafetyNumberVerificationStoreResult =
        roomDatabase.withTransaction {
            val contact =
                dao.getContact(contactId.value)
                    ?: return@withTransaction ContactSafetyNumberVerificationStoreResult.UnknownContact
            val trustState = mapper.toContactTrustState(contact.trustState)
            if (trustState != ContactTrustState.TOFU && trustState != ContactTrustState.VERIFIED) {
                return@withTransaction ContactSafetyNumberVerificationStoreResult.NotTofu
            }
            if (contact.identityKey?.contentEquals(expectedIdentityKey.copyBytes()) != true) {
                return@withTransaction ContactSafetyNumberVerificationStoreResult.IdentityChanged
            }
            val updated =
                dao.verifyIdentity(
                    contactId = contactId.value,
                    expectedIdentityKey = expectedIdentityKey.copyBytes(),
                    safetyNumberHash = safetyNumberHash.copyBytes(),
                    tofuState = mapper.toStorageValue(ContactTrustState.TOFU),
                    verifiedState = mapper.toStorageValue(ContactTrustState.VERIFIED),
                )
            if (updated == 1) {
                ContactSafetyNumberVerificationStoreResult.Verified
            } else {
                ContactSafetyNumberVerificationStoreResult.IdentityChanged
            }
        }

    override suspend fun updateDeliveryKeyAndResumeOutbox(
        contactId: ContactId,
        deliveryKey: ImmutableBytes,
        nowMillis: Long,
        displayNameOverride: String?,
        acceptedGeneration: Long?,
    ): ContactDeliveryKeyUpdateResult =
        roomDatabase.withTransaction {
            val updated =
                dao.updateDeliveryKey(
                    contactId.value,
                    deliveryKey.copyBytes(),
                    displayNameOverride,
                    acceptedGeneration,
                )
            if (updated == 0) {
                ContactDeliveryKeyUpdateResult.UnknownContact
            } else {
                val resumedOutboxCount = outboxDao.resumeDeliveryKeyPausedForContact(contactId.value, nowMillis)
                roomDatabase.controlOutboxDao().resumeDeliveryKeyPaused(contactId.value, nowMillis)
                ContactDeliveryKeyUpdateResult.Updated(resumedOutboxCount)
            }
        }

    override suspend fun setBlocked(
        contactId: ContactId,
        blocked: Boolean,
    ): ContactStoreMutationResult =
        roomDatabase.withTransaction {
            val contact = dao.getContact(contactId.value) ?: return@withTransaction ContactStoreMutationResult.NotFound
            dao.setBlocked(contactId.value, blocked)
            if (blocked || contact.blocked == 1) {
                outboxDao.failAndDeleteForContact(contactId.value)
                roomDatabase.controlOutboxDao().deleteForContact(contactId.value)
            }
            if (blocked) {
                roomDatabase.notificationOutboxDao().deleteForContact(contactId.value)
            }
            ContactStoreMutationResult.Updated
        }

    override suspend fun setFavorite(
        contactId: ContactId,
        favorite: Boolean,
    ): ContactStoreMutationResult =
        if (dao.setFavorite(contactId.value, favorite) == 1) {
            ContactStoreMutationResult.Updated
        } else {
            ContactStoreMutationResult.NotFound
        }

    override suspend fun deleteContact(contactId: ContactId): ContactStoreMutationResult =
        roomDatabase.withTransaction {
            val contact = dao.getContact(contactId.value) ?: return@withTransaction ContactStoreMutationResult.NotFound
            val session = sessionDao.getSession(contactId.value)
            val identityKey = contact.identityKey
            val retainSession =
                contact.blocked == 0 &&
                    mapper.toContactTrustState(contact.trustState) != ContactTrustState.CHANGED
            if (retainSession && identityKey != null && session != null) {
                val nowMillis = clock.nowMillis()
                pendingSenderSessionDao.put(
                    PendingSenderSessionEntity(
                        senderMailboxId = contact.mailboxId,
                        verifiedIdentityKey = identityKey,
                        recordBlob = session.recordBlob,
                        recordIv = session.recordIv,
                        recordVersion = session.recordVersion,
                        sessionRevision = session.sessionRevision,
                        updatedAtMillis = nowMillis,
                        expiresAtMillis = nowMillis + MESSAGE_REQUEST_RETENTION_MILLIS,
                    ),
                )
            }
            check(dao.deleteContact(contactId.value) == 1) { "Contact deletion failed" }
            ContactStoreMutationResult.Updated
        }
}

internal class ConversationStoreImpl(
    private val roomDatabase: RoomValenceDatabase,
    private val dao: ConversationDao,
    private val messageDao: MessageDao,
    private val mapper: ConversationEntityMapper,
    private val summaryMapper: ConversationSummaryMapper,
) : LocalConversationStore {
    override fun observeConversations(): Flow<List<Conversation>> =
        dao.observeConversations().map { list -> list.map { mapper.toDomain(it) } }

    override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> =
        dao.observeConversation(conversationId.value).map { it?.let { mapper.toDomain(it) } }

    override fun observeConversationByContactId(contactId: ContactId): Flow<Conversation?> =
        dao.observeConversationByContactId(contactId.value).map { it?.let(mapper::toDomain) }

    override fun observeHasStaleDeliveryKey(contactId: ContactId): Flow<Boolean> =
        dao.observeHasStaleDeliveryKey(contactId.value)

    override fun observeSummaries() = dao.observeSummaries().map { rows -> rows.map(summaryMapper::toDomain) }

    override suspend fun putConversation(conversation: Conversation) {
        dao.insertConversation(mapper.toEntity(conversation))
    }

    override suspend fun setPinned(
        conversationId: ConversationId,
        pinned: Boolean,
    ): ConversationStoreMutationResult =
        if (dao.setPinned(conversationId.value, pinned) == 1) {
            ConversationStoreMutationResult.Updated
        } else {
            ConversationStoreMutationResult.NotFound
        }

    override suspend fun setMutedUntil(
        conversationId: ConversationId,
        mutedUntilMillis: Long?,
    ): ConversationStoreMutationResult =
        if (dao.setMutedUntil(conversationId.value, mutedUntilMillis) == 1) {
            ConversationStoreMutationResult.Updated
        } else {
            ConversationStoreMutationResult.NotFound
        }

    override suspend fun deleteConversation(conversationId: ConversationId): ConversationStoreMutationResult =
        roomDatabase.withTransaction {
            if (dao.deleteConversation(conversationId.value) == 1) {
                ConversationStoreMutationResult.Updated
            } else {
                ConversationStoreMutationResult.NotFound
            }
        }
}

internal class MessageStoreImpl(
    private val roomDatabase: RoomValenceDatabase,
    private val messageMapper: MessageEntityMapper,
    private val attachmentStore: AttachmentStoreImpl,
) : LocalMessageStore {
    @Suppress("LongMethod")
    override suspend fun enqueue(
        contactId: ContactId,
        message: Message,
    ): MessageEnqueueResult {
        require(message.direction == MessageDirection.Outbound) {
            "Only outbound messages can be enqueued"
        }
        return roomDatabase.withTransaction {
            val contact =
                roomDatabase.contactDao().getContact(contactId.value)
                    ?: return@withTransaction MessageEnqueueResult.Failed(MessageEnqueueFailure.UnknownContact)
            if (contact.blocked == 1) {
                return@withTransaction MessageEnqueueResult.Failed(MessageEnqueueFailure.BlockedContact)
            }
            if (roomDatabase.messageDao().getMessage(message.id.value) != null) {
                return@withTransaction MessageEnqueueResult.Failed(MessageEnqueueFailure.Persistence)
            }
            val conversationDao = roomDatabase.conversationDao()
            val existingConversation = conversationDao.getConversationByContactId(contactId.value)
            val conversationId =
                existingConversation?.conversationId ?: message.conversationId.value
            if (existingConversation == null) {
                conversationDao.insertConversationIfAbsent(
                    ConversationEntity(
                        conversationId = conversationId,
                        contactId = contactId.value,
                        lastMessageId = null,
                        lastMessageAtMillis = null,
                        unreadCount = 0,
                        pinned = 0,
                        mutedUntilMillis = null,
                    ),
                )
            }
            val actualConversation =
                conversationDao.getConversationByContactId(contactId.value)
                    ?: error("Conversation creation failed")
            val persistedMessage = message.copy(conversationId = ConversationId(actualConversation.conversationId))
            val entity = messageMapper.toEntity(persistedMessage)
            val expiresAtMillis = persistedMessage.createdAtMillis + TimeUnit.DAYS.toMillis(30)
            val insertedRowId = roomDatabase.messageDao().insertMessage(entity)
            check(insertedRowId != -1L) { "Message insertion failed" }
            attachmentStore.insertForMessage(
                persistedMessage.id,
                persistedMessage.attachments,
                AttachmentTransferState.UPLOADED,
                persistedMessage.localAttachments,
            )
            roomDatabase.outboxDao().insertOutbox(
                OutboxEntity(
                    messageId = persistedMessage.id.value,
                    envelopeBlob = null,
                    attemptCount = 0,
                    nextAttemptAtMillis = persistedMessage.sentAtMillis,
                    state =
                        if (contact.trustState == ContactTrustState.CHANGED.ordinal) {
                            OutboxState.PausedIdentityChanged.ordinal
                        } else {
                            OutboxState.Ready.ordinal
                        },
                    expiresAtMillis = expiresAtMillis,
                    lastErrorCode = null,
                ),
            )
            check(
                conversationDao.updateSummary(
                    conversationId = actualConversation.conversationId,
                    lastMessageId = persistedMessage.id.value,
                    lastMessageAtMillis = persistedMessage.sentAtMillis,
                    unreadDelta = 0,
                ) == 1,
            ) { "Conversation summary update failed" }
            MessageEnqueueResult.Enqueued(persistedMessage)
        }
    }

    override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> =
        roomDatabase.messageDao().observeMessagesWithAttachments(conversationId.value).map { list ->
            list.map { row ->
                val storedAttachments = row.attachments.map(attachmentStore::toStoredAttachment)
                messageMapper.toDomain(
                    row.message,
                    storedAttachments.map { it.reference },
                    storedAttachments.map(attachmentStore::toLocalState),
                )
            }
        }

    override suspend fun getMessage(messageId: MessageId): Message? =
        roomDatabase.messageDao().getMessageWithAttachments(messageId.value)?.let { row ->
            val storedAttachments = row.attachments.map(attachmentStore::toStoredAttachment)
            messageMapper.toDomain(
                row.message,
                storedAttachments.map { it.reference },
                storedAttachments.map(attachmentStore::toLocalState),
            )
        }

    override suspend fun deleteMessageLocally(messageId: MessageId): MessageDeletionResult {
        val deletion =
            roomDatabase.withTransaction {
                val messageDao = roomDatabase.messageDao()
                val message =
                    messageDao.getMessage(messageId.value)
                        ?: return@withTransaction null
                val conversationDao = roomDatabase.conversationDao()
                val conversation =
                    conversationDao.getConversation(message.conversationId)
                        ?: return@withTransaction null
                val unreadDelta =
                    if (
                        message.direction == MessageDirection.Inbound.ordinal &&
                        message.status != MessageStatus.Read.ordinal
                    ) {
                        -1
                    } else {
                        0
                    }
                val localPaths = roomDatabase.attachmentDao().getLocalPaths(messageId.value)
                check(messageDao.deleteMessage(messageId.value) == 1) { "Message deletion failed" }
                val latest = messageDao.getLatestMessage(conversation.conversationId)
                check(
                    conversationDao.updateSummaryAfterMessageDeletion(
                        conversationId = conversation.conversationId,
                        lastMessageId = latest?.messageId,
                        lastMessageAtMillis = latest?.sentAtMillis,
                        unreadDelta = unreadDelta,
                    ) == 1,
                ) { "Conversation summary update failed" }
                MessageDeletionResult.Deleted to localPaths
            }
        if (deletion == null) return MessageDeletionResult.NotFound
        attachmentStore.deleteCachedFiles(deletion.second)
        return deletion.first
    }

    @Suppress("MagicNumber")
    override suspend fun retryMessage(
        messageId: MessageId,
        nowMillis: Long,
    ): MessageRetryResult =
        roomDatabase.withTransaction {
            val messageDao = roomDatabase.messageDao()
            val message = messageDao.getMessage(messageId.value) ?: return@withTransaction MessageRetryResult.NotFound
            if (message.status != MessageStatus.Failed.ordinal) {
                return@withTransaction MessageRetryResult.NotFailed
            }
            val conversation =
                roomDatabase.conversationDao().getConversation(message.conversationId)
                    ?: return@withTransaction MessageRetryResult.PersistenceFailure
            val contact =
                roomDatabase.contactDao().getContact(conversation.contactId)
                    ?: return@withTransaction MessageRetryResult.PersistenceFailure
            if (contact.blocked == 1) return@withTransaction MessageRetryResult.BlockedContact
            val updated =
                messageDao.retryFailedMessage(
                    messageId = messageId.value,
                    failedStatus = MessageStatus.Failed.ordinal,
                    pendingStatus = MessageStatus.Pending.ordinal,
                )
            if (updated != 1) return@withTransaction MessageRetryResult.NotFailed
            roomDatabase.outboxDao().insertOutbox(
                OutboxEntity(
                    messageId = message.messageId,
                    envelopeBlob = null,
                    attemptCount = 0,
                    nextAttemptAtMillis = nowMillis,
                    state = OutboxState.Ready.ordinal,
                    expiresAtMillis = nowMillis + TimeUnit.DAYS.toMillis(30),
                    lastErrorCode = null,
                ),
            )
            MessageRetryResult.Retried(
                messageMapper.toDomain(message.copy(status = MessageStatus.Pending.ordinal)),
            )
        }

    override suspend fun markConversationRead(conversationId: ConversationId): Boolean =
        roomDatabase.withTransaction {
            if (roomDatabase.conversationDao().getConversation(conversationId.value) == null) {
                return@withTransaction false
            }
            roomDatabase.conversationDao().clearUnreadCount(conversationId.value)
            roomDatabase.messageDao().markInboundRead(
                conversationId = conversationId.value,
                inboundDirection = MessageDirection.Inbound.ordinal,
                readStatus = MessageStatus.Read.ordinal,
            )
            roomDatabase.notificationOutboxDao().deleteForConversation(conversationId.value)
            true
        }

    @Suppress("LongMethod", "CyclomaticComplexMethod", "ComplexCondition")
    override suspend fun commitInbound(commit: InboundMessageCommit): InboundCommitResult {
        require(commit.message == null || commit.message.direction == MessageDirection.Inbound) {
            "commitInbound requires an inbound message"
        }
        require(commit.control == null || commit.message == null) {
            "Inbound controls cannot create visible messages"
        }
        require(commit.deliveryReceiptCandidate == null || (commit.message != null && commit.control == null)) {
            "Delivery receipts require a non-control inbound message"
        }

        return roomDatabase.withTransaction {
            val inboundDao = roomDatabase.inboundDao()
            val cursor = roomDatabase.syncCursorDao().getLastConfirmedSeq() ?: 0
            val replayingQuarantined =
                commit.allowSettledReplay &&
                    commit.quarantinedServerSeq == commit.serverSeq &&
                    inboundDao.getQuarantine(commit.serverSeq) != null
            if (
                !replayingQuarantined &&
                (
                    commit.serverSeq <= cursor ||
                        inboundDao.getDisposition(commit.serverSeq) != null ||
                        roomDatabase.messageDao().getMessageByServerSeq(commit.serverSeq) != null
                )
            ) {
                return@withTransaction InboundCommitResult.AlreadySettled(cursor)
            }
            val contact =
                roomDatabase.contactDao().getContact(commit.contactId.value)
                    ?: return@withTransaction InboundCommitResult.UnknownContact
            val blocked = contact.blocked == 1
            if (commit.disposition == InboundDisposition.Blocked && !blocked) {
                return@withTransaction InboundCommitResult.NotBlocked
            }
            if (!blocked && contact.trustState == ContactTrustState.CHANGED.ordinal) {
                return@withTransaction InboundCommitResult.IdentityChanged
            }
            val pinnedIdentity = contact.identityKey
            if (!blocked && pinnedIdentity != null && !pinnedIdentity.contentEquals(commit.identityKey.copyBytes())) {
                return@withTransaction InboundCommitResult.IdentityChanged
            }
            val storedSession = roomDatabase.sessionDao().getSession(commit.contactId.value)
            if (
                (commit.expectedSessionRevision == null && storedSession != null) ||
                (
                    commit.expectedSessionRevision != null &&
                        storedSession?.sessionRevision != commit.expectedSessionRevision
                )
            ) {
                return@withTransaction InboundCommitResult.SessionConflict
            }
            if (
                commit.consumedOneTimePreKeyId?.let {
                    roomDatabase.keyDao().getOneTimePreKey(it) == null
                } == true ||
                commit.consumedOneTimeKyberPreKeyId?.let {
                    roomDatabase.keyDao().getOneTimeKyberPreKey(it) == null
                } == true
            ) {
                return@withTransaction InboundCommitResult.MissingConsumedPreKey
            }
            val duplicateMessage =
                commit.message?.let { roomDatabase.messageDao().getMessage(it.id.value) != null } == true
            val disposition =
                when {
                    blocked -> {
                        InboundDisposition.Blocked
                    }

                    duplicateMessage -> {
                        InboundDisposition.Duplicate
                    }

                    commit.control is PlaintextControl.DeliveryKeyRotation -> {
                        applyDeliveryKeyRotation(contact, commit.control, commit.committedAtMillis)
                    }

                    commit.control is PlaintextControl.DeliveryReceipt -> {
                        applyDeliveryReceipt(commit.contactId, commit.control)
                        InboundDisposition.DeliveryReceipt
                    }

                    else -> {
                        commit.disposition
                    }
                }
            if (replayingQuarantined) {
                inboundDao.deleteDisposition(commit.serverSeq)
            }
            check(updateSessionForInbound(commit)) { "Session revision changed during inbound transaction" }
            if (pinnedIdentity == null && !blocked) {
                check(
                    roomDatabase.contactDao().pinFirstIdentity(
                        contactId = commit.contactId.value,
                        identityKey = commit.identityKey.copyBytes(),
                        trustState = ContactTrustState.TOFU.ordinal,
                        pendingState = ContactTrustState.PENDING_TOFU.ordinal,
                    ) == 1,
                ) { "First inbound identity could not be pinned" }
            }
            commit.consumedOneTimePreKeyId?.let { id ->
                check(roomDatabase.keyDao().deleteOneTimePreKey(id) == 1) { "Consumed EC prekey is missing" }
            }
            commit.consumedOneTimeKyberPreKeyId?.let { id ->
                check(roomDatabase.keyDao().deleteOneTimeKyberPreKey(id) == 1) {
                    "Consumed one-time Kyber prekey is missing"
                }
            }

            val message = if (blocked) null else commit.message
            if (message != null && !duplicateMessage) {
                val conversationDao = roomDatabase.conversationDao()
                var conversation = conversationDao.getConversationByContactId(commit.contactId.value)
                if (conversation == null) {
                    conversationDao.insertConversationIfAbsent(
                        ConversationEntity(
                            conversationId = message.conversationId.value,
                            contactId = commit.contactId.value,
                            lastMessageId = null,
                            lastMessageAtMillis = null,
                            unreadCount = 0,
                            pinned = 0,
                            mutedUntilMillis = null,
                        ),
                    )
                    conversation = conversationDao.getConversationByContactId(commit.contactId.value)
                }
                val localConversation = checkNotNull(conversation) { "Conversation creation failed" }
                val localMessage =
                    message.copy(conversationId = ConversationId(localConversation.conversationId))
                check(roomDatabase.messageDao().insertMessage(messageMapper.toEntity(localMessage)) != -1L) {
                    "Inbound message insertion failed"
                }
                attachmentStore.insertForMessage(
                    localMessage.id,
                    localMessage.attachments,
                    AttachmentTransferState.PENDING_DOWNLOAD,
                    localMessage.localAttachments,
                )
                check(
                    conversationDao.updateSummary(
                        conversationId = localConversation.conversationId,
                        lastMessageId = localMessage.id.value,
                        lastMessageAtMillis = localMessage.sentAtMillis,
                        unreadDelta = 1,
                    ) == 1,
                ) { "Conversation summary update failed" }
                if (localMessage.kind != MessageKind.System) {
                    check(
                        roomDatabase.notificationOutboxDao().insert(
                            NotificationOutboxEntity(
                                messageId = localMessage.id.value,
                                queuedAtMillis = commit.committedAtMillis,
                            ),
                        ) != -1L,
                    ) { "Notification enqueue failed" }
                }
                commit.deliveryReceiptCandidate?.let { candidate ->
                    val generation =
                        maxOf(
                            commit.serverSeq,
                            Math.addExact(cursor, 1L),
                            Math.addExact(
                                roomDatabase.controlOutboxDao().getMaxGeneration(
                                    commit.contactId.value,
                                    DELIVERY_RECEIPT_CONTROL_KIND,
                                ),
                                1L,
                            ),
                        )
                    val controlDao = roomDatabase.controlOutboxDao()
                    controlDao.debouncePendingDeliveryReceipts(
                        contactId = commit.contactId.value,
                        nextAttemptAtMillis = candidate.nextAttemptAtMillis,
                    )
                    check(
                        controlDao.insert(
                            ControlOutboxEntity(
                                controlId = candidate.controlId,
                                contactId = commit.contactId.value,
                                controlKind = DELIVERY_RECEIPT_CONTROL_KIND,
                                generation = generation,
                                payloadBlob = candidate.payloadBlob.copyBytes(),
                                envelopeBlob = null,
                                state = ControlOutboxState.READY.storageValue,
                                attemptCount = 0,
                                nextAttemptAtMillis = candidate.nextAttemptAtMillis,
                                expiresAtMillis = candidate.expiresAtMillis,
                                lastErrorCode = null,
                            ),
                        ) != -1L,
                    ) { "Delivery receipt enqueue failed" }
                }
            }
            check(
                inboundDao.insertDisposition(
                    InboundDispositionEntity(
                        serverSeq = commit.serverSeq,
                        disposition = disposition.storageValue,
                        createdAtMillis = commit.committedAtMillis,
                    ),
                ) != -1L,
            ) { "Inbound sequence disposition already exists" }
            commit.quarantinedServerSeq?.let { serverSeq -> inboundDao.deleteQuarantine(serverSeq) }
            InboundCommitResult.Committed(disposition, advanceInboundCursor(cursor))
        }
    }

    private suspend fun applyDeliveryReceipt(
        contactId: ContactId,
        control: PlaintextControl.DeliveryReceipt,
    ) {
        val conversation =
            roomDatabase.conversationDao().getConversationByContactId(contactId.value) ?: return
        roomDatabase.messageDao().markOutboundDelivered(
            conversationId = conversation.conversationId,
            messageIds = control.targetMessageIds.map { it.value },
            outboundDirection = MessageDirection.Outbound.ordinal,
            sentStatus = MessageStatus.Sent.ordinal,
            deliveredStatus = MessageStatus.Delivered.ordinal,
        )
    }

    private suspend fun applyDeliveryKeyRotation(
        contact: ContactEntity,
        control: PlaintextControl.DeliveryKeyRotation,
        nowMillis: Long,
    ): InboundDisposition {
        val key = decodeDeliveryKey(control.deliveryKey) ?: return InboundDisposition.Rejected
        try {
            return when {
                control.generation < contact.acceptedDeliveryKeyGeneration -> {
                    InboundDisposition.StaleDeliveryKeyRotation
                }

                control.generation == contact.acceptedDeliveryKeyGeneration -> {
                    if (contact.deliveryKey.contentEquals(key)) {
                        InboundDisposition.DuplicateDeliveryKeyRotation
                    } else {
                        InboundDisposition.Rejected
                    }
                }

                else -> {
                    val updated =
                        roomDatabase.contactDao().applyDeliveryKeyRotation(
                            contactId = contact.contactId,
                            deliveryKey = key,
                            expectedGeneration = contact.acceptedDeliveryKeyGeneration,
                            generation = control.generation,
                            changedTrustState = ContactTrustState.CHANGED.ordinal,
                        )
                    if (updated != 1) {
                        InboundDisposition.Rejected
                    } else {
                        roomDatabase.outboxDao().resumeDeliveryKeyPausedForContact(contact.contactId, nowMillis)
                        roomDatabase.controlOutboxDao().resumeDeliveryKeyPaused(contact.contactId, nowMillis)
                        InboundDisposition.DeliveryKeyRotation
                    }
                }
            }
        } finally {
            key.fill(0)
        }
    }

    private fun decodeDeliveryKey(encoded: String): ByteArray? {
        val key =
            try {
                Base64.getUrlDecoder().decode(encoded)
            } catch (_: IllegalArgumentException) {
                null
            }
        return key?.takeIf { it.size == DELIVERY_KEY_SIZE_BYTES } ?: run {
            key?.fill(0)
            null
        }
    }

    private suspend fun updateSessionForInbound(commit: InboundMessageCommit): Boolean {
        val sessionDao = roomDatabase.sessionDao()
        val storage = commit.session
        val blob = storage.recordBlob.copyBytes()
        val iv = storage.recordIv.copyBytes()
        return if (commit.expectedSessionRevision == null) {
            sessionDao.insertSessionIfAbsent(
                SignalSessionEntity(
                    contactId = storage.contactId.value,
                    recordBlob = blob,
                    recordIv = iv,
                    recordVersion = storage.recordVersion,
                    updatedAtMillis = storage.updatedAtMillis,
                    sessionRevision = 0,
                ),
            ) != -1L
        } else {
            sessionDao.updateSessionIfRevision(
                contactId = storage.contactId.value,
                expectedRevision = commit.expectedSessionRevision,
                recordBlob = blob,
                recordIv = iv,
                recordVersion = storage.recordVersion,
                updatedAtMillis = storage.updatedAtMillis,
            ) == 1
        }
    }

    private suspend fun advanceInboundCursor(current: Long): Long {
        var cursor = current
        val inboundDao = roomDatabase.inboundDao()
        while (inboundDao.getDisposition(cursor + 1) != null) {
            cursor += 1
        }
        if (cursor > current) {
            roomDatabase.syncCursorDao().setLastConfirmedSeq(SyncCursorEntity(lastConfirmedSeq = cursor))
            inboundDao.deleteDispositionsThrough(cursor)
        }
        return cursor
    }

    override suspend fun sealOutbound(
        messageId: MessageId,
        session: SignalSessionStorage,
        envelope: ImmutableBytes,
    ): MessageMutationResult =
        roomDatabase.withTransaction {
            val outbox = roomDatabase.outboxDao().getOutbox(messageId.value)
            if (outbox == null || outbox.envelopeBlob != null || outbox.state != OutboxState.Ready.ordinal) {
                MessageMutationResult.MissingOutbox
            } else if (
                roomDatabase.sessionDao().updateSessionIfRevision(
                    contactId = session.contactId.value,
                    expectedRevision = session.sessionRevision,
                    recordBlob = session.recordBlob.copyBytes(),
                    recordIv = session.recordIv.copyBytes(),
                    recordVersion = session.recordVersion,
                    updatedAtMillis = session.updatedAtMillis,
                ) == 0
            ) {
                MessageMutationResult.SessionConflict
            } else {
                check(roomDatabase.outboxDao().updateEnvelope(messageId.value, envelope.copyBytes()) == 1) {
                    "Outbox envelope changed during seal transaction"
                }
                MessageMutationResult.Updated
            }
        }

    @Suppress("SwallowedException")
    override suspend fun markSent(
        messageId: MessageId,
        serverTsMillis: Long,
    ): MessageMutationResult =
        try {
            roomDatabase.withTransaction {
                if (roomDatabase.messageDao().getMessage(messageId.value) == null) {
                    return@withTransaction MessageMutationResult.MissingMessage
                }
                if (
                    roomDatabase.messageDao().updateSentStatus(
                        messageId = messageId.value,
                        status = MessageStatus.Sent.ordinal,
                        serverTsMillis = serverTsMillis,
                    ) == 0
                ) {
                    return@withTransaction MessageMutationResult.MissingMessage
                }
                if (roomDatabase.outboxDao().deleteOutbox(messageId.value) == 0) {
                    throw MissingOutboxRow()
                }
            }
            MessageMutationResult.Updated
        } catch (failure: MissingOutboxRow) {
            MessageMutationResult.MissingOutbox
        }
}

private class MissingOutboxRow : RuntimeException()

private class ControlSealConflict : RuntimeException()

private class IdentityControlReplacementFailure : RuntimeException()

internal class OutboxStoreImpl(
    private val roomDatabase: RoomValenceDatabase,
    private val dao: OutboxDao,
    private val controlDao: ControlOutboxDao,
    private val contactDao: ContactDao,
    private val messageMapper: MessageEntityMapper,
    private val mapper: OutboxEntityMapper,
    private val attachmentStore: AttachmentStoreImpl,
) : LocalOutboxStore {
    override suspend fun dueItems(nowMillis: Long): List<StoredOutboxItem> =
        dao.getDueOutboxItems(nowMillis).map { entity -> entity.toStoredOutboxItem() }

    override suspend fun dueItem(
        messageId: MessageId,
        nowMillis: Long,
    ): StoredOutboxItem? = dao.getDueOutboxItem(messageId.value, nowMillis)?.toStoredOutboxItem()

    override suspend fun nextAttemptAt(): Long? = dao.getNextAttemptAt()

    override suspend fun dueControlItems(nowMillis: Long): List<StoredControlOutboxItem> =
        controlDao.getDue(nowMillis).map { it.toStoredControlOutboxItem() }

    override suspend fun dueControlItem(
        controlId: String,
        nowMillis: Long,
    ): StoredControlOutboxItem? = controlDao.getDue(controlId, nowMillis)?.toStoredControlOutboxItem()

    override suspend fun nextControlAttemptAt(): Long? = controlDao.getNextAttemptAt()

    override suspend fun scheduleControlRetry(
        controlId: String,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Boolean = controlDao.scheduleRetry(controlId, attemptCount, nextAttemptAtMillis, lastErrorCode) == 1

    @Suppress("SwallowedException")
    override suspend fun sealControlOutbound(
        controlId: String,
        session: SignalSessionStorage,
        envelope: ImmutableBytes,
    ): MessageMutationResult =
        try {
            roomDatabase.withTransaction {
                val control = controlDao.get(controlId) ?: return@withTransaction MessageMutationResult.MissingOutbox
                if (control.state != ControlOutboxState.READY.storageValue || control.payloadBlob == null) {
                    return@withTransaction MessageMutationResult.MissingOutbox
                }
                val storedSession =
                    roomDatabase.sessionDao().getSession(session.contactId.value)
                        ?: return@withTransaction MessageMutationResult.SessionConflict
                if (storedSession.sessionRevision != session.sessionRevision) {
                    return@withTransaction MessageMutationResult.SessionConflict
                }
                val updated =
                    roomDatabase.sessionDao().updateSessionIfRevision(
                        contactId = session.contactId.value,
                        expectedRevision = session.sessionRevision,
                        recordBlob = session.recordBlob.copyBytes(),
                        recordIv = session.recordIv.copyBytes(),
                        recordVersion = session.recordVersion,
                        updatedAtMillis = session.updatedAtMillis,
                    )
                if (updated != 1 || controlDao.storeEnvelope(controlId, envelope.copyBytes()) != 1) {
                    throw ControlSealConflict()
                }
                MessageMutationResult.Updated
            }
        } catch (_: ControlSealConflict) {
            MessageMutationResult.SessionConflict
        }

    override suspend fun sealControlBatchOutbound(
        controlIds: List<String>,
        session: SignalSessionStorage,
        envelope: ImmutableBytes,
    ): MessageMutationResult {
        require(controlIds.isNotEmpty() && controlIds.size <= DELIVERY_RECEIPT_MAX_IDS)
        require(controlIds.distinct().size == controlIds.size)
        return try {
            roomDatabase.withTransaction {
                val controls =
                    controlIds.map { controlId ->
                        controlDao.get(controlId) ?: return@withTransaction MessageMutationResult.MissingOutbox
                    }
                val primary = controls.first()
                if (controls.any { control -> !isEligibleReceiptControl(control, primary) }) {
                    return@withTransaction MessageMutationResult.MissingOutbox
                }
                val storedSession =
                    roomDatabase.sessionDao().getSession(session.contactId.value)
                        ?: return@withTransaction MessageMutationResult.SessionConflict
                if (storedSession.sessionRevision != session.sessionRevision) {
                    return@withTransaction MessageMutationResult.SessionConflict
                }
                val updated =
                    roomDatabase.sessionDao().updateSessionIfRevision(
                        contactId = session.contactId.value,
                        expectedRevision = session.sessionRevision,
                        recordBlob = session.recordBlob.copyBytes(),
                        recordIv = session.recordIv.copyBytes(),
                        recordVersion = session.recordVersion,
                        updatedAtMillis = session.updatedAtMillis,
                    )
                val siblingsDeleted =
                    if (controlIds.size == 1) {
                        0
                    } else {
                        controlDao.deleteMany(controlIds.drop(1))
                    }
                if (
                    updated != 1 ||
                    controlDao.storeEnvelope(primary.controlId, envelope.copyBytes()) != 1 ||
                    siblingsDeleted != controlIds.size - 1
                ) {
                    throw ControlSealConflict()
                }
                MessageMutationResult.Updated
            }
        } catch (_: ControlSealConflict) {
            MessageMutationResult.SessionConflict
        }
    }

    private fun isEligibleReceiptControl(
        control: ControlOutboxEntity,
        primary: ControlOutboxEntity,
    ): Boolean =
        when {
            control.contactId != primary.contactId -> false
            control.controlKind != DELIVERY_RECEIPT_CONTROL_KIND -> false
            control.state != ControlOutboxState.READY.storageValue -> false
            control.payloadBlob == null -> false
            control.envelopeBlob != null -> false
            else -> true
        }

    override suspend fun completeControl(controlId: String): Boolean = controlDao.delete(controlId) == 1

    override suspend fun pausedRotationControls(
        contactId: ContactId,
        nowMillis: Long,
    ): List<StoredControlOutboxItem> =
        controlDao
            .getPausedRotationControls(contactId.value, nowMillis)
            .map { it.toStoredControlOutboxItem() }

    override suspend fun pauseControlForContactAtRevision(
        contactId: ContactId,
        deliveryKeyRevision: Long,
    ): DeliveryKeyPauseResult =
        roomDatabase.withTransaction {
            val contact =
                contactDao.getContact(contactId.value)
                    ?: return@withTransaction DeliveryKeyPauseResult.RevisionChanged
            if (contact.deliveryKeyRevision != deliveryKeyRevision) {
                DeliveryKeyPauseResult.RevisionChanged
            } else {
                controlDao.pauseForDeliveryKey(contactId.value)
                DeliveryKeyPauseResult.Paused
            }
        }

    override suspend fun pauseControlsForIdentityChange(contactId: ContactId): Int =
        controlDao.pauseForIdentityChange(contactId.value)

    override suspend fun resumeControlDeliveryKeyPausedForContact(
        contactId: ContactId,
        nowMillis: Long,
    ): Int = controlDao.resumeDeliveryKeyPaused(contactId.value, nowMillis)

    override suspend fun failExpiredControls(nowMillis: Long): Int = controlDao.deleteExpired(nowMillis)

    override suspend fun deleteControlsForContact(contactId: ContactId): Int =
        controlDao.deleteForContact(contactId.value)

    override suspend fun pauseForContactAtRevision(
        contactId: ContactId,
        deliveryKeyRevision: Long,
    ): DeliveryKeyPauseResult =
        roomDatabase.withTransaction {
            val contact =
                contactDao.getContact(contactId.value)
                    ?: return@withTransaction DeliveryKeyPauseResult.RevisionChanged
            if (contact.deliveryKeyRevision != deliveryKeyRevision) {
                DeliveryKeyPauseResult.RevisionChanged
            } else {
                dao.pauseForContact(contactId.value)
                DeliveryKeyPauseResult.Paused
            }
        }

    override suspend fun pauseForIdentityChange(contactId: ContactId): Int = dao.pauseForIdentityChange(contactId.value)

    override suspend fun resumeAfterIdentityConfirmation(
        contactId: ContactId,
        nowMillis: Long,
    ): Int = dao.resumeAfterIdentityConfirmation(contactId.value, nowMillis)

    override suspend fun resumeDeliveryKeyPausedForContact(
        contactId: ContactId,
        nowMillis: Long,
    ): Int = dao.resumeDeliveryKeyPausedForContact(contactId.value, nowMillis)

    override suspend fun scheduleRetry(
        messageId: MessageId,
        attemptCount: Int,
        nextAttemptAtMillis: Long,
        lastErrorCode: Int?,
    ): Boolean =
        dao.scheduleRetry(
            messageId.value,
            attemptCount,
            nextAttemptAtMillis,
            lastErrorCode,
        ) == 1

    override suspend fun failExpired(nowMillis: Long): Int =
        dao.failExpiredItems(nowMillis, MessageStatus.Failed.ordinal)

    private suspend fun OutboxEntity.toStoredOutboxItem(): StoredOutboxItem {
        val messageEntity =
            checkNotNull(roomDatabase.messageDao().getMessage(messageId)) {
                "Outbox message is missing"
            }
        val attachments = attachmentStore.getForMessage(MessageId(messageId))
        val message =
            messageMapper.toDomain(
                messageEntity,
                attachments.map(StoredAttachment::reference),
                attachments.map(attachmentStore::toLocalState),
            )
        val conversation =
            checkNotNull(roomDatabase.conversationDao().getConversation(message.conversationId.value)) {
                "Outbox conversation is missing"
            }
        return StoredOutboxItem(
            outbox = mapper.toDomain(this),
            contactId = ContactId(conversation.contactId),
            message = message,
            envelope = envelopeBlob?.let(::ImmutableBytes),
        )
    }

    private fun ControlOutboxEntity.toStoredControlOutboxItem(): StoredControlOutboxItem =
        StoredControlOutboxItem(
            control =
                ControlOutboxStorage(
                    controlId = controlId,
                    contactId = ContactId(contactId),
                    controlKind = controlKind,
                    generation = generation,
                    payloadBlob = payloadBlob?.let(::ImmutableBytes),
                    envelopeBlob = envelopeBlob?.let(::ImmutableBytes),
                    state = ControlOutboxState.entries.first { it.storageValue == state },
                    attemptCount = attemptCount,
                    nextAttemptAtMillis = nextAttemptAtMillis,
                    expiresAtMillis = expiresAtMillis,
                    lastErrorCode = lastErrorCode,
                ),
        )

    @Suppress("SwallowedException")
    override suspend fun failMessage(messageId: MessageId): Boolean =
        try {
            roomDatabase.withTransaction {
                if (dao.markMessageFailed(messageId.value, MessageStatus.Failed.ordinal) == 0) {
                    return@withTransaction false
                }
                if (dao.deleteOutboxForMessage(messageId.value) == 0) {
                    throw MissingOutboxRow()
                }
                true
            }
        } catch (failure: MissingOutboxRow) {
            false
        }
}
