package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoFailure
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.DeliveryKeyGenerator
import com.lnight.valence.core.crypto.GeneratedDeliveryKey
import com.lnight.valence.core.crypto.IdentitySigner
import com.lnight.valence.core.crypto.KeyMaterialWrapper
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.PreKeyProvider
import com.lnight.valence.core.crypto.SenderCertificateValidator
import com.lnight.valence.core.crypto.WrappedKeyMaterial
import com.lnight.valence.core.database.AccountStateStorage
import com.lnight.valence.core.database.ContactDeliveryKeyUpdateResult
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ControlOutboxEnqueue
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryKeyStorage
import com.lnight.valence.core.database.IdentityKeyStorage
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundCommitResult
import com.lnight.valence.core.database.InboundMessageCommit
import com.lnight.valence.core.database.KyberPreKeyRole
import com.lnight.valence.core.database.KyberPreKeyStorage
import com.lnight.valence.core.database.LocalAttachmentStore
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalConversationStore
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.LocalMessageStore
import com.lnight.valence.core.database.LocalOutboxStore
import com.lnight.valence.core.database.LocalPreferencesStore
import com.lnight.valence.core.database.LocalSessionStore
import com.lnight.valence.core.database.MessageMutationResult
import com.lnight.valence.core.database.OneTimePreKeyStorage
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.database.RegistrationKeySetStorage
import com.lnight.valence.core.database.RegistrationState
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
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.network.http.AnonymousAuthApi
import com.lnight.valence.core.network.http.AuthenticatedTokenProvider
import com.lnight.valence.core.network.http.KeyManagementApi
import com.lnight.valence.core.network.http.LoginPayload
import com.lnight.valence.core.network.http.NetworkAccessToken
import com.lnight.valence.core.network.http.NetworkChallenge
import com.lnight.valence.core.network.http.NetworkKeyStatus
import com.lnight.valence.core.network.http.NetworkPreKey
import com.lnight.valence.core.network.http.NetworkResult
import com.lnight.valence.core.network.http.RegistrationPayload
import com.lnight.valence.core.network.http.SenderCertificateApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Provider
import kotlin.coroutines.CoroutineContext
import com.lnight.valence.core.crypto.KeyStore as CryptoKeyStore

class AuthRepositoryImplTest {
    @Test
    fun `delivery key candidate survives network failure and is reused until acknowledged`() =
        runBlocking {
            val localKeyStore = RotationKeyStore()
            val generated = AtomicInteger()
            val deliveryKeyGenerator =
                object : DeliveryKeyGenerator {
                    override fun generate(): CryptoResult<GeneratedDeliveryKey> {
                        generated.incrementAndGet()
                        return CryptoResult.Success(
                            GeneratedDeliveryKey(CryptoBytes(byteArrayOf(1, 2, 3)), CryptoBytes(ByteArray(32) { 9 })),
                        )
                    }

                    override fun hash(key: ByteArray): CryptoResult<CryptoBytes> =
                        CryptoResult.Success(CryptoBytes(ByteArray(32) { 9 }))

                    override fun verify(
                        key: ByteArray,
                        expectedSha256: ByteArray,
                    ): Boolean = true
                }
            val keyApi = RotationKeyManagementApi()
            val repository =
                repository(
                    localKeyStore = localKeyStore,
                    deliveryKeyGenerator = deliveryKeyGenerator,
                    keyManagementApi = keyApi,
                )

            keyApi.nextResult = NetworkResult.TransportFailure
            assertEquals(AuthOperationResult.NetworkFailure, repository.rotateDeliveryKey())
            val pendingCandidate = localKeyStore.accountState.pendingDeliveryKey?.copyBytes()
            assertArrayEquals(byteArrayOf(1, 2, 3), pendingCandidate)
            assertNull(localKeyStore.activeDeliveryKey)

            keyApi.nextResult = NetworkResult.Success(Unit, 204)
            assertEquals(AuthOperationResult.Completed, repository.rotateDeliveryKey())
            assertEquals(1, generated.get())
            assertArrayEquals(byteArrayOf(1, 2, 3), localKeyStore.activeDeliveryKey?.keyBytes?.copyBytes())
            assertNull(localKeyStore.accountState.pendingDeliveryKey)
            assertArrayEquals(ByteArray(32) { 9 }, keyApi.updatedHash)
        }

