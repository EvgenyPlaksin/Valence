package com.lnight.valence.core.data

import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.CryptoResult.Success
import com.lnight.valence.core.crypto.KeyMaterialWrapper
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.PublicPreKey
import com.lnight.valence.core.crypto.RegistrationKeyMaterial
import com.lnight.valence.core.crypto.WrappedKeyMaterial
import com.lnight.valence.core.database.ContactDeliveryKeyUpdateResult
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ControlOutboxEnqueue
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryKeyStorage
import com.lnight.valence.core.database.IdentityKeyStorage
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundCommitResult
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundMessageCommit
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalConversationStore
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.LocalMessageStore
import com.lnight.valence.core.database.LocalOutboxStore
import com.lnight.valence.core.database.LocalPreferencesStore
import com.lnight.valence.core.database.LocalSessionStore
import com.lnight.valence.core.database.MessageMutationResult
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.PendingSenderSessionStorage
import com.lnight.valence.core.database.RegistrationKeySetStorage
import com.lnight.valence.core.database.SenderCertificateStorage
import com.lnight.valence.core.database.SignalSessionStorage
import com.lnight.valence.core.database.SignedPreKeyStorage
import com.lnight.valence.core.database.StoredOutboxItem
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.repository.MessageEnqueueResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

class SignalStateOperationFactoryTest {
    private val mailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
    private val mailboxUuid = "00000000-0000-0000-0000-000000000000"

    @Test
    fun `unknown sender is rejected without creating a contact`() =
        runBlocking {
            val database = FakeDatabase()
            val result = factory(database).openForContact(mailboxId)

            assertEquals(
                SignalStateOperationResult.Failed(SignalStateOperationFailure.UnknownContact),
                result,
            )
            assertEquals(0, database.contactStore.createdContacts)
        }

    @Test
    fun `outbound session and envelope are committed together through the operation handle`() =
        runBlocking {
            val database = FakeDatabase(contact())
            val opened = factory(database).openForContact(mailboxId)
            assertTrue(opened is SignalStateOperationResult.Opened)
            val operation = (opened as SignalStateOperationResult.Opened).operation
            operation.stateStore.putSession(mailboxUuid, CryptoBytes(byteArrayOf(8, 9)))
            assertEquals(CryptoBytes(byteArrayOf(8, 9)), operation.stateStore.getSession(mailboxUuid))

            assertEquals(
                SignalStateCommitResult.Committed,
                operation.sealOutbound(MessageId("outbound"), byteArrayOf(7), 12L),
            )
            assertEquals(1, database.messageStore.sealCount)
            assertArrayEquals(
                byteArrayOf(8, 9),
                database.sessionStore.lastStored
                    ?.recordBlob
                    ?.copyBytes(),
            )
            assertArrayEquals(byteArrayOf(7), database.messageStore.lastEnvelope?.copyBytes())
        }

    @Test
    fun `identity replacement prevents outbound state commit`() =
        runBlocking {
            val database = FakeDatabase(contact())
            val opened = factory(database).openForContact(mailboxId)
            val operation = (opened as SignalStateOperationResult.Opened).operation
            operation.stateStore.saveRemoteIdentity(mailboxUuid, CryptoBytes(byteArrayOf(3)))
            operation.stateStore.putSession(mailboxUuid, CryptoBytes(byteArrayOf(4)))

            assertEquals(
                SignalStateCommitResult.IdentityChanged,
                operation.sealOutbound(MessageId("outbound"), byteArrayOf(7), 12L),
            )
            assertEquals(0, database.messageStore.sealCount)
        }

    @Test
    fun `inbound snapshot unwraps requested state and records identity change for sender`() =
        runBlocking {
            val first = contact()
            val secondMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")
            val second =
                first.copy(
                    contactId = ContactId("second"),
                    mailboxId = secondMailbox.value,
                )
            val database =
                FakeDatabase(
                    contacts = listOf(first, second),
                    sessions =
                        listOf(
                            storedSession(first.contactId, byteArrayOf(11)),
                            storedSession(second.contactId, byteArrayOf(12)),
                        ),
                    oneTimePreKeys = listOf(storedPreKey(4, byteArrayOf(13))),
                )
            val wrapper = RecordingKeyMaterialWrapper()
            val opened = factory(database, wrapper).openInboundSnapshot()
            val operation = (opened as SignalStateOperationResult.Opened).operation
            assertEquals(0, wrapper.unwrapCount)

            assertEquals(CryptoBytes(byteArrayOf(11)), operation.stateStore.getSession(mailboxUuid))
            assertEquals(1, wrapper.unwrapCount)
            assertEquals(CryptoBytes(byteArrayOf(13)), operation.stateStore.getPreKey(4))
            assertEquals(2, wrapper.unwrapCount)
            assertEquals(
                ContactIdentityUpdateResult.Recorded,
                operation.recordPendingIdentity(second.contactId, CryptoBytes(byteArrayOf(9))),
            )
            assertEquals(second.contactId, database.contactStore.recordedIdentityContactId)
        }

