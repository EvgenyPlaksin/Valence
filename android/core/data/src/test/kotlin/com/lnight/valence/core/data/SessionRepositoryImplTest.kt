package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoFailure
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.KeyStore
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.PreKeyBundleValidator
import com.lnight.valence.core.crypto.RemotePreKeyBundle
import com.lnight.valence.core.crypto.SafetyNumber
import com.lnight.valence.core.crypto.SafetyNumberFingerprintHasher
import com.lnight.valence.core.crypto.SafetyNumberGenerator
import com.lnight.valence.core.crypto.SessionCipher
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.database.AccountStateStorage
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.LocalSessionStore
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.SignalSessionStorage
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactIdentityChangedEvent
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecFailure
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.network.http.NetworkPreKey
import com.lnight.valence.core.network.http.NetworkPreKeyBundle
import com.lnight.valence.core.network.http.PreKeyApi
import com.lnight.valence.core.network.http.PreKeyApiResult
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

class SessionRepositoryImplTest {
    private val contactId = ContactId("contact-1")
    private val localMailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
    private val remoteMailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")
    private val uuidMapper = MailboxUuidMapper()

    @Test
    fun `changed contact is blocked before anonymous prekey fetch`() =
        runBlocking {
            val contact =
                ContactSecurityStorage(
                    contactId = contactId,
                    mailboxId = remoteMailboxId.value,
                    identityKey = ImmutableBytes(byteArrayOf(1)),
                    pendingIdentityKey = ImmutableBytes(byteArrayOf(2)),
                    deliveryKey = ImmutableBytes(ByteArray(16)),
                    trustState = ContactTrustState.CHANGED,
                )
            val harness = harness(contact)

            assertEquals(SessionSetupResult.Blocked, harness.repository.ensureSession(contactId))
            assertEquals(0, harness.fetchCount())
            assertEquals(0, harness.operationFactory.openCount)
            assertNull(
                harness.repository.identityChanges.replayCache
                    .firstOrNull(),
            )
        }

    @Test
    fun `invalid signature on a changed identity does not mutate trust or emit an event`() =
        runBlocking {
            val contact =
                ContactSecurityStorage(
                    contactId = contactId,
                    mailboxId = remoteMailboxId.value,
                    identityKey = ImmutableBytes(byteArrayOf(1)),
                    pendingIdentityKey = null,
                    deliveryKey = ImmutableBytes(ByteArray(16)),
                    trustState = ContactTrustState.TOFU,
                )
            val harness =
                harness(
                    contact = contact,
                    validationResult = CryptoResult.Failure(CryptoFailure.InvalidSignature),
                )

            assertEquals(SessionSetupResult.InvalidBundle, harness.repository.ensureSession(contactId))
            assertEquals(1, harness.fetchCount())
            assertEquals(0, harness.operationFactory.openCount)
            assertNull(contact.pendingIdentityKey)
            assertEquals(ContactTrustState.TOFU, contact.trustState)
            assertEquals(emptyList<Any>(), harness.repository.identityChanges.replayCache)
        }

    @Test
    fun `verified replacement identity is stored as pending and emitted`() =
        runBlocking {
            val contact = contact(ContactTrustState.TOFU)
            val operation = FakeSignalStateOperation(localMailboxId)
            val harness = harness(contact, contactOperation = operation)
            val event = async(start = CoroutineStart.UNDISPATCHED) { harness.repository.identityChanges.first() }

            assertEquals(SessionSetupResult.IdentityChanged, harness.repository.ensureSession(contactId))
            assertEquals(
                ContactIdentityChangedEvent(contactId, remoteMailboxId),
                event.await(),
            )
            assertEquals(CryptoBytes(byteArrayOf(2)), operation.pendingIdentity)
            assertTrue(operation.closed)
        }

    @Test
    fun `existing session skips prekey fetch`() =
        runBlocking {
            val contact: ContactSecurityStorage = contact(ContactTrustState.TOFU)
            val harness = harness(contact, hasSession = true)

            assertEquals(SessionSetupResult.AlreadyEstablished, harness.repository.ensureSession(contactId))
            assertEquals(0, harness.fetchCount())
        }

