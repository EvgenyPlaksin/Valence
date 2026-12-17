package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.crypto.SealedUnsealResult
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.crypto.UnsealedMessage
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ControlOutboxState
import com.lnight.valence.core.database.ControlOutboxStorage
import com.lnight.valence.core.database.DELIVERY_RECEIPT_CONTROL_KIND
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryReceiptOutboxCandidate
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundDispositionResult
import com.lnight.valence.core.database.LocalContactStore
import com.lnight.valence.core.database.LocalInboundStore
import com.lnight.valence.core.database.LocalKeyStore
import com.lnight.valence.core.database.LocalMessageStore
import com.lnight.valence.core.database.LocalOutboxStore
import com.lnight.valence.core.database.MessageMutationResult
import com.lnight.valence.core.database.SenderCertificateStorage
import com.lnight.valence.core.database.SignalSessionStorage
import com.lnight.valence.core.database.StoredControlOutboxItem
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.model.repository.SessionRepository
import com.lnight.valence.core.network.http.AnonymousDeliveryApi
import com.lnight.valence.core.network.http.AnonymousSendResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import javax.inject.Provider
import kotlin.coroutines.CoroutineContext

class DeliveryReceiptFlowTest {
    @Test
    @Suppress("LongMethod")
    fun `committed inbound message drains encrypted receipt and promotes sender message`() =
        runBlocking {
            val aliceId = ContactId("alice-contact")
            val bobId = ContactId("bob-contact")
            val aliceMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")
            val bobMailbox = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
            val aliceContact = contact(aliceId, bobMailbox)
            val bobContact = contact(aliceId, aliceMailbox)
            val clock = MutableClock(2_000L)
            val controls = mutableMapOf<String, StoredControlOutboxItem>()
            val api = RecordingApi()
            val bobMessageId = MessageId("bob-message-1")
            var bobMessageStatus = MessageStatus.Sent
            var aliceInboundRequest: InboundCommitRequest? = null
            var bobInboundRequest: InboundCommitRequest? = null
            var bobDrainCount = 0

            val aliceOutbox =
                object : LocalOutboxStore {
                    override suspend fun dueItems(nowMillis: Long) =
                        emptyList<com.lnight.valence.core.database.StoredOutboxItem>()

                    override suspend fun scheduleRetry(
                        messageId: MessageId,
                        attemptCount: Int,
                        nextAttemptAtMillis: Long,
                        lastErrorCode: Int?,
                    ) = false

                    override suspend fun failExpired(nowMillis: Long) = 0

                    override suspend fun dueControlItems(nowMillis: Long) =
                        controls.values.filter {
                            it.control.state == ControlOutboxState.READY &&
                                it.control.nextAttemptAtMillis <= nowMillis
                        }

                    override suspend fun dueControlItem(
                        controlId: String,
                        nowMillis: Long,
                    ) = controls[controlId]?.takeIf {
                        it.control.state == ControlOutboxState.READY &&
                            it.control.nextAttemptAtMillis <= nowMillis
                    }

                    override suspend fun sealControlBatchOutbound(
                        controlIds: List<String>,
                        session: SignalSessionStorage,
                        envelope: ImmutableBytes,
                    ): MessageMutationResult {
                        val selected = controlIds.mapNotNull(controls::get)
                        if (selected.size != controlIds.size) return MessageMutationResult.MissingOutbox
                        val representative = selected.first()
                        controls[representative.control.controlId] =
                            representative.copy(
                                control =
                                    representative.control.copy(
                                        payloadBlob = null,
                                        envelopeBlob = envelope,
                                    ),
                            )
                        controlIds.drop(1).forEach(controls::remove)
                        return MessageMutationResult.Updated
                    }

                    override suspend fun completeControl(controlId: String): Boolean =
                        controls.remove(controlId) != null

                    override suspend fun failExpiredControls(nowMillis: Long) = 0
                }

            val aliceDatabase = database(aliceContact, aliceOutbox)
            val aliceOperationFactory =
                operationFactory(
                    inboundContact = aliceContact,
                    localMailbox = aliceMailbox,
                    inboundCommit = { request ->
                        val candidate = requireNotNull(request.deliveryReceiptCandidate)
                        controls[candidate.controlId] =
                            candidate.toStoredControl(bobId, request.serverSeq)
                        aliceInboundRequest = request
                    },
                    outboxStore = aliceOutbox,
                )
            val aliceDrain =
                outboundCoordinator(
                    database = aliceDatabase,
                    codec = receiptCodec(),
                    api = api,
                    clock = clock,
                    operationFactory = aliceOperationFactory,
                )
            val aliceProcessor =
                processor(
                    codec = receiptCodec(),
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = MessageId("alice-receipt-control")

                            override fun newConversationId() = ConversationId("alice-conversation")
                        },
                    database = aliceDatabase,
                    operationFactory = aliceOperationFactory,
                    outboundDrain =
                        object : OutboundDrainCoordinator {
                            override suspend fun drainDue(): Long? {
                                clock.currentMillis = 2_250L
                                return aliceDrain.drainDue()
                            }
                        },
                    sealedSender = inboundSealedSender(bobMailbox, "message|${bobMessageId.value}"),
                    clock = clock,
                )