    @Test
    fun `active contact session is not overwritten by stale pending sender session`() =
        runBlocking {
            val activeContact = contact()
            val pending =
                PendingSenderSessionStorage(
                    senderMailboxId = activeContact.mailboxId,
                    verifiedIdentityKey = ImmutableBytes(byteArrayOf(99)),
                    recordBlob = ImmutableBytes(byteArrayOf(88)),
                    recordIv = ImmutableBytes(byteArrayOf(1)),
                    recordVersion = 1,
                    expectedSessionRevision = 0L,
                    updatedAtMillis = 1L,
                    expiresAtMillis = 100L,
                )
            val database =
                FakeDatabase(
                    contacts = listOf(activeContact),
                    sessions = listOf(storedSession(activeContact.contactId, byteArrayOf(11))),
                    pendingSessions = listOf(pending),
                )

            val opened = factory(database).openInboundSnapshot()
            val operation = (opened as SignalStateOperationResult.Opened).operation

            assertEquals(CryptoBytes(byteArrayOf(11)), operation.stateStore.getSession(mailboxUuid))
            assertEquals(
                CryptoBytes(byteArrayOf(1)),
                operation.stateStore.getRemoteIdentity(mailboxUuid),
            )
        }

    @Test
    fun `registration material is wrapped and stored through one key set operation`() =
        runBlocking {
            val database = FakeDatabase()
            val opened = factory(database).openLocal()
            val operation = (opened as SignalStateOperationResult.Opened).operation
            val store = operation.stateStore
            store.putIdentityKeyPair(CryptoBytes(byteArrayOf(1, 2)))
            assertEquals(CryptoBytes(byteArrayOf(1, 2)), store.getIdentityKeyPair())
            store.putRegistrationId(41)
            store.putSignedPreKey(1, CryptoBytes(byteArrayOf(3)))
            store.putKyberPreKey(2, CryptoBytes(byteArrayOf(4)))
            store.putKyberPreKey(3, CryptoBytes(byteArrayOf(5)))
            store.putPreKey(4, CryptoBytes(byteArrayOf(6)))
            val material =
                RegistrationKeyMaterial(
                    identityKey = CryptoBytes(byteArrayOf(9)),
                    registrationId = 41,
                    createdAtMillis = 55,
                    signedPreKey = PublicPreKey(1, CryptoBytes(byteArrayOf(10)), CryptoBytes(byteArrayOf(11))),
                    lastResortKyberPreKey =
                        PublicPreKey(2, CryptoBytes(byteArrayOf(12)), CryptoBytes(byteArrayOf(13))),
                    oneTimePreKeys = listOf(PublicPreKey(4, CryptoBytes(byteArrayOf(14)), null)),
                    oneTimeKyberPreKeys =
                        listOf(PublicPreKey(3, CryptoBytes(byteArrayOf(15)), CryptoBytes(byteArrayOf(16)))),
                )

            assertEquals(
                SignalStateCommitResult.Committed,
                operation.persistRegistrationMaterial(material, mailboxId.value, CryptoBytes(byteArrayOf(21))),
            )
            val saved = database.keyStore.registrationKeySet
            assertEquals(41, saved?.registrationId)
            assertEquals(KyberPreKeyRole.LastResort, saved?.kyberPreKeys?.first()?.role)
            assertEquals(KyberPreKeyRole.OneTime, saved?.kyberPreKeys?.last()?.role)
            assertEquals(1, saved?.oneTimePreKeys?.size)
            assertEquals("valence.crypto.master-wrapping", saved?.identityKey?.keyStoreAlias)
        }

    private fun factory(
        database: FakeDatabase,
        wrapper: KeyMaterialWrapper = FakeKeyMaterialWrapper(),
    ): SignalStateOperationFactory =
        SignalStateOperationFactoryImpl(
            databaseProvider = FakeDatabaseProvider(database),
            wrapper = wrapper,
            recordMapper = CryptoRecordStorageMapper(wrapper),
            dispatchers = TestDispatchers,
            mailboxUuidMapper = MailboxUuidMapper(),
        )