    @Test
    fun `rotation notices are queued only for nonblocked contacts`() =
        runBlocking {
            val localKeyStore = RotationKeyStore()
            val keyApi =
                RotationKeyManagementApi().apply {
                    nextResult = NetworkResult.Success(Unit, 204)
                }
            val active = contactSecurity("active", blocked = false)
            val blocked = contactSecurity("blocked", blocked = true)
            val repository =
                repository(
                    localKeyStore = localKeyStore,
                    deliveryKeyGenerator = rotationGenerator(),
                    keyManagementApi = keyApi,
                    contacts = listOf(active, blocked),
                )

            assertEquals(AuthOperationResult.Completed, repository.rotateDeliveryKey())

            assertEquals(listOf("active"), localKeyStore.enqueuedNotices.map { it.contactId.value })
            assertEquals(2L, localKeyStore.enqueuedNotices.single().generation)
        }

    private fun repository(
        localKeyStore: RotationKeyStore,
        deliveryKeyGenerator: DeliveryKeyGenerator,
        keyManagementApi: RotationKeyManagementApi,
        contacts: List<ContactSecurityStorage> = emptyList(),
    ): AuthRepositoryImpl {
        val contactStore =
            Proxy.newProxyInstance(
                LocalContactStore::class.java.classLoader,
                arrayOf(LocalContactStore::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getAllSecurity" -> contacts
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as LocalContactStore
        val database =
            object : ValenceDatabase {
                override val keyStore: LocalKeyStore = localKeyStore
                override val sessionStore: LocalSessionStore = UnusedSessionStore
                override val contactStore: LocalContactStore = contactStore
                override val conversationStore: LocalConversationStore = UnusedConversationStore
                override val messageStore: LocalMessageStore = UnusedMessageStore
                override val attachmentStore: LocalAttachmentStore = EmptyLocalAttachmentStore
                override val inboundStore = NoOpInboundStore
                override val messageRequestStore = NoOpMessageRequestStore
                override val outboxStore: LocalOutboxStore = UnusedOutboxStore
                override val notificationStore = NoOpNotificationStore
                override val preferencesStore: LocalPreferencesStore =
                    object : LocalPreferencesStore {
                        override fun observe(): Flow<AppPreferences?> = emptyFlow()

                        override suspend fun get(): AppPreferences? = null

                        override suspend fun put(preferences: AppPreferences) = Unit
                    }

                override fun close() = Unit
            }
        return AuthRepositoryImpl(
            databaseProvider =
                object : ValenceDatabaseProvider {
                    override suspend fun open(): DatabaseOpenResult = DatabaseOpenResult.Opened(database)

                    override suspend fun close() = Unit
                },
            operationFactory = UnusedSignalStateOperationFactory,
            keyStore = UnusedCryptoKeyStore,
            signer = UnusedSigner,
            preKeyProvider = UnusedPreKeyProvider,
            deliveryKeyGenerator = deliveryKeyGenerator,
            certificateValidator = UnusedCertificateValidator,
            mailboxUuidMapper = MailboxUuidMapper(),
            recordMapper =
                CryptoRecordStorageMapper(
                    object : KeyMaterialWrapper {
                        override fun wrap(
                            alias: String,
                            plaintext: ByteArray,
                        ): CryptoResult<WrappedKeyMaterial> = CryptoResult.Failure(CryptoFailure.CryptographicOperation)

                        override fun unwrap(material: WrappedKeyMaterial): CryptoResult<ByteArray> =
                            CryptoResult.Failure(CryptoFailure.CryptographicOperation)
                    },
                ),
            anonymousAuthApi = UnusedAnonymousAuthApi,
            senderCertificateApi = Provider { UnusedSenderCertificateApi },
            keyManagementApi = Provider { keyManagementApi },
            plaintextCodec =
                object : PlaintextCodec {
                    override fun encode(plaintext: Plaintext): PlaintextCodecResult<ByteArray> = error("unused")

                    override fun encodeControl(
                        control: PlaintextControl,
                        messageId: MessageId,
                        sentAtMillis: Long,
                    ): PlaintextCodecResult<ByteArray> = PlaintextCodecResult.Success(byteArrayOf(1))

                    override fun decode(
                        bytes: ByteArray,
                    ): PlaintextCodecResult<com.lnight.valence.core.model.DecodedPlaintext> = error("unused")
                },
            outboundWorkScheduler =
                object : OutboundWorkScheduler {
                    override fun scheduleNow() = Unit

                    override fun scheduleAt(epochMillis: Long) = Unit
                },
            dispatchers = TestDispatchers,
            clock = FixedClock,
        )
    }

    private fun rotationGenerator(): DeliveryKeyGenerator =
        object : DeliveryKeyGenerator {
            override fun generate(): CryptoResult<GeneratedDeliveryKey> =
                CryptoResult.Success(
                    GeneratedDeliveryKey(CryptoBytes(byteArrayOf(1, 2, 3)), CryptoBytes(ByteArray(32) { 9 })),
                )

            override fun hash(key: ByteArray): CryptoResult<CryptoBytes> =
                CryptoResult.Success(CryptoBytes(ByteArray(32) { 9 }))

            override fun verify(
                key: ByteArray,
                expectedSha256: ByteArray,
            ): Boolean = true
        }

    private fun contactSecurity(
        id: String,
        blocked: Boolean,
    ): ContactSecurityStorage =
        ContactSecurityStorage(
            contactId = ContactId(id),
            mailboxId = "mbx_$id",
            identityKey = null,
            pendingIdentityKey = null,
            deliveryKey = ImmutableBytes(ByteArray(16)),
            trustState = ContactTrustState.PENDING_TOFU,
            blocked = blocked,
        )

    private class RotationKeyManagementApi : KeyManagementApi {
        var nextResult: NetworkResult<Unit> = NetworkResult.TransportFailure
        var updatedHash: ByteArray? = null

        override suspend fun status(): NetworkResult<NetworkKeyStatus> =
            NetworkResult.Success(NetworkKeyStatus(0, 0), 200)

        override suspend fun replaceSignedPreKeys(
            signedPreKey: NetworkPreKey,
            kyberPreKey: NetworkPreKey,
        ): NetworkResult<Unit> = error("unused")

        override suspend fun uploadOneTimePreKeys(preKeys: List<NetworkPreKey>): NetworkResult<NetworkKeyStatus> =
            error("unused")

        override suspend fun uploadOneTimeKyberPreKeys(preKeys: List<NetworkPreKey>): NetworkResult<NetworkKeyStatus> =
            error("unused")

        override suspend fun updateDeliveryKey(deliveryKeyHash: ByteArray): NetworkResult<Unit> {
            updatedHash = deliveryKeyHash.copyOf()
            return nextResult
        }
    }

    private class RotationKeyStore : LocalKeyStore {
        var enqueuedNotices: List<ControlOutboxEnqueue> = emptyList()
        var accountState =
            AccountStateStorage(
                mailboxId = "mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa",
                registrationState = RegistrationState.Registered,
                nextSignedPreKeyId = 1,
                nextOneTimePreKeyId = 1,
                nextKyberPreKeyId = 1,
                pendingDeliveryKey = null,
                pendingDeliveryKeyHash = null,
                pendingDeliveryKeyCreatedAtMillis = null,
                nextDeliveryKeyGeneration = 2,
            )
        var activeDeliveryKey: DeliveryKeyStorage? = null

        override suspend fun getAccountState(): AccountStateStorage? = accountState

        override suspend fun persistRegistrationState(
            mailboxId: String,
            registrationState: RegistrationState,
        ) = error("unused")

        override suspend fun updateRegistrationState(registrationState: RegistrationState) = error("unused")

        override suspend fun reservePreKeyIds(
            namespace: PreKeyNamespace,
            count: Int,
        ): PreKeyIdReservation = error("unused")

        override suspend fun setPendingDeliveryKey(
            key: ImmutableBytes,
            hash: ImmutableBytes,
            createdAtMillis: Long,
            generation: Long,
        ): Boolean {
            accountState =
                requireNotNull(accountState).copy(
                    pendingDeliveryKey = key,
                    pendingDeliveryKeyHash = hash,
                    pendingDeliveryKeyCreatedAtMillis = createdAtMillis,
                    pendingDeliveryKeyGeneration = generation,
                )
            return true
        }

        override suspend fun promotePendingDeliveryKeyAndEnqueueNotices(
            generation: Long,
            notices: List<ControlOutboxEnqueue>,
        ): Boolean {
            enqueuedNotices = notices
            val account = requireNotNull(accountState)
            activeDeliveryKey =
                DeliveryKeyStorage(
                    requireNotNull(account.pendingDeliveryKey),
                    requireNotNull(account.pendingDeliveryKeyCreatedAtMillis),
                )
            accountState =
                account.copy(
                    pendingDeliveryKey = null,
                    pendingDeliveryKeyHash = null,
                    pendingDeliveryKeyCreatedAtMillis = null,
                    pendingDeliveryKeyGeneration = null,
                    nextDeliveryKeyGeneration = generation + 1,
                )
            return true
        }

        override suspend fun getIdentityKey(): IdentityKeyStorage? = null

        override suspend fun putIdentityKey(key: IdentityKeyStorage) = error("unused")

        override suspend fun getRegistrationId(): Int? = null

        override suspend fun putRegistrationId(registrationId: Int) = error("unused")

        override suspend fun putRegistrationKeySet(keys: RegistrationKeySetStorage) = error("unused")

        override suspend fun putSignedPreKey(preKey: SignedPreKeyStorage) = error("unused")

        override suspend fun getSignedPreKey(preKeyId: Int): SignedPreKeyStorage? = null

        override suspend fun getSignedPreKeys(): List<SignedPreKeyStorage> = emptyList()

        override suspend fun replaceLastResortKyberPreKey(
            preKey: KyberPreKeyStorage,
            retiredAtMillis: Long,
        ) = error("unused")

        override suspend fun putOneTimeKyberPreKeys(preKeys: List<KyberPreKeyStorage>) = error("unused")

        override suspend fun putOneTimePreKeys(preKeys: List<OneTimePreKeyStorage>) = error("unused")

        override suspend fun markOneTimePreKeysUploaded(preKeyIds: List<Int>) = error("unused")

        override suspend fun markOneTimeKyberPreKeysUploaded(preKeyIds: List<Int>) = error("unused")

        override suspend fun replaceSignedKeyPair(
            signedPreKey: SignedPreKeyStorage,
            lastResortKyberPreKey: KyberPreKeyStorage,
            retiredAtMillis: Long,
        ) = error("unused")

        override suspend fun putPendingSignedKeyPair(
            signedPreKey: SignedPreKeyStorage,
            lastResortKyberPreKey: KyberPreKeyStorage,
        ) = error("unused")

        override suspend fun activateSignedKeyPair(
            signedPreKeyId: Int,
            kyberPreKeyId: Int,
            retiredAtMillis: Long,
        ) = error("unused")

        override suspend fun getOneTimePreKey(preKeyId: Int): OneTimePreKeyStorage? = null

        override suspend fun getOneTimePreKeys(): List<OneTimePreKeyStorage> = emptyList()

        override suspend fun getKyberPreKey(preKeyId: Int): KyberPreKeyStorage? = null

        override suspend fun getKyberPreKeys(): List<KyberPreKeyStorage> = emptyList()

        override suspend fun getDeliveryKey(): DeliveryKeyStorage? = activeDeliveryKey

        override suspend fun putDeliveryKey(key: DeliveryKeyStorage) {
            activeDeliveryKey = key
        }

        override suspend fun getSenderCertificate(): SenderCertificateStorage? = null

        override suspend fun putSenderCertificate(certificate: SenderCertificateStorage) = error("unused")

        override suspend fun deleteOneTimePreKey(preKeyId: Int) = error("unused")

        override suspend fun deleteOneTimeKyberPreKey(preKeyId: Int) = error("unused")

        override suspend fun purgeRetiredKyberPreKeys(retiredBeforeMillis: Long): Int = 0

        override suspend fun purgeRetiredSignedPreKeys(retiredBeforeMillis: Long): Int = 0
    }

    private object UnusedCryptoKeyStore : CryptoKeyStore {
        override fun createIdentityKeyPair(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
        ): CryptoResult<CryptoBytes> = error("unused")

        override fun identityPublicKey(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
        ): CryptoResult<CryptoBytes> = error("unused")
    }

    private object UnusedSigner : IdentitySigner {
        override fun sign(
            payload: ByteArray,
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
        ): CryptoResult<ByteArray> = error("unused")
    }

    private object UnusedPreKeyProvider : PreKeyProvider {
        override fun createRegistrationMaterial(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            signedPreKeyId: Int,
            lastResortKyberPreKeyId: Int,
            oneTimePreKeyIds: List<Int>,
            oneTimeKyberPreKeyIds: List<Int>,
            createdAtMillis: Long,
        ) = error("unused")

        override fun createOneTimePreKeys(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            ids: List<Int>,
        ) = error("unused")

        override fun createOneTimeKyberPreKeys(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            ids: List<Int>,
            createdAtMillis: Long,
        ) = error("unused")

        override fun createSignedKeyPair(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            signedPreKeyId: Int,
            lastResortKyberPreKeyId: Int,
            createdAtMillis: Long,
        ) = error("unused")
    }

    private object UnusedCertificateValidator : SenderCertificateValidator {
        override fun validate(
            certificate: ByteArray,
            nowMillis: Long,
        ) = error("unused")
    }

    private object UnusedSignalStateOperationFactory : SignalStateOperationFactory {
        override suspend fun openLocal() = error("unused")

        override suspend fun openForContact(mailboxId: com.lnight.valence.core.model.MailboxId) = error("unused")

        override suspend fun openInboundSnapshot() = error("unused")
    }

    private object UnusedAnonymousAuthApi : AnonymousAuthApi {
        override fun decodeChallengeBytes(challenge: String): ByteArray? = null

        override suspend fun challenge(): NetworkResult<NetworkChallenge> = error("unused")

        override suspend fun register(payload: RegistrationPayload): NetworkResult<NetworkAccessToken> = error("unused")

        override suspend fun login(payload: LoginPayload): NetworkResult<NetworkAccessToken> = error("unused")

        override suspend fun registrationProof(
            challenge: ByteArray,
            mailboxId: String,
            identityKey: ByteArray,
            deliveryKeyHash: ByteArray,
        ): ByteArray = error("unused")

        override suspend fun loginProof(
            challenge: ByteArray,
            mailboxId: String,
        ): ByteArray = error("unused")
    }

    private object UnusedSenderCertificateApi : SenderCertificateApi {
        override suspend fun fetch() = error("unused")
    }

    private object UnusedSessionStore : LocalSessionStore {
        override suspend fun getSession(contactId: ContactId): SignalSessionStorage? = error("unused")

        override suspend fun getSessions(): List<SignalSessionStorage> = error("unused")

        override suspend fun putSession(session: SignalSessionStorage) = error("unused")
    }

    private object UnusedContactStore : LocalContactStore {
        override fun observeContacts(): Flow<List<Contact>> = emptyFlow()

        override suspend fun getContact(contactId: ContactId): Contact? = error("unused")

        override suspend fun getSecurityByMailboxId(mailboxId: String): ContactSecurityStorage? = error("unused")

        override suspend fun getAllSecurity(): List<ContactSecurityStorage> = emptyList()

        override suspend fun getSecurityByContactId(contactId: ContactId): ContactSecurityStorage? = error("unused")

        override suspend fun putContact(
            contact: Contact,
            keys: ContactKeyStorage,
        ) = error("unused")

        override suspend fun insertPendingContact(
            contact: Contact,
            keys: ContactKeyStorage,
        ) = error("unused")

        override suspend fun commitSessionSetup(
            contactId: ContactId,
            session: SignalSessionStorage,
            identityKey: ImmutableBytes,
            conversation: Conversation,
        ) = error("unused")

        override suspend fun recordPendingIdentity(
            contactId: ContactId,
            identityKey: ImmutableBytes,
        ) = error("unused")

        override suspend fun confirmPendingIdentity(
            contactId: ContactId,
            expectedIdentityKey: ImmutableBytes,
            trustState: com.lnight.valence.core.model.ContactTrustState,
            safetyNumberHash: ImmutableBytes?,
            nowMillis: Long,
        ) = error("unused")

        override suspend fun updateDeliveryKeyAndResumeOutbox(
            contactId: ContactId,
            deliveryKey: ImmutableBytes,
            nowMillis: Long,
            displayNameOverride: String?,
            acceptedGeneration: Long?,
        ): ContactDeliveryKeyUpdateResult = error("unused")
    }

    private object UnusedConversationStore : LocalConversationStore {
        override fun observeConversations(): Flow<List<Conversation>> = emptyFlow()

        override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> = emptyFlow()

        override fun observeSummaries(): Flow<List<com.lnight.valence.core.model.ConversationSummary>> = emptyFlow()

        override suspend fun putConversation(conversation: Conversation) = error("unused")
    }

    private object UnusedMessageStore : LocalMessageStore {
        override suspend fun enqueue(
            contactId: ContactId,
            message: Message,
        ) = error("unused")

        override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> = emptyFlow()

        override suspend fun getMessage(messageId: MessageId): Message? = error("unused")

        override suspend fun commitInbound(commit: InboundMessageCommit): InboundCommitResult = error("unused")

        override suspend fun sealOutbound(
            messageId: MessageId,
            session: SignalSessionStorage,
            envelope: ImmutableBytes,
        ): MessageMutationResult = error("unused")

        override suspend fun markSent(
            messageId: MessageId,
            serverTsMillis: Long,
        ): MessageMutationResult = error("unused")
    }

    private object UnusedOutboxStore : LocalOutboxStore {
        override suspend fun dueItems(nowMillis: Long): List<StoredOutboxItem> = error("unused")

        override suspend fun scheduleRetry(
            messageId: MessageId,
            attemptCount: Int,
            nextAttemptAtMillis: Long,
            lastErrorCode: Int?,
        ): Boolean = error("unused")

        override suspend fun failExpired(nowMillis: Long): Int = error("unused")
    }

    private object TestDispatchers : DispatcherProvider {
        override val main: CoroutineContext = Dispatchers.Unconfined
        override val io: CoroutineContext = Dispatchers.Unconfined
        override val default: CoroutineContext = Dispatchers.Unconfined
    }

    private object FixedClock : Clock {
        override fun nowMillis(): Long = 1_000L
    }
}
