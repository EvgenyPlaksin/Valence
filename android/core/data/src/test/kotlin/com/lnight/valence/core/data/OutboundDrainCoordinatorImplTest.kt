package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.crypto.UnsealedMessage
import com.lnight.valence.core.database.AccountStateStorage
import com.lnight.valence.core.database.ContactDeliveryKeyUpdateResult
import com.lnight.valence.core.database.ContactIdentityConfirmationStoreResult
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactInsertResult
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ContactSessionCommitResult
import com.lnight.valence.core.database.ControlOutboxState
import com.lnight.valence.core.database.ControlOutboxStorage
import com.lnight.valence.core.database.DELIVERY_RECEIPT_CONTROL_KIND
import com.lnight.valence.core.database.DELIVERY_RECEIPT_MAX_IDS
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryKeyPauseResult
import com.lnight.valence.core.database.DeliveryKeyStorage
import com.lnight.valence.core.database.IdentityKeyStorage
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundCommitResult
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
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.database.RegistrationKeySetStorage
import com.lnight.valence.core.database.RegistrationState
import com.lnight.valence.core.database.SenderCertificateStorage
import com.lnight.valence.core.database.SignalSessionStorage
import com.lnight.valence.core.database.SignedPreKeyStorage
import com.lnight.valence.core.database.StoredControlOutboxItem
import com.lnight.valence.core.database.StoredOutboxItem
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.Outbox
import com.lnight.valence.core.model.OutboxState
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.auth.AuthAccountState
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.SessionRepository
import com.lnight.valence.core.network.http.AnonymousDeliveryApi
import com.lnight.valence.core.network.http.AnonymousSendResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import javax.inject.Provider
import kotlin.coroutines.CoroutineContext

class OutboundDrainCoordinatorImplTest {
    private val contactId = ContactId("contact-1")
    private val mailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaaa")
    private val localMailboxId = MailboxId("mbx_aaaaaaaaaaaaaaaaaaaaaaaaae")

    @Test
    fun `retry sends the exact persisted envelope without reopening or resealing`() =
        runBlocking {
            val storedEnvelope = byteArrayOf(8, 7, 6, 5)
            val harness =
                harness(
                    envelope = storedEnvelope,
                    sendResults =
                        ArrayDeque(
                            listOf(
                                AnonymousSendResult.TransientFailure(503),
                                AnonymousSendResult.Accepted(2_000),
                            ),
                        ),
                )

            harness.coordinator.drainDue()
            harness.coordinator.drainDue()

            assertEquals(2, harness.api.envelopes.size)
            harness.api.envelopes.forEach { assertArrayEquals(storedEnvelope, it) }
            assertEquals(0, harness.operationFactory.openCount)
            assertEquals(0, harness.sessionRepository.ensureSessionCount)
            assertEquals(1, harness.messageStore.sentCount)
        }

    @Test
    fun `changed identity pauses queued message before any send or session fetch`() =
        runBlocking {
            val harness =
                harness(
                    envelope = byteArrayOf(1, 2),
                    trustState = ContactTrustState.CHANGED,
                )

            harness.coordinator.drainDue()

            assertTrue(harness.api.envelopes.isEmpty())
            assertEquals(0, harness.sessionRepository.ensureSessionCount)
            assertEquals(1, harness.outboxStore.identityPauseCount)
            assertEquals(0, harness.outboxStore.retryCount)
        }

    @Test
    fun `401 pause is revision guarded and leaves ready row when key changed concurrently`() =
        runBlocking {
            val harness =
                harness(
                    envelope = byteArrayOf(3, 4),
                    sendResults = ArrayDeque(listOf(AnonymousSendResult.Unauthorized)),
                    pauseResult = DeliveryKeyPauseResult.RevisionChanged,
                    deliveryKeyRevision = 12,
                )

            harness.coordinator.drainDue()

            assertEquals(listOf(12L), harness.outboxStore.pauseRevisions)
            assertEquals(0, harness.outboxStore.deliveryPauseCount)
            assertEquals(0, harness.outboxStore.retryCount)
            assertTrue(harness.outboxStore.ready)
        }