            aliceProcessor.process(1L, 1_900L, byteArrayOf(1))

            assertNotNull(aliceInboundRequest?.message)
            assertNotNull(aliceInboundRequest?.deliveryReceiptCandidate)
            assertEquals(1, api.envelopes.size)

            val bobOutbox =
                object : LocalOutboxStore {
                    override suspend fun dueItems(nowMillis: Long) =
                        emptyList<com.lnight.valence.core.database.StoredOutboxItem>()

                    override suspend fun scheduleRetry(
                        messageId: MessageId,
                        attemptCount: Int,
                        nextAttemptAtMillis: Long,
                        lastErrorCode: Int?,
                    ) = false

                    override suspend fun failExpired(nowMillis: Long) = 0
                }
            val bobDatabase = database(bobContact, bobOutbox)
            val bobOperationFactory =
                operationFactory(
                    inboundContact = bobContact,
                    localMailbox = bobMailbox,
                    inboundCommit = { request ->
                        bobInboundRequest = request
                        val receipt = request.control as? PlaintextControl.DeliveryReceipt
                        if (
                            request.contact.contactId == aliceId &&
                            bobMessageId in receipt?.targetMessageIds.orEmpty() &&
                            bobMessageStatus == MessageStatus.Sent
                        ) {
                            bobMessageStatus = MessageStatus.Delivered
                        }
                    },
                    outboxStore = bobOutbox,
                )
            val bobProcessor =
                processor(
                    codec = receiptCodec(),
                    idGenerator =
                        object : IdGenerator {
                            override fun newMessageId() = error("unused")

                            override fun newConversationId() = error("unused")
                        },
                    database = bobDatabase,
                    operationFactory = bobOperationFactory,
                    outboundDrain =
                        object : OutboundDrainCoordinator {
                            override suspend fun drainDue(): Long? {
                                bobDrainCount += 1
                                return null
                            }
                        },
                    sealedSender = inboundSealedSender(aliceMailbox, api.envelopes.single().decodeToString()),
                    clock = clock,
                )

            bobProcessor.process(2L, 2_000L, byteArrayOf(2))