    @Test
    fun `safety number uses pending identity while contact is changed`() =
        runBlocking {
            val pendingIdentity = ImmutableBytes(byteArrayOf(9, 8, 7))
            val contact =
                contact(
                    trustState = ContactTrustState.CHANGED,
                    pendingIdentityKey = pendingIdentity,
                )
            var comparedIdentity: ByteArray? = null
            val localOperation = FakeSignalStateOperation(localMailboxId)
            val harness =
                harness(
                    contact = contact,
                    localOperation = localOperation,
                    safetyNumberGenerator =
                        object : SafetyNumberGenerator {
                            override fun generate(
                                localStableId: ByteArray,
                                localIdentityKey: ByteArray,
                                remoteStableId: ByteArray,
                                remoteIdentityKey: ByteArray,
                            ): CryptoResult<SafetyNumber> {
                                comparedIdentity = remoteIdentityKey.copyOf()
                                return CryptoResult.Success(SafetyNumber("123", CryptoBytes(byteArrayOf(6))))
                            }
                        },
                    keyStore =
                        object : KeyStore by UnusedKeyStore {
                            override fun identityPublicKey(stateStore: SignalStateStore) =
                                CryptoResult.Success(CryptoBytes(byteArrayOf(1, 2, 3)))
                        },
                )

            val result = harness.repository.safetyNumber(contactId)

            assertTrue(result is ContactSafetyNumberResult.Available)
            assertEquals("123", (result as ContactSafetyNumberResult.Available).value.digits)
            assertEquals(pendingIdentity.copyBytes().toList(), comparedIdentity?.toList())
            assertTrue(localOperation.closed)
        }