    @Test
    fun `401 pauses queued rows when delivery key revision is unchanged`() =
        runBlocking {
            val harness =
                harness(
                    envelope = byteArrayOf(3, 4),
                    sendResults = ArrayDeque(listOf(AnonymousSendResult.Unauthorized)),
                    pauseResult = DeliveryKeyPauseResult.Paused,
                    deliveryKeyRevision = 12,
                )

            harness.coordinator.drainDue()

            assertEquals(listOf(12L), harness.outboxStore.pauseRevisions)
            assertEquals(1, harness.outboxStore.deliveryPauseCount)
            assertEquals(0, harness.outboxStore.retryCount)
            assertTrue(!harness.outboxStore.ready)
        }

    @Test
    fun `unsealed message uses one sealed sender operation and commits before sending`() =
        runBlocking {
            val harness =
                harness(
                    envelope = null,
                    sendResults = ArrayDeque(listOf(AnonymousSendResult.Accepted(3_000))),
                    sealResult = byteArrayOf(5, 6, 7),
                )

            harness.coordinator.drainDue()

            assertEquals(1, harness.sessionRepository.ensureSessionCount)
            assertEquals(1, harness.sealedSender.sealCount)
            assertEquals(1, harness.operation.sealCommitCount)
            assertArrayEquals(byteArrayOf(5, 6, 7), harness.operation.committedEnvelope)
            assertArrayEquals(byteArrayOf(5, 6, 7), harness.api.envelopes.single())
            assertEquals(1, harness.messageStore.sentCount)
        }

    @Test
    fun `unsealed control uses control-only setup and commits its envelope before anonymous send`() =
        runBlocking {
            val payload = "encrypted-control-payload".encodeToByteArray()
            val control =
                StoredControlOutboxItem(
                    ControlOutboxStorage(
                        controlId = "control-1",
                        contactId = contactId,
                        controlKind = "delivery_key_rotation",
                        generation = 2,
                        payloadBlob = ImmutableBytes(payload),
                        envelopeBlob = null,
                        state = ControlOutboxState.READY,
                        attemptCount = 0,
                        nextAttemptAtMillis = 1_000,
                        expiresAtMillis = 31L * 24 * 60 * 60 * 1_000,
                        lastErrorCode = null,
                    ),
                )
            val harness = harness(envelope = byteArrayOf(1), controlItem = control, sealResult = byteArrayOf(5, 6, 7))
            harness.outboxStore.ready = false

            harness.coordinator.drainDue()

            assertEquals(1, harness.sessionRepository.ensureControlSessionCount)
            assertEquals(0, harness.sessionRepository.ensureSessionCount)
            assertEquals(1, harness.sealedSender.sealCount)
            assertEquals(1, harness.operation.controlSealCommitCount)
            assertArrayEquals(byteArrayOf(5, 6, 7), harness.operation.committedControlEnvelope)
            assertArrayEquals(byteArrayOf(5, 6, 7), harness.api.envelopes.single())
            assertEquals(1, harness.outboxStore.controlCompletionCount)
            assertEquals(0, harness.messageStore.sentCount)
        }

    @Test
    fun `receipt controls batch at most one hundred message ids per sealed envelope`() =
        runBlocking {
            val controls =
                (1..DELIVERY_RECEIPT_MAX_IDS + 1).map { index ->
                    receiptControlItem(
                        controlId = "receipt-control-$index",
                        messageId = "message-$index",
                    )
                }
            val harness =
                harness(
                    envelope = null,
                    controlItems = controls,
                    sealResult = byteArrayOf(7, 8),
                    sendResults =
                        ArrayDeque(
                            listOf(
                                AnonymousSendResult.Accepted(2_000),
                                AnonymousSendResult.Accepted(2_000),
                            ),
                        ),
                )
            harness.outboxStore.ready = false

            harness.coordinator.drainDue()

            assertEquals(2, harness.sealedSender.sealCount)
            assertEquals(2, harness.api.envelopes.size)
            assertEquals(2, harness.operation.controlBatchSealCommitCount)
            assertEquals(2, harness.outboxStore.controlCompletionCount)
            val batchSizes =
                harness.sealedSender.plaintexts
                    .map {
                        it
                            .decodeToString()
                            .substringAfterLast('|')
                            .split(',')
                            .size
                    }.sortedDescending()
            assertEquals(listOf(DELIVERY_RECEIPT_MAX_IDS, 1), batchSizes)
        }