            assertEquals(
                "receipt|alice-receipt-control|${bobMessageId.value}",
                api.envelopes.single().decodeToString(),
            )
            assertNotNull(bobInboundRequest)
            assertEquals(aliceId, bobInboundRequest?.contact?.contactId)
            assertEquals(
                PlaintextControl.DeliveryReceipt(listOf(bobMessageId)),
                bobInboundRequest?.control,
            )
            assertEquals(MessageStatus.Delivered, bobMessageStatus)
            assertEquals(InboundDisposition.DeliveryReceipt, bobInboundRequest?.disposition)
            assertNull(bobInboundRequest?.message)
            assertEquals(0, bobDrainCount)
        }

    private fun DeliveryReceiptOutboxCandidate.toStoredControl(
        contactId: ContactId,
        generation: Long,
    ) = StoredControlOutboxItem(
        ControlOutboxStorage(
            controlId = controlId,
            contactId = contactId,
            controlKind = DELIVERY_RECEIPT_CONTROL_KIND,
            generation = generation,
            payloadBlob = payloadBlob,
            envelopeBlob = null,
            state = ControlOutboxState.READY,
            attemptCount = 0,
            nextAttemptAtMillis = nextAttemptAtMillis,
            expiresAtMillis = expiresAtMillis,
            lastErrorCode = null,
        ),
    )

    private fun contact(
        contactId: ContactId,
        mailboxId: MailboxId,
    ) = ContactSecurityStorage(
        contactId = contactId,
        mailboxId = mailboxId.value,
        identityKey = ImmutableBytes(byteArrayOf(1)),
        pendingIdentityKey = null,
        deliveryKey = ImmutableBytes(ByteArray(16) { 2 }),
        trustState = ContactTrustState.TOFU,
    )

    private fun receiptCodec() =
        object : PlaintextCodec {
            override fun encode(plaintext: Plaintext) =
                PlaintextCodecResult.Failure(
                    com.lnight.valence.core.model.PlaintextCodecFailure.InvalidPayload,
                )

            override fun encodeControl(
                control: PlaintextControl,
                messageId: MessageId,
                sentAtMillis: Long,
            ): PlaintextCodecResult<ByteArray> =
                when (control) {
                    is PlaintextControl.DeliveryReceipt -> {
                        PlaintextCodecResult.Success(
                            "receipt|${messageId.value}|${control.targetMessageIds.joinToString(",") { it.value }}"
                                .encodeToByteArray(),
                        )
                    }

                    is PlaintextControl.DeliveryKeyRotation -> {
                        error("unused")
                    }
                }

            override fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext> {
                val parts = bytes.decodeToString().split('|')
                return when (parts.first()) {
                    "message" -> {
                        PlaintextCodecResult.Success(
                            DecodedPlaintext.Message(
                                Plaintext(
                                    kind = MessageKind.Text,
                                    messageId = MessageId(parts[1]),
                                    sentAt = 1_900L,
                                    conversationId = ConversationId("conversation"),
                                    body = "hello",
                                    replyToId = null,
                                ),
                            ),
                        )
                    }

                    "receipt" -> {
                        PlaintextCodecResult.Success(
                            DecodedPlaintext.Control(
                                messageId = MessageId(parts[1]),
                                sentAtMillis = 2_000L,
                                value =
                                    PlaintextControl.DeliveryReceipt(
                                        parts[2].split(',').map(::MessageId),
                                    ),
                            ),
                        )
                    }

                    else -> {
                        error("invalid payload")
                    }
                }
            }
        }

    private fun processor(
        codec: PlaintextCodec,
        idGenerator: IdGenerator,
        database: ValenceDatabase,
        operationFactory: SignalStateOperationFactory,
        outboundDrain: OutboundDrainCoordinator,
        sealedSender: SealedSender,
        clock: MutableClock,
    ) = InboundFrameProcessor(
        databaseProvider =
            object : ValenceDatabaseProvider {
                override suspend fun open() = DatabaseOpenResult.Opened(database)

                override suspend fun close() = Unit
            },
        operationFactory = operationFactory,
        sealedSender = sealedSender,
        plaintextCodec = codec,
        idGenerator = idGenerator,
        identityChangeObserver = IdentityChangeEventHub(),
        contactOperations = ContactOperationCoordinator(),
        outboundDrainCoordinator = outboundDrain,
        attachmentDownloadWorkScheduler = NoOpAttachmentDownloadWorkScheduler,
        dispatchers = dispatchers(),
        clock = clock,
    )

    @Suppress("CyclomaticComplexMethod")
    private fun operationFactory(
        inboundContact: ContactSecurityStorage,
        localMailbox: MailboxId,
        inboundCommit: suspend (InboundCommitRequest) -> Unit,
        outboxStore: LocalOutboxStore,
    ): SignalStateOperationFactory {
        val stateStore =
            proxy(SignalStateStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getSession" -> CryptoBytes(byteArrayOf(1))
                    else -> null
                }
            }

        fun operation(onCommit: suspend (InboundCommitRequest) -> Unit): SignalStateOperation =
            proxy(SignalStateOperation::class.java) { method, args ->
                when (method.name.substringBefore('-')) {
                    "getStateStore" -> {
                        stateStore
                    }

                    "getLocalMailboxId" -> {
                        localMailbox.value
                    }

                    "getHasKeyMaterialFailure" -> {
                        false
                    }

                    "contactForMailbox" -> {
                        inboundContact.takeIf { it.mailboxId == args?.firstOrNull() as String }
                    }

                    "commitInbound" -> {
                        val request = args!![0] as InboundCommitRequest
                        runBlocking { onCommit(request) }
                        SignalStateCommitResult.Committed
                    }

                    "sealControlBatchOutbound" -> {
                        val ids =
                            (args!![0] as? List<*>)?.filterIsInstance<String>()
                                ?: error("control IDs are missing")
                        val envelope = args[1] as ByteArray
                        val session =
                            SignalSessionStorage(
                                contactId = inboundContact.contactId,
                                recordBlob = ImmutableBytes(byteArrayOf(1)),
                                recordIv = ImmutableBytes(byteArrayOf(2)),
                                recordVersion = 1,
                                updatedAtMillis = 2_000L,
                                sessionRevision = 0,
                            )
                        when (
                            runBlocking {
                                outboxStore.sealControlBatchOutbound(
                                    ids,
                                    session,
                                    ImmutableBytes(envelope),
                                )
                            }
                        ) {
                            MessageMutationResult.Updated -> SignalStateCommitResult.Committed
                            else -> SignalStateCommitResult.MissingOutbox
                        }
                    }

                    "close" -> {
                        Unit
                    }

                    else -> {
                        null
                    }
                }
            }
        return proxy(SignalStateOperationFactory::class.java) { method, _ ->
            when (method.name.substringBefore('-')) {
                "openInboundSnapshot" -> SignalStateOperationResult.Opened(operation(inboundCommit))
                "openForContact" -> SignalStateOperationResult.Opened(operation {})
                else -> null
            }
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun database(
        contact: ContactSecurityStorage,
        outboxStore: LocalOutboxStore,
    ): ValenceDatabase {
        val contactStore =
            proxy(LocalContactStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getSecurityByMailboxId", "getSecurityByContactId" -> contact
                    else -> null
                }
            }
        val inboundStore =
            proxy(LocalInboundStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "isSettled" -> false
                    "confirmedCursor" -> 0L
                    "recordDisposition" -> InboundDispositionResult.Settled(0L)
                    "observeUnknownSenderCount" -> emptyFlow<Int>()
                    else -> null
                }
            }
        val messageStore =
            proxy(LocalMessageStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getMessage" -> null
                    else -> null
                }
            }
        return proxy(ValenceDatabase::class.java) { method, _ ->
            when (method.name.substringBefore('-')) {
                "getContactStore" -> {
                    contactStore
                }

                "getInboundStore" -> {
                    inboundStore
                }

                "getMessageStore" -> {
                    messageStore
                }

                "getOutboxStore" -> {
                    outboxStore
                }

                "getKeyStore" -> {
                    proxy(LocalKeyStore::class.java) { keyMethod, _ ->
                        when (keyMethod.name.substringBefore('-')) {
                            "getSenderCertificate" -> {
                                SenderCertificateStorage(ImmutableBytes(byteArrayOf(1)), Long.MAX_VALUE)
                            }

                            else -> {
                                null
                            }
                        }
                    }
                }

                "close" -> {
                    Unit
                }

                else -> {
                    null
                }
            }
        }
    }

    private fun outboundCoordinator(
        database: ValenceDatabase,
        codec: PlaintextCodec,
        api: AnonymousDeliveryApi,
        clock: MutableClock,
        operationFactory: SignalStateOperationFactory,
    ) = OutboundDrainCoordinatorImpl(
        databaseProvider =
            object : ValenceDatabaseProvider {
                override suspend fun open() = DatabaseOpenResult.Opened(database)

                override suspend fun close() = Unit
            },
        anonymousDeliveryApi = api,
        sessionRepository =
            Provider {
                proxy(SessionRepository::class.java) { method, _ ->
                    when (method.name.substringBefore('-')) {
                        "ensureControlSession" -> SessionSetupResult.Established
                        else -> null
                    }
                }
            },
        authRepository = proxy(AuthRepository::class.java) { _, _ -> null },
        operationFactory = operationFactory,
        sealedSender =
            object : SealedSender {
                override fun seal(
                    stateStore: SignalStateStore,
                    localMailboxId: MailboxId,
                    remoteMailboxId: MailboxId,
                    senderCertificate: ByteArray,
                    plaintext: ByteArray,
                ) = CryptoResult.Success(plaintext.copyOf())

                override fun unseal(
                    stateStore: SignalStateStore,
                    localMailboxId: MailboxId,
                    envelope: ByteArray,
                    serverTsMillis: Long,
                ) = error("unused")
            },
        plaintextCodec = codec,
        mailboxUuidMapper = MailboxUuidMapper(),
        contactOperations = ContactOperationCoordinator(),
        workScheduler =
            object : OutboundWorkScheduler {
                override fun scheduleNow() = Unit

                override fun scheduleAt(epochMillis: Long) = Unit
            },
        clock = clock,
        dispatchers = dispatchers(),
    )

    private fun inboundSealedSender(
        senderMailbox: MailboxId,
        plaintext: String,
    ) = object : SealedSender {
        override fun seal(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            senderCertificate: ByteArray,
            plaintext: ByteArray,
        ) = CryptoResult.Success(plaintext.copyOf())

        override fun unseal(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            envelope: ByteArray,
            serverTsMillis: Long,
        ) = SealedUnsealResult.Decrypted(
            UnsealedMessage(
                senderMailboxId = senderMailbox,
                senderIdentityKey = CryptoBytes(byteArrayOf(1)),
                plaintext = CryptoBytes(plaintext.encodeToByteArray()),
            ),
        )
    }

    private fun dispatchers() =
        object : DispatcherProvider {
            override val main: CoroutineContext = Dispatchers.Unconfined
            override val io: CoroutineContext = Dispatchers.Unconfined
            override val default: CoroutineContext = Dispatchers.Unconfined
        }

    private fun <T : Any> proxy(
        type: Class<T>,
        handler: (java.lang.reflect.Method, Array<out Any?>?) -> Any?,
    ): T {
        val invocationHandler =
            InvocationHandler { proxy, method, args ->
                when (method.name) {
                    "toString" -> type.simpleName
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    else -> handler(method, args)
                }
            }
        return requireNotNull(type.cast(Proxy.newProxyInstance(type.classLoader, arrayOf(type), invocationHandler)))
    }

    private class MutableClock(
        var currentMillis: Long,
    ) : Clock {
        override fun nowMillis() = currentMillis
    }

    private class RecordingApi : AnonymousDeliveryApi {
        val envelopes = mutableListOf<ByteArray>()

        override suspend fun send(
            mailboxId: String,
            deliveryKey: ByteArray,
            envelope: ByteArray,
        ) = AnonymousSendResult.Accepted(2_000L).also {
            envelopes += envelope.copyOf()
        }
    }
}