    private fun contact(): ContactSecurityStorage =
        ContactSecurityStorage(
            contactId = ContactId("contact"),
            mailboxId = mailboxId.value,
            identityKey = ImmutableBytes(byteArrayOf(1)),
            pendingIdentityKey = null,
            deliveryKey = ImmutableBytes(byteArrayOf(2)),
            trustState = ContactTrustState.TOFU,
        )

    private fun storedSession(
        contactId: ContactId,
        wrapped: ByteArray,
    ) = SignalSessionStorage(
        contactId = contactId,
        recordBlob = ImmutableBytes(wrapped),
        recordIv = ImmutableBytes(byteArrayOf(1)),
        recordVersion = 1,
        updatedAtMillis = 1,
    )

    private fun storedPreKey(
        preKeyId: Int,
        wrapped: ByteArray,
    ) = OneTimePreKeyStorage(
        preKeyId = preKeyId,
        publicKey = ImmutableBytes(byteArrayOf(1)),
        wrappedPrivateKey = ImmutableBytes(wrapped),
        wrapIv = ImmutableBytes(byteArrayOf(2)),
        uploaded = true,
    )

    private object TestDispatchers : DispatcherProvider {
        override val main: CoroutineContext = Dispatchers.Unconfined
        override val io: CoroutineContext = Dispatchers.Unconfined
        override val default: CoroutineContext = Dispatchers.Unconfined
    }

    private class FakeDatabaseProvider(
        private val database: ValenceDatabase,
    ) : ValenceDatabaseProvider {
        override suspend fun open(): DatabaseOpenResult = DatabaseOpenResult.Opened(database)

        override suspend fun close() = Unit
    }

    private open class FakeKeyMaterialWrapper : KeyMaterialWrapper {
        override fun wrap(
            alias: String,
            plaintext: ByteArray,
        ): CryptoResult<WrappedKeyMaterial> =
            Success(
                WrappedKeyMaterial(
                    alias,
                    CryptoBytes(plaintext),
                    CryptoBytes(byteArrayOf(0, 1, 2)),
                ),
            )

        override fun unwrap(material: WrappedKeyMaterial): CryptoResult<ByteArray> =
            Success(material.ciphertext.copyBytes())
    }

    private class RecordingKeyMaterialWrapper : FakeKeyMaterialWrapper() {
        var unwrapCount = 0
            private set

        override fun unwrap(material: WrappedKeyMaterial): CryptoResult<ByteArray> {
            unwrapCount += 1
            return super.unwrap(material)
        }
    }

    private class FakeDatabase(
        contact: ContactSecurityStorage? = null,
        contacts: List<ContactSecurityStorage> = listOfNotNull(contact),
        sessions: List<SignalSessionStorage> = emptyList(),
        oneTimePreKeys: List<OneTimePreKeyStorage> = emptyList(),
        pendingSessions: List<PendingSenderSessionStorage> = emptyList(),
    ) : ValenceDatabase {
        override val keyStore = FakeKeyStore(oneTimePreKeys)
        override val sessionStore = FakeSessionStore(sessions)
        override val contactStore = FakeContactStore(contacts)
        override val messageStore = FakeMessageStore(sessionStore)
        override val attachmentStore = EmptyLocalAttachmentStore
        override val inboundStore = NoOpInboundStore
        override val notificationStore = NoOpNotificationStore
        override val messageRequestStore =
            object : com.lnight.valence.core.database.LocalMessageRequestStore by NoOpMessageRequestStore {
                override suspend fun pendingSessions(): List<PendingSenderSessionStorage> = pendingSessions
            }
        override val conversationStore: LocalConversationStore =
            object : LocalConversationStore {
                override fun observeConversations(): Flow<List<Conversation>> = emptyFlow()

                override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> = emptyFlow()

                override fun observeSummaries(): Flow<List<com.lnight.valence.core.model.ConversationSummary>> =
                    emptyFlow()

                override suspend fun putConversation(conversation: Conversation) = Unit
            }
        override val outboxStore: LocalOutboxStore =
            object : LocalOutboxStore {
                override suspend fun dueItems(nowMillis: Long): List<StoredOutboxItem> = emptyList()

                override suspend fun scheduleRetry(
                    messageId: MessageId,
                    attemptCount: Int,
                    nextAttemptAtMillis: Long,
                    lastErrorCode: Int?,
                ): Boolean = false

                override suspend fun failExpired(nowMillis: Long): Int = 0
            }
        override val preferencesStore: LocalPreferencesStore =
            object : LocalPreferencesStore {
                override fun observe(): Flow<AppPreferences?> = emptyFlow()

                override suspend fun get(): AppPreferences? = null

                override suspend fun put(preferences: AppPreferences) = Unit
            }

        override fun close() = Unit
    }

