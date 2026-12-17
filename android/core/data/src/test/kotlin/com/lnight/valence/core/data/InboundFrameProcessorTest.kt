package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.crypto.SealedUnsealResult
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.crypto.UnsealedMessage
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundDispositionResult
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalInboundStore
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecFailure
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.SenderProfile
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.coroutines.CoroutineContext

class InboundFrameProcessorTest {
    @Test
    @Suppress("LongMethod")
    fun `unknown sender profile is staged with session commit and no visible message`() =
        runBlocking {
            val senderMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
            val localMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")
            var stagedRequest: PendingSenderInboundRequest? = null
            var visibleCommit: InboundCommitRequest? = null
            val profile = SenderProfile("Riley", "AAAAAAAAAAAAAAAAAAAAAA", 1)
            val plaintext =
                Plaintext(
                    kind = MessageKind.Text,
                    messageId = MessageId("message-request"),
                    sentAt = 2_000L,
                    conversationId = ConversationId("conversation-remote"),
                    body = "hello",
                    replyToId = null,
                    senderProfile = profile,
                )
            val operation =
                object : SignalStateOperation {
                    override val stateStore: SignalStateStore = proxy(SignalStateStore::class.java) { _, _ -> null }
                    override val localMailboxId = localMailbox
                    override val hasKeyMaterialFailure = false

                    override fun contactForMailbox(mailboxId: MailboxId) = null

                    override suspend fun reservePreKeyIds(
                        namespace: com.lnight.valence.core.database.PreKeyNamespace,
                        count: Int,
                    ) = error("unused")

                    override suspend fun persistRegistrationMaterial(
                        material: com.lnight.valence.core.crypto.RegistrationKeyMaterial,
                        mailboxId: String,
                        deliveryKey: CryptoBytes,
                    ) = error("unused")

                    override suspend fun commitInbound(request: InboundCommitRequest): SignalStateCommitResult {
                        visibleCommit = request
                        return SignalStateCommitResult.Committed
                    }

                    override suspend fun commitPendingSenderInbound(
                        request: PendingSenderInboundRequest,
                    ): SignalStateCommitResult {
                        stagedRequest = request
                        return SignalStateCommitResult.Committed
                    }

                    override suspend fun commitSessionSetup(
                        identityKey: CryptoBytes,
                        conversationId: ConversationId,
                        nowMillis: Long,
                    ) = error("unused")

                    override suspend fun recordPendingIdentity(
                        contactId: ContactId,
                        identityKey: CryptoBytes,
                    ) = ContactIdentityUpdateResult.Recorded

                    override suspend fun sealOutbound(
                        messageId: MessageId,
                        envelope: ByteArray,
                        updatedAtMillis: Long,
                    ) = error("unused")

                    override fun close() = Unit
                }
            val database = createDatabase(null)
            val processor =
                InboundFrameProcessor(
                    databaseProvider =
                        object : ValenceDatabaseProvider {
                            override suspend fun open() = DatabaseOpenResult.Opened(database)

                            override suspend fun close() = Unit
                        },
                    operationFactory =
                        object : SignalStateOperationFactory {
                            override suspend fun openLocal() = error("unused")

                            override suspend fun openForContact(mailboxId: MailboxId) = error("unused")

                            override suspend fun openInboundSnapshot() = SignalStateOperationResult.Opened(operation)
                        },
                    sealedSender =
                        object : SealedSender {
                            override fun seal(
                                stateStore: SignalStateStore,
                                localMailboxId: MailboxId,
                                remoteMailboxId: MailboxId,
                                senderCertificate: ByteArray,
                                plaintext: ByteArray,
                            ): CryptoResult<ByteArray> = error("unused")

                            override fun unseal(
                                stateStore: SignalStateStore,
                                localMailboxId: MailboxId,
                                envelope: ByteArray,
                                serverTsMillis: Long,
                            ) = SealedUnsealResult.Decrypted(
                                UnsealedMessage(
                                    senderMailboxId = senderMailbox,
                                    senderIdentityKey = CryptoBytes(byteArrayOf(1)),
                                    plaintext = CryptoBytes(byteArrayOf(2)),
                                ),
                            )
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

                            override fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext> =
                                PlaintextCodecResult.Success(DecodedPlaintext.Message(plaintext))
                        },
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = MessageId("request-id")

                            override fun newConversationId() = error("unused")
                        },
                    identityChangeObserver = IdentityChangeEventHub(),
                    contactOperations = ContactOperationCoordinator(),
                    outboundDrainCoordinator =
                        object : OutboundDrainCoordinator {
                            override suspend fun drainDue(): Long? = null
                        },
                    attachmentDownloadWorkScheduler = NoOpAttachmentDownloadWorkScheduler,
                    dispatchers =
                        object : DispatcherProvider {
                            override val main: CoroutineContext = Dispatchers.Unconfined
                            override val io: CoroutineContext = Dispatchers.Unconfined
                            override val default: CoroutineContext = Dispatchers.Unconfined
                        },
                    clock =
                        object : Clock {
                            override fun nowMillis() = 3_000L
                        },
                )