    @Suppress("LongMethod")
    private fun harness(
        envelope: ByteArray?,
        trustState: ContactTrustState = ContactTrustState.TOFU,
        sendResults: ArrayDeque<AnonymousSendResult> = ArrayDeque(listOf(AnonymousSendResult.Accepted(2_000))),
        pauseResult: DeliveryKeyPauseResult = DeliveryKeyPauseResult.Paused,
        deliveryKeyRevision: Long = 0,
        sealResult: ByteArray = byteArrayOf(1),
        controlItem: StoredControlOutboxItem? = null,
        controlItems: List<StoredControlOutboxItem> = emptyList(),
    ): Harness {
        val contact =
            ContactSecurityStorage(
                contactId = contactId,
                mailboxId = mailboxId.value,
                identityKey = ImmutableBytes(byteArrayOf(1)),
                pendingIdentityKey = null,
                deliveryKey = ImmutableBytes(ByteArray(16) { 2 }),
                deliveryKeyRevision = deliveryKeyRevision,
                trustState = trustState,
            )
        val message =
            Message(
                id = MessageId("message-1"),
                conversationId = ConversationId("conversation-1"),
                direction = MessageDirection.Outbound,
                status = MessageStatus.Pending,
                kind = MessageKind.Text,
                body = "hello",
                replyToId = null,
                sentAtMillis = 1_000,
                serverSeq = null,
                serverTsMillis = null,
                receivedAtMillis = null,
                createdAtMillis = 1_000,
            )
        val item =
            StoredOutboxItem(
                outbox =
                    Outbox(
                        messageId = message.id,
                        state = OutboxState.Ready,
                        attemptCount = 0,
                        nextAttemptAtMillis = 1_000,
                        expiresAtMillis = 31 * 24 * 60 * 60 * 1_000L,
                    ),
                contactId = contactId,
                message = message,
                envelope = envelope?.let(::ImmutableBytes),
            )
        val api = RecordingDeliveryApi(sendResults)
        val outboxStore =
            RecordingOutboxStore(
                item,
                pauseResult,
                controlItems.ifEmpty { controlItem?.let(::listOf).orEmpty() },
            )
        val messageStore = RecordingMessageStore()
        val operation =
            RecordingOperation(localMailboxId, sealResult) { controlIds, bytes ->
                outboxStore.persistSealedBatch(controlIds, bytes)
            }
        val operationFactory = RecordingOperationFactory(operation)
        val sessionRepository = RecordingSessionRepository()
        val sealedSender = RecordingSealedSender(sealResult)
        val keyStore =
            proxy(LocalKeyStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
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
                            nextDeliveryKeyGeneration = 2,
                        )
                    }

                    "getDeliveryKey" -> {
                        DeliveryKeyStorage(ImmutableBytes(ByteArray(16)), 1_000)
                    }

                    "getSenderCertificate" -> {
                        SenderCertificateStorage(ImmutableBytes(byteArrayOf(4, 5)), 100_000)
                    }