    private class FakeKeyStore(
        private val oneTimePreKeys: List<OneTimePreKeyStorage>,
    ) : LocalKeyStore {
        var registrationKeySet: RegistrationKeySetStorage? = null

        override suspend fun getAccountState(): com.lnight.valence.core.database.AccountStateStorage? = null

        override suspend fun persistRegistrationState(
            mailboxId: String,
            registrationState: com.lnight.valence.core.database.RegistrationState,
        ) = Unit

        override suspend fun updateRegistrationState(
            registrationState: com.lnight.valence.core.database.RegistrationState,
        ) = Unit

        override suspend fun reservePreKeyIds(
            namespace: com.lnight.valence.core.database.PreKeyNamespace,
            count: Int,
        ): com.lnight.valence.core.database.PreKeyIdReservation =
            com.lnight.valence.core.database.PreKeyIdReservation
                .Reserved((1..count).toList())

        override suspend fun setPendingDeliveryKey(
            key: ImmutableBytes,
            hash: ImmutableBytes,
            createdAtMillis: Long,
            generation: Long,
        ) = true

        override suspend fun promotePendingDeliveryKeyAndEnqueueNotices(
            generation: Long,
            notices: List<ControlOutboxEnqueue>,
        ) = true

        override suspend fun getIdentityKey(): IdentityKeyStorage? = null

        override suspend fun putIdentityKey(key: IdentityKeyStorage) = Unit

        override suspend fun getRegistrationId(): Int? = null

        override suspend fun putRegistrationId(registrationId: Int) = Unit

        override suspend fun putRegistrationKeySet(keys: RegistrationKeySetStorage) {
            registrationKeySet = keys
        }

        override suspend fun putSignedPreKey(preKey: SignedPreKeyStorage) = Unit

        override suspend fun getSignedPreKey(preKeyId: Int): SignedPreKeyStorage? = null

        override suspend fun getSignedPreKeys(): List<SignedPreKeyStorage> = emptyList()

        override suspend fun replaceLastResortKyberPreKey(
            preKey: KyberPreKeyStorage,
            retiredAtMillis: Long,
        ) = Unit

        override suspend fun putOneTimeKyberPreKeys(preKeys: List<KyberPreKeyStorage>) = Unit

        override suspend fun putOneTimePreKeys(preKeys: List<OneTimePreKeyStorage>) = Unit

        override suspend fun markOneTimePreKeysUploaded(preKeyIds: List<Int>) = Unit

        override suspend fun markOneTimeKyberPreKeysUploaded(preKeyIds: List<Int>) = Unit

        override suspend fun replaceSignedKeyPair(
            signedPreKey: SignedPreKeyStorage,
            lastResortKyberPreKey: KyberPreKeyStorage,
            retiredAtMillis: Long,
        ) = Unit

        override suspend fun putPendingSignedKeyPair(
            signedPreKey: SignedPreKeyStorage,
            lastResortKyberPreKey: KyberPreKeyStorage,
        ) = Unit

        override suspend fun activateSignedKeyPair(
            signedPreKeyId: Int,
            kyberPreKeyId: Int,
            retiredAtMillis: Long,
        ) = Unit

        override suspend fun getOneTimePreKey(preKeyId: Int): OneTimePreKeyStorage? = null

        override suspend fun getOneTimePreKeys(): List<OneTimePreKeyStorage> = oneTimePreKeys

        override suspend fun getKyberPreKey(preKeyId: Int): KyberPreKeyStorage? = null

        override suspend fun getKyberPreKeys(): List<KyberPreKeyStorage> = emptyList()

        override suspend fun getDeliveryKey(): DeliveryKeyStorage? = null

        override suspend fun putDeliveryKey(key: DeliveryKeyStorage) = Unit

        override suspend fun getSenderCertificate(): SenderCertificateStorage? = null

        override suspend fun putSenderCertificate(certificate: SenderCertificateStorage) = Unit

        override suspend fun deleteOneTimePreKey(preKeyId: Int) = Unit

        override suspend fun deleteOneTimeKyberPreKey(preKeyId: Int) = Unit

        override suspend fun purgeRetiredKyberPreKeys(retiredBeforeMillis: Long): Int = 0

        override suspend fun purgeRetiredSignedPreKeys(retiredBeforeMillis: Long): Int = 0
    }