            assertEquals(17L, processor.process(1L, 2_000L, byteArrayOf(3)))
            assertNull(visibleCommit)
            assertEquals(InboundDisposition.MessageRequest, stagedRequest?.disposition)
            assertEquals(senderMailbox.value, stagedRequest?.senderMailboxId?.value)
            assertEquals("Riley", stagedRequest?.messageRequest?.displayName)
            assertEquals(1L, stagedRequest?.messageRequest?.deliveryKeyGeneration)
            assertEquals("message-request", stagedRequest?.messageRequest?.messageId)
            assertEquals(
                InboundDisposition.MessageRequest,
                stagedRequest?.disposition,
            )
        }

    @Test
    @Suppress("LongMethod")
    fun `delivery receipt is settled without storing a message or draining outbound work`() =
        runBlocking {
            val contactId = ContactId("sender-contact")
            val senderMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
            val localMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")
            val contact =
                ContactSecurityStorage(
                    contactId = contactId,
                    mailboxId = senderMailbox.value,
                    identityKey = ImmutableBytes(byteArrayOf(1)),
                    pendingIdentityKey = null,
                    deliveryKey = ImmutableBytes(ByteArray(16)),
                    trustState = ContactTrustState.TOFU,
                )
            var committedRequest: InboundCommitRequest? = null
            var conversationIdsCreated = 0
            var drainCount = 0
            val operation =
                object : SignalStateOperation {
                    override val stateStore: SignalStateStore = proxy(SignalStateStore::class.java) { _, _ -> null }
                    override val localMailboxId = localMailbox
                    override val hasKeyMaterialFailure = false

                    override fun contactForMailbox(mailboxId: MailboxId) = contact.takeIf { mailboxId == senderMailbox }

                    override suspend fun reservePreKeyIds(
                        namespace: com.lnight.valence.core.database.PreKeyNamespace,
                        count: Int,
                    ) = error("unused")

                    override suspend fun persistRegistrationMaterial(
                        material: com.lnight.valence.core.crypto.RegistrationKeyMaterial,
                        mailboxId: String,
                        deliveryKey: CryptoBytes,
                    ) = error("unused")

                    override suspend fun commitInbound(request: InboundCommitRequest): SignalStateCommitResult {
                        committedRequest = request
                        return SignalStateCommitResult.Committed
                    }

                    override suspend fun commitSessionSetup(
                        identityKey: CryptoBytes,
                        conversationId: ConversationId,
                        nowMillis: Long,
                    ) = error("unused")

                    override suspend fun recordPendingIdentity(
                        contactId: ContactId,
                        identityKey: CryptoBytes,
                    ) = ContactIdentityUpdateResult.Recorded

                    override suspend fun sealOutbound(
                        messageId: MessageId,
                        envelope: ByteArray,
                        updatedAtMillis: Long,
                    ) = error("unused")

                    override fun close() = Unit
                }
            val database = createDatabase(contact)
            val processor =
                InboundFrameProcessor(
                    databaseProvider =
                        object : ValenceDatabaseProvider {
                            override suspend fun open() = DatabaseOpenResult.Opened(database)

                            override suspend fun close() = Unit
                        },
                    operationFactory =
                        object : SignalStateOperationFactory {
                            override suspend fun openLocal() = error("unused")

                            override suspend fun openForContact(mailboxId: MailboxId) = error("unused")

                            override suspend fun openInboundSnapshot() = SignalStateOperationResult.Opened(operation)
                        },
                    sealedSender =
                        object : SealedSender {
                            override fun seal(
                                stateStore: SignalStateStore,
                                localMailboxId: MailboxId,
                                remoteMailboxId: MailboxId,
                                senderCertificate: ByteArray,
                                plaintext: ByteArray,
                            ): CryptoResult<ByteArray> = error("unused")

                            override fun unseal(
                                stateStore: SignalStateStore,
                                localMailboxId: MailboxId,
                                envelope: ByteArray,
                                serverTsMillis: Long,
                            ) = SealedUnsealResult.Decrypted(
                                UnsealedMessage(
                                    senderMailboxId = senderMailbox,
                                    senderIdentityKey = CryptoBytes(byteArrayOf(1)),
                                    plaintext = CryptoBytes(byteArrayOf(2)),
                                ),
                            )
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

                            override fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext> =
                                PlaintextCodecResult.Success(
                                    DecodedPlaintext.Control(
                                        messageId = MessageId("receipt-control"),
                                        sentAtMillis = 2_000L,
                                        value = PlaintextControl.DeliveryReceipt(listOf(MessageId("message-1"))),
                                    ),
                                )
                        },
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = error("unused")

                            override fun newConversationId() =
                                ConversationId("unused").also {
                                    conversationIdsCreated += 1
                                }
                        },
                    identityChangeObserver = IdentityChangeEventHub(),
                    contactOperations = ContactOperationCoordinator(),
                    outboundDrainCoordinator =
                        object : OutboundDrainCoordinator {
                            override suspend fun drainDue(): Long? {
                                drainCount += 1
                                return null
                            }
                        },
                    attachmentDownloadWorkScheduler = NoOpAttachmentDownloadWorkScheduler,
                    dispatchers =
                        object : DispatcherProvider {
                            override val main: CoroutineContext = Dispatchers.Unconfined
                            override val io: CoroutineContext = Dispatchers.Unconfined
                            override val default: CoroutineContext = Dispatchers.Unconfined
                        },
                    clock =
                        object : Clock {
                            override fun nowMillis() = 3_000L
                        },
                )

            assertEquals(17L, processor.process(1L, 2_000L, byteArrayOf(3)))
            assertEquals(0, conversationIdsCreated)
            assertEquals(0, drainCount)
            assertNull(committedRequest?.message)
            assertEquals(
                PlaintextControl.DeliveryReceipt(listOf(MessageId("message-1"))),
                committedRequest?.control,
            )
            assertEquals(InboundDisposition.DeliveryReceipt, committedRequest?.disposition)
            assertTrue(committedRequest?.allowSettledReplay == false)
        }

    private fun createDatabase(contact: ContactSecurityStorage?): ValenceDatabase {
        val contactStore =
            proxy(LocalContactStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getSecurityByMailboxId" -> contact
                    else -> error("unused")
                }
            }
        val inboundStore =
            proxy(LocalInboundStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "isSettled" -> false
                    "confirmedCursor" -> 17L
                    "recordDisposition" -> InboundDispositionResult.Settled(17L)
                    "observeUnknownSenderCount" -> emptyFlow<Int>()
                    else -> error("unused")
                }
            }
        return proxy(ValenceDatabase::class.java) { method, _ ->
            when (method.name.substringBefore('-')) {
                "getContactStore" -> contactStore
                "getInboundStore" -> inboundStore
                "close" -> Unit
                else -> error("unused")
            }
        }
    }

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
}