    @Suppress("LongMethod", "ThrowsCount")
    private fun harness(
        contact: ContactSecurityStorage,
        validationResult: CryptoResult<Unit> = CryptoResult.Success(Unit),
        hasSession: Boolean = false,
        localOperation: SignalStateOperation? = null,
        contactOperation: SignalStateOperation? = null,
        keyStore: KeyStore = UnusedKeyStore,
        safetyNumberGenerator: SafetyNumberGenerator = UnusedSafetyNumberGenerator,
    ): Harness {
        var fetchCount = 0
        val preKeyApi =
            object : PreKeyApi {
                override suspend fun fetchPreKeyBundle(
                    mailboxId: String,
                    deliveryKey: ByteArray,
                ): PreKeyApiResult {
                    fetchCount += 1
                    return PreKeyApiResult.Success(
                        NetworkPreKeyBundle(
                            identityKey = byteArrayOf(2),
                            signedPreKey = NetworkPreKey(1, byteArrayOf(3), byteArrayOf(4)),
                            kyberPreKey = NetworkPreKey(2, byteArrayOf(5), byteArrayOf(6)),
                            oneTimePreKey = null,
                        ),
                    )
                }
            }
        val localKeyStore =
            proxy(LocalKeyStore::class.java) { method, _ ->
                when (method.name) {
                    "getAccountState" -> {
                        AccountStateStorage(
                            mailboxId = localMailboxId.value,
                            registrationState = RegistrationState.Registered,
                            nextSignedPreKeyId = 1,
                            nextOneTimePreKeyId = 1,
                            nextKyberPreKeyId = 1,
                            pendingDeliveryKey = null,
                            pendingDeliveryKeyHash = null,
                            pendingDeliveryKeyCreatedAtMillis = null,
                        )
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val contactStore =
            proxy(LocalContactStore::class.java) { method, arguments ->
                when {
                    method.name.startsWith("getSecurityByContactId") -> {
                        contact.takeIf { arguments?.firstOrNull() == contactId.value }
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val sessionStore =
            proxy(LocalSessionStore::class.java) { method, arguments ->
                when {
                    method.name.startsWith("getSession") -> {
                        if (hasSession && arguments?.firstOrNull() == contactId.value) {
                            SignalSessionStorage(
                                contactId,
                                ImmutableBytes(byteArrayOf(1)),
                                ImmutableBytes(byteArrayOf(2)),
                                1,
                                1,
                            )
                        } else {
                            null
                        }
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val database =
            proxy(ValenceDatabase::class.java) { method, _ ->
                when (method.name) {
                    "getKeyStore" -> localKeyStore
                    "getContactStore" -> contactStore
                    "getSessionStore" -> sessionStore
                    "close" -> Unit
                    else -> throw UnsupportedOperationException(method.name)
                }
            }
        val provider =
            object : ValenceDatabaseProvider {
                override suspend fun open(): DatabaseOpenResult = DatabaseOpenResult.Opened(database)

                override suspend fun close() = Unit
            }
        val operationFactory = RecordingOperationFactory(localOperation, contactOperation)
        val repository =
            SessionRepositoryImpl(
                databaseProvider = provider,
                preKeyApi = preKeyApi,
                bundleMapper = PreKeyBundleMapper(),
                bundleValidator =
                    object : PreKeyBundleValidator {
                        override fun validate(bundle: com.lnight.valence.core.crypto.RemotePreKeyBundle) =
                            validationResult
                    },
                sessionCipher = UnusedSessionCipher,
                operationFactory = operationFactory,
                keyStore = keyStore,
                safetyNumberGenerator = safetyNumberGenerator,
                fingerprintHasher = UnusedFingerprintHasher,
                mailboxUuidMapper = uuidMapper,
                identifierGenerator =
                    object : ContactIdentifierGenerator {
                        override fun newContactId() = ContactId("generated")

                        override fun newConversationId() =
                            com.lnight.valence.core.model
                                .ConversationId("generated")
                    },
                clock =
                    object : Clock {
                        override fun nowMillis() = 1L
                    },
                dispatchers =
                    object : DispatcherProvider {
                        override val main = Dispatchers.Unconfined
                        override val io = Dispatchers.Unconfined
                        override val default = Dispatchers.Unconfined
                    },
                contactOperations = ContactOperationCoordinator(),
                outboundWorkScheduler =
                    object : OutboundWorkScheduler {
                        override fun scheduleNow() = Unit

                        override fun scheduleAt(epochMillis: Long) = Unit
                    },
                identityChangeObserver = IdentityChangeEventHub(),
                quarantineReplayer =
                    object : InboundQuarantineReplayer {
                        override suspend fun replayForMailbox(mailboxId: String) = Unit
                    },
                plaintextCodec =
                    object : PlaintextCodec {
                        override fun encode(plaintext: Plaintext) =
                            PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)

                        override fun encodeControl(
                            control: PlaintextControl,
                            messageId: MessageId,
                            sentAtMillis: Long,
                        ) = PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)

                        override fun decode(bytes: ByteArray) =
                            PlaintextCodecResult.Failure(PlaintextCodecFailure.InvalidPayload)
                    },
            )
        return Harness(repository, operationFactory) { fetchCount }
    }

    private fun contact(
        trustState: ContactTrustState,
        pendingIdentityKey: ImmutableBytes? = null,
    ): ContactSecurityStorage =
        ContactSecurityStorage(
            contactId = contactId,
            mailboxId = remoteMailboxId.value,
            identityKey = ImmutableBytes(byteArrayOf(1)),
            pendingIdentityKey = pendingIdentityKey,
            deliveryKey = ImmutableBytes(ByteArray(16)),
            trustState = trustState,
        )

    private fun <T : Any> proxy(
        type: Class<T>,
        handler: (java.lang.reflect.Method, Array<out Any?>?) -> Any?,
    ): T {
        val invocationHandler =
            InvocationHandler { proxy, method, arguments ->
                when (method.name) {
                    "toString" -> type.simpleName
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === arguments?.firstOrNull()
                    else -> handler(method, arguments)
                }
            }
        return requireNotNull(type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type), invocationHandler)))
    }

    private data class Harness(
        val repository: SessionRepositoryImpl,
        val operationFactory: RecordingOperationFactory,
        private val fetchCountProvider: () -> Int,
    ) {
        fun fetchCount(): Int = fetchCountProvider.invoke()
    }

    private class RecordingOperationFactory(
        private val localOperation: SignalStateOperation?,
        private val contactOperation: SignalStateOperation?,
    ) : SignalStateOperationFactory {
        var openCount = 0

        override suspend fun openLocal(): SignalStateOperationResult {
            openCount += 1
            return localOperation?.let(SignalStateOperationResult::Opened)
                ?: error("Unexpected local operation")
        }

        override suspend fun openForContact(mailboxId: MailboxId): SignalStateOperationResult {
            openCount += 1
            return contactOperation?.let(SignalStateOperationResult::Opened)
                ?: error("Unexpected session operation")
        }

        override suspend fun openInboundSnapshot(): SignalStateOperationResult = error("unused")
    }

    private inner class FakeSignalStateOperation(
        override val localMailboxId: MailboxId,
    ) : SignalStateOperation {
        override val hasKeyMaterialFailure = false

        override val stateStore: SignalStateStore =
            proxy(SignalStateStore::class.java) { method, _ ->
                throw UnsupportedOperationException(method.name)
            }
        var closed = false
        var pendingIdentity: CryptoBytes? = null

        override fun contactForMailbox(mailboxId: MailboxId): ContactSecurityStorage? = null

        override suspend fun reservePreKeyIds(
            namespace: com.lnight.valence.core.database.PreKeyNamespace,
            count: Int,
        ) = error("Unused")

        override suspend fun persistRegistrationMaterial(
            material: com.lnight.valence.core.crypto.RegistrationKeyMaterial,
            mailboxId: String,
            deliveryKey: CryptoBytes,
        ) = error("Unused")

        override suspend fun commitInbound(request: InboundCommitRequest) = error("Unused")

        override suspend fun commitSessionSetup(
            identityKey: CryptoBytes,
            conversationId: com.lnight.valence.core.model.ConversationId,
            nowMillis: Long,
        ) = error("Unused")

        override suspend fun recordPendingIdentity(
            contactId: ContactId,
            identityKey: CryptoBytes,
        ): ContactIdentityUpdateResult {
            pendingIdentity = identityKey
            return ContactIdentityUpdateResult.Recorded
        }

        override suspend fun sealOutbound(
            messageId: com.lnight.valence.core.model.MessageId,
            envelope: ByteArray,
            updatedAtMillis: Long,
        ) = error("Unused")

        override fun close() {
            closed = true
        }
    }

    private object UnusedKeyStore : KeyStore {
        override fun createIdentityKeyPair(stateStore: com.lnight.valence.core.crypto.SignalStateStore) =
            CryptoResult.Failure(CryptoFailure.InvalidInput)

        override fun identityPublicKey(stateStore: com.lnight.valence.core.crypto.SignalStateStore) =
            CryptoResult.Failure(CryptoFailure.InvalidInput)
    }

    private object UnusedSessionCipher : SessionCipher {
        override fun processPreKeyBundle(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            bundle: com.lnight.valence.core.crypto.RemotePreKeyBundle,
            nowMillis: Long,
        ) = CryptoResult.Failure(CryptoFailure.InvalidInput)

        override fun encrypt(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            plaintext: ByteArray,
            nowMillis: Long,
        ) = CryptoResult.Failure(CryptoFailure.InvalidInput)

        override fun decrypt(
            stateStore: com.lnight.valence.core.crypto.SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            ciphertext: ByteArray,
            nowMillis: Long,
        ) = CryptoResult.Failure(CryptoFailure.InvalidInput)
    }

    private object UnusedSafetyNumberGenerator : SafetyNumberGenerator {
        override fun generate(
            localStableId: ByteArray,
            localIdentityKey: ByteArray,
            remoteStableId: ByteArray,
            remoteIdentityKey: ByteArray,
        ) = CryptoResult.Failure(CryptoFailure.InvalidInput)
    }

    private object UnusedFingerprintHasher : SafetyNumberFingerprintHasher {
        override fun sha256(scannableFingerprintBytes: ByteArray) = CryptoResult.Failure(CryptoFailure.InvalidInput)
    }
}