    private class FakeSessionStore(
        private val sessions: List<SignalSessionStorage>,
    ) : LocalSessionStore {
        var lastStored: SignalSessionStorage? = null

        override suspend fun getSession(contactId: ContactId): SignalSessionStorage? =
            lastStored?.takeIf { it.contactId == contactId } ?: sessions.firstOrNull { it.contactId == contactId }

        override suspend fun getSessions(): List<SignalSessionStorage> = sessions

        override suspend fun putSession(session: SignalSessionStorage) {
            lastStored = session
        }
    }

    private class FakeContactStore(
        private val contacts: List<ContactSecurityStorage>,
    ) : LocalContactStore {
        var createdContacts = 0
        var recordedIdentityContactId: ContactId? = null

        override fun observeContacts(): Flow<List<Contact>> = emptyFlow()

        override suspend fun getContact(contactId: ContactId): Contact? = null

        override suspend fun getSecurityByMailboxId(mailboxId: String): ContactSecurityStorage? =
            contacts.firstOrNull { it.mailboxId == mailboxId }

        override suspend fun getSecurityByContactId(contactId: ContactId): ContactSecurityStorage? =
            contacts.firstOrNull { it.contactId == contactId }

        override suspend fun getAllSecurity(): List<ContactSecurityStorage> = contacts

        override suspend fun putContact(
            contact: Contact,
            keys: ContactKeyStorage,
        ) {
            createdContacts += 1
        }

        override suspend fun insertPendingContact(
            contact: Contact,
            keys: ContactKeyStorage,
        ) = com.lnight.valence.core.database.ContactInsertResult.Inserted

        override suspend fun commitSessionSetup(
            contactId: ContactId,
            session: SignalSessionStorage,
            identityKey: ImmutableBytes,
            conversation: Conversation,
        ) = com.lnight.valence.core.database.ContactSessionCommitResult.Committed

        override suspend fun recordPendingIdentity(
            contactId: ContactId,
            identityKey: ImmutableBytes,
        ): ContactIdentityUpdateResult {
            recordedIdentityContactId = contactId
            return ContactIdentityUpdateResult.Recorded
        }

        override suspend fun confirmPendingIdentity(
            contactId: ContactId,
            expectedIdentityKey: ImmutableBytes,
            trustState: ContactTrustState,
            safetyNumberHash: ImmutableBytes?,
            nowMillis: Long,
        ) = com.lnight.valence.core.database.ContactIdentityConfirmationStoreResult.Confirmed

        override suspend fun updateDeliveryKeyAndResumeOutbox(
            contactId: ContactId,
            deliveryKey: ImmutableBytes,
            nowMillis: Long,
            displayNameOverride: String?,
            acceptedGeneration: Long?,
        ): ContactDeliveryKeyUpdateResult = ContactDeliveryKeyUpdateResult.UnknownContact
    }

    private class FakeMessageStore(
        private val sessionStore: FakeSessionStore,
    ) : LocalMessageStore {
        var sealCount = 0
        var lastEnvelope: ImmutableBytes? = null

        override suspend fun enqueue(
            contactId: ContactId,
            message: Message,
        ): MessageEnqueueResult =
            MessageEnqueueResult.Failed(
                com.lnight.valence.core.model.repository.MessageEnqueueFailure.Persistence,
            )

        override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> = emptyFlow()

        override suspend fun getMessage(messageId: MessageId): Message? = null

        override suspend fun commitInbound(commit: InboundMessageCommit): InboundCommitResult =
            InboundCommitResult.Committed(InboundDisposition.Stored, 0)

        override suspend fun sealOutbound(
            messageId: MessageId,
            session: SignalSessionStorage,
            envelope: ImmutableBytes,
        ): MessageMutationResult {
            sealCount += 1
            sessionStore.lastStored = session
            lastEnvelope = envelope
            return MessageMutationResult.Updated
        }

        override suspend fun markSent(
            messageId: MessageId,
            serverTsMillis: Long,
        ): MessageMutationResult = MessageMutationResult.Updated
    }
}