                    else -> {
                        throw UnsupportedOperationException(method.name)
                    }
                }
            }
        val contactStore =
            proxy(LocalContactStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getSecurityByContactId" -> contact
                    else -> throw UnsupportedOperationException(method.name)
                }
            }
        val sessionStore = proxy(LocalSessionStore::class.java) { _, _ -> null }
        val conversationStore =
            object : LocalConversationStore {
                override fun observeConversations(): Flow<List<Conversation>> = emptyFlow()

                override fun observeConversation(conversationId: ConversationId): Flow<Conversation?> = emptyFlow()

                override fun observeSummaries(): Flow<List<com.lnight.valence.core.model.ConversationSummary>> =
                    emptyFlow()

                override suspend fun putConversation(conversation: Conversation) = Unit
            }
        val database =
            object : ValenceDatabase {
                override val keyStore = keyStore
                override val sessionStore = sessionStore
                override val contactStore = contactStore
                override val conversationStore = conversationStore
                override val messageStore = messageStore
                override val attachmentStore = EmptyLocalAttachmentStore
                override val inboundStore = NoOpInboundStore
                override val messageRequestStore = NoOpMessageRequestStore
                override val outboxStore = outboxStore
                override val notificationStore = NoOpNotificationStore
                override val preferencesStore: LocalPreferencesStore =
                    object : LocalPreferencesStore {
                        override fun observe(): Flow<AppPreferences?> = emptyFlow()

                        override suspend fun get(): AppPreferences? = null

                        override suspend fun put(preferences: AppPreferences) = Unit
                    }

                override fun close() = Unit
            }
        val provider =
            object : ValenceDatabaseProvider {
                override suspend fun open(): DatabaseOpenResult = DatabaseOpenResult.Opened(database)

                override suspend fun close() = Unit
            }
        val scheduler = RecordingScheduler()
        val coordinator =
            OutboundDrainCoordinatorImpl(
                databaseProvider = provider,
                anonymousDeliveryApi = api,
                sessionRepository = Provider { sessionRepository },
                authRepository = UnusedAuthRepository,
                operationFactory = operationFactory,
                sealedSender = sealedSender,
                plaintextCodec =
                    object : PlaintextCodec {
                        override fun encode(plaintext: Plaintext): PlaintextCodecResult<ByteArray> =
                            PlaintextCodecResult.Success(byteArrayOf(9))

                        override fun encodeControl(
                            control: PlaintextControl,
                            messageId: MessageId,
                            sentAtMillis: Long,
                        ): PlaintextCodecResult<ByteArray> =
                            when (control) {
                                is PlaintextControl.DeliveryReceipt -> {
                                    PlaintextCodecResult.Success(
                                        "receipt|${messageId.value}|${control.targetMessageIds.joinToString(
                                            ",",
                                        ) { it.value }}"
                                            .encodeToByteArray(),
                                    )
                                }

                                is PlaintextControl.DeliveryKeyRotation -> {
                                    error("unused")
                                }
                            }

                        override fun decode(bytes: ByteArray): PlaintextCodecResult<DecodedPlaintext> {
                            val (kind, controlId, ids) = bytes.decodeToString().split('|')
                            check(kind == "receipt")
                            return PlaintextCodecResult.Success(
                                DecodedPlaintext.Control(
                                    messageId = MessageId(controlId),
                                    sentAtMillis = 1_000L,
                                    value =
                                        PlaintextControl.DeliveryReceipt(
                                            ids.split(',').map(::MessageId),
                                        ),
                                ),
                            )
                        }
                    },
                mailboxUuidMapper = MailboxUuidMapper(),
                contactOperations = ContactOperationCoordinator(),
                workScheduler = scheduler,
                clock =
                    object : Clock {
                        override fun nowMillis() = 2_000L
                    },
                dispatchers = TestDispatchers,
            )
        return Harness(
            coordinator,
            api,
            outboxStore,
            messageStore,
            operationFactory,
            sessionRepository,
            sealedSender,
            operation,
        )
    }

    private data class Harness(
        val coordinator: OutboundDrainCoordinatorImpl,
        val api: RecordingDeliveryApi,
        val outboxStore: RecordingOutboxStore,
        val messageStore: RecordingMessageStore,
        val operationFactory: RecordingOperationFactory,
        val sessionRepository: RecordingSessionRepository,
        val sealedSender: RecordingSealedSender,
        val operation: RecordingOperation,
    )

    private fun receiptControlItem(
        controlId: String,
        messageId: String,
    ) = StoredControlOutboxItem(
        ControlOutboxStorage(
            controlId = controlId,
            contactId = contactId,
            controlKind = DELIVERY_RECEIPT_CONTROL_KIND,
            generation = controlId.substringAfterLast('-').toLong(),
            payloadBlob = ImmutableBytes("receipt|$controlId|$messageId".encodeToByteArray()),
            envelopeBlob = null,
            state = ControlOutboxState.READY,
            attemptCount = 0,
            nextAttemptAtMillis = 1_000L,
            expiresAtMillis = 31L * 24 * 60 * 60 * 1_000,
            lastErrorCode = null,
        ),
    )

    private class RecordingDeliveryApi(
        private val results: ArrayDeque<AnonymousSendResult>,
    ) : AnonymousDeliveryApi {
        val envelopes = mutableListOf<ByteArray>()

        override suspend fun send(
            mailboxId: String,
            deliveryKey: ByteArray,
            envelope: ByteArray,
        ): AnonymousSendResult {
            envelopes += envelope.copyOf()
            return results.removeFirst()
        }
    }

    private class RecordingOutboxStore(
        private val item: StoredOutboxItem,
        private val pauseResult: DeliveryKeyPauseResult,
        controlItems: List<StoredControlOutboxItem>,
    ) : LocalOutboxStore {
        var ready = true
        private val controlItems = controlItems.associateBy { it.control.controlId }.toMutableMap()
        var controlReady = this.controlItems.isNotEmpty()
        var retryCount = 0
        var identityPauseCount = 0
        var deliveryPauseCount = 0
        var controlCompletionCount = 0
        var controlBatchSealCount = 0
        val pauseRevisions = mutableListOf<Long>()

        override suspend fun dueItems(nowMillis: Long): List<StoredOutboxItem> =
            if (ready) listOf(item) else emptyList()

        override suspend fun dueItem(
            messageId: MessageId,
            nowMillis: Long,
        ): StoredOutboxItem? = item.takeIf { ready && it.outbox.messageId == messageId }

        override suspend fun pauseForContactAtRevision(
            contactId: ContactId,
            deliveryKeyRevision: Long,
        ): DeliveryKeyPauseResult {
            pauseRevisions += deliveryKeyRevision
            if (pauseResult == DeliveryKeyPauseResult.Paused) {
                deliveryPauseCount += 1
                ready = false
            }
            return pauseResult
        }

        override suspend fun pauseForIdentityChange(contactId: ContactId): Int {
            identityPauseCount += 1
            ready = false
            return 1
        }

        override suspend fun scheduleRetry(
            messageId: MessageId,
            attemptCount: Int,
            nextAttemptAtMillis: Long,
            lastErrorCode: Int?,
        ): Boolean {
            retryCount += 1
            return true
        }

        override suspend fun failExpired(nowMillis: Long): Int = 0

        override suspend fun failMessage(messageId: MessageId): Boolean = true

        override suspend fun nextAttemptAt(): Long? = null

        override suspend fun dueControlItems(nowMillis: Long): List<StoredControlOutboxItem> =
            if (controlReady) {
                controlItems.values.filter {
                    it.control.state == ControlOutboxState.READY &&
                        it.control.nextAttemptAtMillis <= nowMillis
                }
            } else {
                emptyList()
            }

        override suspend fun dueControlItem(
            controlId: String,
            nowMillis: Long,
        ): StoredControlOutboxItem? =
            controlItems[controlId]?.takeIf {
                controlReady &&
                    it.control.state == ControlOutboxState.READY &&
                    it.control.nextAttemptAtMillis <= nowMillis
            }

        override suspend fun nextControlAttemptAt(): Long? =
            if (controlReady) {
                controlItems.values.minOfOrNull { it.control.nextAttemptAtMillis }
            } else {
                null
            }

        override suspend fun sealControlBatchOutbound(
            controlIds: List<String>,
            session: SignalSessionStorage,
            envelope: ImmutableBytes,
        ): MessageMutationResult = persistSealedBatch(controlIds, envelope.copyBytes())

        fun persistSealedBatch(
            controlIds: List<String>,
            envelope: ByteArray,
        ): MessageMutationResult {
            val selected = controlIds.mapNotNull(controlItems::get)
            if (selected.size != controlIds.size || selected.any { it.control.payloadBlob == null }) {
                return MessageMutationResult.MissingOutbox
            }
            val representative = selected.first()
            controlBatchSealCount += 1
            controlItems[representative.control.controlId] =
                representative.copy(
                    control =
                        representative.control.copy(
                            payloadBlob = null,
                            envelopeBlob = ImmutableBytes(envelope),
                        ),
                )
            controlIds.drop(1).forEach(controlItems::remove)
            return MessageMutationResult.Updated
        }

        override suspend fun completeControl(controlId: String): Boolean {
            controlCompletionCount += 1
            val removed = controlItems.remove(controlId) != null
            controlReady = controlItems.isNotEmpty()
            return removed
        }

        override suspend fun scheduleControlRetry(
            controlId: String,
            attemptCount: Int,
            nextAttemptAtMillis: Long,
            lastErrorCode: Int?,
        ): Boolean {
            val item = controlItems[controlId] ?: return false
            controlItems[controlId] =
                item.copy(
                    control =
                        item.control.copy(
                            attemptCount = attemptCount,
                            nextAttemptAtMillis = nextAttemptAtMillis,
                            lastErrorCode = lastErrorCode,
                        ),
                )
            return true
        }
    }

    private class RecordingMessageStore : LocalMessageStore {
        var sentCount = 0

        override suspend fun enqueue(
            contactId: ContactId,
            message: Message,
        ) = error("unused")

        override fun observeMessages(conversationId: ConversationId): Flow<List<Message>> = emptyFlow()

        override suspend fun getMessage(messageId: MessageId): Message? = null

        override suspend fun commitInbound(commit: com.lnight.valence.core.database.InboundMessageCommit) =
            InboundCommitResult.Committed(com.lnight.valence.core.database.InboundDisposition.Stored, 0)

        override suspend fun sealOutbound(
            messageId: MessageId,
            session: SignalSessionStorage,
            envelope: ImmutableBytes,
        ) = MessageMutationResult.Updated

        override suspend fun markSent(
            messageId: MessageId,
            serverTsMillis: Long,
        ): MessageMutationResult {
            sentCount += 1
            return MessageMutationResult.Updated
        }
    }

    private class RecordingSessionRepository : SessionRepository {
        var ensureSessionCount = 0
        var ensureControlSessionCount = 0

        override suspend fun ensureSession(contactId: ContactId): SessionSetupResult {
            ensureSessionCount += 1
            return SessionSetupResult.AlreadyEstablished
        }

        override suspend fun ensureControlSession(contactId: ContactId): SessionSetupResult {
            ensureControlSessionCount += 1
            return SessionSetupResult.AlreadyEstablished
        }

        override suspend fun safetyNumber(contactId: ContactId) = error("unused")

        override suspend fun confirmIdentityChange(
            contactId: ContactId,
            confirmation: com.lnight.valence.core.model.IdentityChangeConfirmation,
        ) = error("unused")
    }

    private class RecordingOperationFactory(
        private val operation: SignalStateOperation,
    ) : SignalStateOperationFactory {
        var openCount = 0

        override suspend fun openLocal(): SignalStateOperationResult = error("unused")

        override suspend fun openForContact(mailboxId: MailboxId): SignalStateOperationResult {
            openCount += 1
            return SignalStateOperationResult.Opened(operation)
        }

        override suspend fun openInboundSnapshot(): SignalStateOperationResult = error("unused")
    }

    private inner class RecordingOperation(
        override val localMailboxId: MailboxId,
        private val envelope: ByteArray,
        private val persistControlBatch: (List<String>, ByteArray) -> Unit,
    ) : SignalStateOperation {
        override val hasKeyMaterialFailure = false

        override val stateStore: SignalStateStore =
            proxy(SignalStateStore::class.java) { method, _ ->
                when (method.name.substringBefore('-')) {
                    "getSession" -> CryptoBytes(byteArrayOf(1))
                    else -> null
                }
            }
        var sealCommitCount = 0
        var committedEnvelope: ByteArray? = null
        var controlSealCommitCount = 0
        var committedControlEnvelope: ByteArray? = null
        var controlBatchSealCommitCount = 0

        override fun contactForMailbox(mailboxId: MailboxId): ContactSecurityStorage? = null

        override suspend fun reservePreKeyIds(
            namespace: PreKeyNamespace,
            count: Int,
        ): PreKeyIdReservation = error("unused")

        override suspend fun persistRegistrationMaterial(
            material: com.lnight.valence.core.crypto.RegistrationKeyMaterial,
            mailboxId: String,
            deliveryKey: CryptoBytes,
        ): SignalStateCommitResult = error("unused")

        override suspend fun commitInbound(request: InboundCommitRequest): SignalStateCommitResult = error("unused")

        override suspend fun commitSessionSetup(
            identityKey: CryptoBytes,
            conversationId: ConversationId,
            nowMillis: Long,
        ): ContactSessionCommitResult = error("unused")

        override suspend fun recordPendingIdentity(
            contactId: ContactId,
            identityKey: CryptoBytes,
        ): ContactIdentityUpdateResult = error("unused")

        override suspend fun sealOutbound(
            messageId: MessageId,
            envelope: ByteArray,
            updatedAtMillis: Long,
        ): SignalStateCommitResult {
            sealCommitCount += 1
            committedEnvelope = envelope.copyOf()
            return SignalStateCommitResult.Committed
        }

        override suspend fun sealControlOutbound(
            controlId: String,
            envelope: ByteArray,
            updatedAtMillis: Long,
        ): SignalStateCommitResult {
            controlSealCommitCount += 1
            committedControlEnvelope = envelope.copyOf()
            return SignalStateCommitResult.Committed
        }

        override suspend fun sealControlBatchOutbound(
            controlIds: List<String>,
            envelope: ByteArray,
            updatedAtMillis: Long,
        ): SignalStateCommitResult {
            controlBatchSealCommitCount += 1
            committedControlEnvelope = envelope.copyOf()
            persistControlBatch(controlIds, envelope)
            return SignalStateCommitResult.Committed
        }

        override fun close() = Unit
    }

    private class RecordingSealedSender(
        private val envelope: ByteArray,
    ) : SealedSender {
        var sealCount = 0
        val plaintexts = mutableListOf<ByteArray>()

        override fun seal(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            remoteMailboxId: MailboxId,
            senderCertificate: ByteArray,
            plaintext: ByteArray,
        ): CryptoResult<ByteArray> {
            sealCount += 1
            plaintexts += plaintext.copyOf()
            return CryptoResult.Success(envelope.copyOf())
        }

        override fun unseal(
            stateStore: SignalStateStore,
            localMailboxId: MailboxId,
            envelope: ByteArray,
            serverTsMillis: Long,
        ): com.lnight.valence.core.crypto.SealedUnsealResult =
            com.lnight.valence.core.crypto.SealedUnsealResult.Rejected(
                com.lnight.valence.core.crypto.CryptoFailure.InvalidInput,
            )
    }

    private object UnusedAuthRepository : AuthRepository {
        override fun observeAccountState(): Flow<AuthAccountState> = emptyFlow()

        override suspend fun register() = AuthOperationResult.Completed

        override suspend fun login() = AuthOperationResult.Completed

        override suspend fun refreshSenderCertificate() = AuthOperationResult.Completed

        override suspend fun maintainPreKeys() = AuthOperationResult.Completed

        override suspend fun rotateDeliveryKey() = AuthOperationResult.Completed
    }

    private class RecordingScheduler : com.lnight.valence.core.model.repository.OutboundWorkScheduler {
        override fun scheduleNow() = Unit

        override fun scheduleAt(epochMillis: Long) = Unit
    }

    private object TestDispatchers : DispatcherProvider {
        override val main: CoroutineContext = Dispatchers.Unconfined
        override val io: CoroutineContext = Dispatchers.Unconfined
        override val default: CoroutineContext = Dispatchers.Unconfined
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
