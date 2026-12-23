package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.DELIVERY_RECEIPT_CONTROL_KIND
import com.lnight.valence.core.database.DELIVERY_RECEIPT_MAX_IDS
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryKeyPauseResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.MessageMutationResult
import com.lnight.valence.core.database.StoredControlOutboxItem
import com.lnight.valence.core.database.StoredOutboxItem
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.SenderProfile
import com.lnight.valence.core.model.SessionSetupResult
import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import com.lnight.valence.core.model.repository.OutboundWorkScheduler
import com.lnight.valence.core.model.repository.SessionRepository
import com.lnight.valence.core.network.http.AnonymousDeliveryApi
import com.lnight.valence.core.network.http.AnonymousSendResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
@Suppress("LargeClass")
internal class OutboundDrainCoordinatorImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val anonymousDeliveryApi: AnonymousDeliveryApi,
        private val sessionRepository: Provider<SessionRepository>,
        private val authRepository: AuthRepository,
        private val operationFactory: SignalStateOperationFactory,
        private val sealedSender: SealedSender,
        private val plaintextCodec: PlaintextCodec,
        private val mailboxUuidMapper: MailboxUuidMapper,
        private val contactOperations: ContactOperationCoordinator,
        private val workScheduler: OutboundWorkScheduler,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
    ) : OutboundDrainCoordinator {
        private val drainMutex = Mutex()
        private val certificateRefreshInProgress = AtomicBoolean(false)
        private val certificateRefreshScope = CoroutineScope(SupervisorJob() + dispatchers.io)
        private val retryPolicy = OutboundRetryPolicy(Random.Default)

        override suspend fun drainDue(): Long? =
            drainMutex.withLock {
                val nowMillis = clock.nowMillis()
                val database = openDatabase()
                database.outboxStore.failExpired(nowMillis)
                database.outboxStore.failExpiredControls(nowMillis)
                val dueItems = database.outboxStore.dueItems(nowMillis)
                dueItems.forEach { dispatch(it.contactId, it.outbox.messageId) }
                val dueControls = database.outboxStore.dueControlItems(nowMillis)
                val unsealedReceiptControls =
                    dueControls.filter {
                        it.control.controlKind == DELIVERY_RECEIPT_CONTROL_KIND &&
                            it.control.envelopeBlob == null &&
                            it.control.payloadBlob != null
                    }
                unsealedReceiptControls
                    .groupBy { it.control.contactId }
                    .forEach { (contactId, items) ->
                        items.chunked(DELIVERY_RECEIPT_MAX_IDS).forEach { batch ->
                            dispatchReceiptBatch(database, contactId, batch)
                        }
                    }
                val batchedControlIds = unsealedReceiptControls.mapTo(mutableSetOf()) { it.control.controlId }
                dueControls
                    .filterNot { it.control.controlId in batchedControlIds }
                    .forEach { dispatchControl(it.control.contactId, it.control.controlId) }
                listOfNotNull(
                    database.outboxStore.nextAttemptAt(),
                    database.outboxStore.nextControlAttemptAt(),
                ).minOrNull()?.let { nextAttemptAt ->
                    val scheduleAt =
                        if (nextAttemptAt <= clock.nowMillis()) {
                            safeAdd(clock.nowMillis(), DUE_RECHECK_DELAY_MILLIS)
                        } else {
                            nextAttemptAt
                        }
                    workScheduler.scheduleAt(scheduleAt)
                    scheduleAt
                }
            }

        @Suppress("ReturnCount")
        private suspend fun dispatchReceiptBatch(
            database: ValenceDatabase,
            contactId: ContactId,
            candidates: List<StoredControlOutboxItem>,
        ) {
            val nowMillis = clock.nowMillis()
            val items =
                candidates.mapNotNull { candidate ->
                    database.outboxStore.dueControlItem(candidate.control.controlId, nowMillis)
                }
            if (items.isEmpty()) return
            val contact = database.contactStore.getSecurityByContactId(contactId) ?: return
            if (contact.blocked) {
                database.outboxStore.deleteControlsForContact(contactId)
                return
            }
            if (contact.trustState == ContactTrustState.CHANGED) {
                database.outboxStore.pauseControlsForIdentityChange(contactId)
                return
            }
            if (items.any { it.control.envelopeBlob != null }) {
                items.forEach { dispatchControl(contactId, it.control.controlId) }
                return
            }
            when (val session = sessionRepository.get().ensureControlSession(contactId)) {
                SessionSetupResult.Established,
                SessionSetupResult.AlreadyEstablished,
                -> {}

                SessionSetupResult.Blocked,
                SessionSetupResult.IdentityChanged,
                -> {
                    database.outboxStore.pauseControlsForIdentityChange(contactId)
                    return
                }

                SessionSetupResult.StaleDeliveryKey -> {
                    pauseControlForStaleDeliveryKey(database, contact)
                    return
                }

                SessionSetupResult.ContactBlocked -> {
                    database.outboxStore.deleteControlsForContact(contactId)
                    return
                }

                is SessionSetupResult.RateLimited -> {
                    retryControls(database, items, HTTP_TOO_MANY_REQUESTS, session.retryAfterSeconds)
                    return
                }

                SessionSetupResult.UnknownContact -> {
                    database.outboxStore.deleteControlsForContact(contactId)
                    return
                }

                SessionSetupResult.AccountUnavailable,
                SessionSetupResult.InvalidBundle,
                SessionSetupResult.CryptographicFailure,
                SessionSetupResult.PersistenceFailure,
                SessionSetupResult.NetworkFailure,
                -> {
                    retryControls(database, items, HTTP_BAD_GATEWAY, null)
                    return
                }
            }
            contactOperations.withContactLock(contactId) {
                dispatchReceiptBatchLocked(database, contactId, items)
            }
        }

        @Suppress("ReturnCount")
        private suspend fun dispatchReceiptBatchLocked(
            database: ValenceDatabase,
            contactId: ContactId,
            candidates: List<StoredControlOutboxItem>,
        ) {
            val nowMillis = clock.nowMillis()
            val items =
                candidates.mapNotNull { candidate ->
                    database.outboxStore.dueControlItem(candidate.control.controlId, nowMillis)
                }
            if (items.isEmpty()) return
            if (items.any { it.control.envelopeBlob != null }) {
                items.forEach { dispatchControlLocked(database, contactId, it.control.controlId) }
                return
            }
            val contact = receiptContact(database, contactId) ?: return
            val receiptIds = decodeReceiptIds(database, items) ?: return
            val representative = items.first()
            val payload = encodeReceiptBatch(database, items, representative, receiptIds, nowMillis) ?: return
            try {
                val operation =
                    openControlSession(
                        database,
                        representative,
                        MailboxId(contact.mailboxId),
                        retryItems = items,
                    ) ?: return
                try {
                    val envelope =
                        sealControlWithSession(
                            database = database,
                            item = representative,
                            mailboxId = MailboxId(contact.mailboxId),
                            operation = operation,
                            payload = payload,
                            nowMillis = nowMillis,
                            controlIds = items.map { it.control.controlId },
                            retryItems = items,
                        ) ?: return
                    envelope.fill(0)
                } finally {
                    operation.close()
                }
            } finally {
                payload.fill(0)
            }
            dispatchControlLocked(database, contactId, representative.control.controlId)
        }

        private suspend fun receiptContact(
            database: ValenceDatabase,
            contactId: ContactId,
        ): ContactSecurityStorage? {
            val contact = database.contactStore.getSecurityByContactId(contactId) ?: return null
            return when {
                contact.blocked -> {
                    database.outboxStore.deleteControlsForContact(contactId)
                    null
                }

                contact.trustState == ContactTrustState.CHANGED -> {
                    database.outboxStore.pauseControlsForIdentityChange(contactId)
                    null
                }

                else -> {
                    contact
                }
            }
        }

        @Suppress("ReturnCount")
        private suspend fun decodeReceiptIds(
            database: ValenceDatabase,
            items: List<StoredControlOutboxItem>,
        ): List<MessageId>? {
            val receiptIds = linkedSetOf<MessageId>()
            for (item in items) {
                val payload =
                    item.control.payloadBlob?.copyBytes() ?: run {
                        retryControls(database, items, HTTP_BAD_GATEWAY, null)
                        return null
                    }
                val decoded =
                    try {
                        withContext(dispatchers.default) { plaintextCodec.decode(payload) }
                    } finally {
                        payload.fill(0)
                    }
                val decodedControl =
                    (decoded as? PlaintextCodecResult.Success)?.value as? DecodedPlaintext.Control
                val receipt = decodedControl?.value as? PlaintextControl.DeliveryReceipt
                if (
                    decodedControl?.messageId?.value != item.control.controlId ||
                    receipt?.targetMessageIds?.size != 1
                ) {
                    retryControls(database, items, HTTP_BAD_GATEWAY, null)
                    return null
                }
                receiptIds.addAll(receipt.targetMessageIds)
            }
            if (receiptIds.isEmpty() || receiptIds.size > DELIVERY_RECEIPT_MAX_IDS) {
                retryControls(database, items, HTTP_BAD_GATEWAY, null)
                return null
            }
            return receiptIds.toList()
        }

        private suspend fun encodeReceiptBatch(
            database: ValenceDatabase,
            items: List<StoredControlOutboxItem>,
            representative: StoredControlOutboxItem,
            receiptIds: List<MessageId>,
            nowMillis: Long,
        ): ByteArray? {
            val encoded =
                withContext(dispatchers.default) {
                    plaintextCodec.encodeControl(
                        control = PlaintextControl.DeliveryReceipt(receiptIds.toList()),
                        messageId = MessageId(representative.control.controlId),
                        sentAtMillis = nowMillis,
                    )
                }
            return when (encoded) {
                is PlaintextCodecResult.Success -> {
                    encoded.value
                }

                is PlaintextCodecResult.Failure -> {
                    retryControls(database, items, HTTP_BAD_GATEWAY, null)
                    null
                }
            }
        }

        @Suppress("ReturnCount")
        private suspend fun dispatchControl(
            contactId: ContactId,
            controlId: String,
        ) {
            val database = openDatabase()
            val initial = database.outboxStore.dueControlItem(controlId, clock.nowMillis()) ?: return
            val contact = database.contactStore.getSecurityByContactId(contactId) ?: return
            if (contact.blocked) {
                database.outboxStore.deleteControlsForContact(contactId)
                return
            }
            if (initial.control.envelopeBlob == null) {
                when (val session = sessionRepository.get().ensureControlSession(contactId)) {
                    SessionSetupResult.Established,
                    SessionSetupResult.AlreadyEstablished,
                    -> {}

                    SessionSetupResult.Blocked,
                    SessionSetupResult.IdentityChanged,
                    -> {
                        database.outboxStore.pauseControlsForIdentityChange(contactId)
                        return
                    }

                    SessionSetupResult.StaleDeliveryKey -> {
                        pauseControlForStaleDeliveryKey(database, contact)
                        return
                    }

                    SessionSetupResult.ContactBlocked -> {
                        database.outboxStore.deleteControlsForContact(contactId)
                        return
                    }

                    is SessionSetupResult.RateLimited -> {
                        retryControl(database, initial, HTTP_TOO_MANY_REQUESTS, session.retryAfterSeconds)
                        return
                    }

                    SessionSetupResult.UnknownContact -> {
                        database.outboxStore.deleteControlsForContact(contactId)
                        return
                    }

                    SessionSetupResult.AccountUnavailable,
                    SessionSetupResult.InvalidBundle,
                    SessionSetupResult.CryptographicFailure,
                    SessionSetupResult.PersistenceFailure,
                    SessionSetupResult.NetworkFailure,
                    -> {
                        retryControl(database, initial, HTTP_BAD_GATEWAY, null)
                        return
                    }
                }
            }
            contactOperations.withContactLock(contactId) {
                dispatchControlLocked(database, contactId, controlId)
            }
        }

        @Suppress("ReturnCount")
        private suspend fun dispatchControlLocked(
            database: ValenceDatabase,
            contactId: ContactId,
            controlId: String,
        ) {
            val nowMillis = clock.nowMillis()
            val item = database.outboxStore.dueControlItem(controlId, nowMillis) ?: return
            if (item.control.expiresAtMillis <= nowMillis) {
                database.outboxStore.completeControl(controlId)
                return
            }
            val contact = database.contactStore.getSecurityByContactId(contactId) ?: return
            if (contact.blocked) {
                database.outboxStore.deleteControlsForContact(contactId)
                return
            }
            if (contact.trustState == ContactTrustState.CHANGED) {
                database.outboxStore.pauseControlsForIdentityChange(contactId)
                return
            }
            val envelope =
                item.control.envelopeBlob?.copyBytes()
                    ?: sealControl(database, item, contact)
                    ?: return
            val currentContact =
                database.contactStore.getSecurityByContactId(contactId) ?: run {
                    envelope.fill(0)
                    return
                }
            if (currentContact.blocked) {
                envelope.fill(0)
                database.outboxStore.deleteControlsForContact(contactId)
                return
            }
            if (currentContact.trustState == ContactTrustState.CHANGED) {
                envelope.fill(0)
                database.outboxStore.pauseControlsForIdentityChange(contactId)
                return
            }
            sendControlEnvelope(database, item, currentContact, envelope)
        }

        @Suppress("ReturnCount")
        private suspend fun sealControl(
            database: ValenceDatabase,
            item: StoredControlOutboxItem,
            contact: ContactSecurityStorage,
        ): ByteArray? {
            val nowMillis = clock.nowMillis()
            if (item.control.expiresAtMillis <= nowMillis) {
                database.outboxStore.completeControl(item.control.controlId)
                return null
            }
            val payload = item.control.payloadBlob?.copyBytes() ?: return null
            return try {
                val mailboxId = MailboxId(contact.mailboxId)
                val operation = openControlSession(database, item, mailboxId) ?: return null
                try {
                    sealControlWithSession(database, item, mailboxId, operation, payload, nowMillis)
                } finally {
                    operation.close()
                }
            } finally {
                payload.fill(0)
            }
        }

        @Suppress("ReturnCount")
        private suspend fun openControlSession(
            database: ValenceDatabase,
            item: StoredControlOutboxItem,
            mailboxId: MailboxId,
            retryItems: List<StoredControlOutboxItem> = listOf(item),
        ): SignalStateOperation? {
            val remoteUuid = mailboxUuidMapper.toUuid(mailboxId)?.toString()
            if (remoteUuid == null) {
                retryControls(database, retryItems, HTTP_BAD_GATEWAY, null)
                return null
            }
            val operation =
                when (val opened = operationFactory.openForContact(mailboxId)) {
                    is SignalStateOperationResult.Opened -> {
                        opened.operation
                    }

                    is SignalStateOperationResult.Failed -> {
                        retryControls(database, retryItems, HTTP_BAD_GATEWAY, null)
                        return null
                    }
                }
            if (operation.stateStore.getSession(remoteUuid) == null) {
                operation.close()
                retryControls(database, retryItems, HTTP_BAD_GATEWAY, null)
                return null
            }
            return operation
        }

        @Suppress("ReturnCount")
        private suspend fun sealControlWithSession(
            database: ValenceDatabase,
            item: StoredControlOutboxItem,
            mailboxId: MailboxId,
            operation: SignalStateOperation,
            payload: ByteArray,
            nowMillis: Long,
            controlIds: List<String> = listOf(item.control.controlId),
            retryItems: List<StoredControlOutboxItem> = listOf(item),
        ): ByteArray? {
            val localMailboxId = operation.localMailboxId ?: return null
            val certificate =
                senderCertificate(database) ?: run {
                    retryControls(database, retryItems, HTTP_BAD_GATEWAY, null)
                    return null
                }
            return try {
                when (
                    val sealed =
                        withContext(dispatchers.default) {
                            sealedSender.seal(
                                stateStore = operation.stateStore,
                                localMailboxId = localMailboxId,
                                remoteMailboxId = mailboxId,
                                senderCertificate = certificate,
                                plaintext = payload,
                            )
                        }
                ) {
                    is CryptoResult.Failure -> {
                        retryControls(database, retryItems, HTTP_BAD_GATEWAY, null)
                        null
                    }

                    is CryptoResult.Success -> {
                        persistSealedControl(
                            database,
                            item,
                            operation,
                            sealed.value,
                            nowMillis,
                            controlIds,
                            retryItems,
                        )
                    }
                }
            } finally {
                certificate.fill(0)
            }
        }

        private suspend fun persistSealedControl(
            database: ValenceDatabase,
            item: StoredControlOutboxItem,
            operation: SignalStateOperation,
            envelope: ByteArray,
            nowMillis: Long,
            controlIds: List<String>,
            retryItems: List<StoredControlOutboxItem>,
        ): ByteArray? =
            try {
                val result =
                    if (item.control.controlKind == DELIVERY_RECEIPT_CONTROL_KIND) {
                        operation.sealControlBatchOutbound(controlIds, envelope, nowMillis)
                    } else {
                        operation.sealControlOutbound(item.control.controlId, envelope, nowMillis)
                    }
                when (result) {
                    SignalStateCommitResult.Committed -> {
                        envelope.copyOf()
                    }

                    SignalStateCommitResult.IdentityChanged -> {
                        database.outboxStore.pauseControlsForIdentityChange(item.control.contactId)
                        null
                    }

                    SignalStateCommitResult.MissingOutbox,
                    SignalStateCommitResult.MissingMessage,
                    SignalStateCommitResult.Duplicate,
                    -> {
                        null
                    }

                    SignalStateCommitResult.KeyMaterialUnavailable,
                    SignalStateCommitResult.NotBlocked,
                    SignalStateCommitResult.SessionConflict,
                    SignalStateCommitResult.CapacityExceeded,
                    -> {
                        retryControls(database, retryItems, HTTP_BAD_GATEWAY, null)
                        null
                    }
                }
            } finally {
                envelope.fill(0)
            }

        private suspend fun sendControlEnvelope(
            database: ValenceDatabase,
            item: StoredControlOutboxItem,
            contact: ContactSecurityStorage,
            envelope: ByteArray,
        ) {
            val deliveryKey = contact.deliveryKey?.copyBytes()
            if (deliveryKey == null) {
                pauseControlForStaleDeliveryKey(database, contact)
                envelope.fill(0)
                return
            }
            val sendResult =
                try {
                    anonymousDeliveryApi.send(
                        mailboxId = contact.mailboxId,
                        deliveryKey = deliveryKey,
                        envelope = envelope,
                    )
                } finally {
                    deliveryKey.fill(0)
                    envelope.fill(0)
                }
            when (sendResult) {
                is AnonymousSendResult.Accepted -> {
                    database.outboxStore.completeControl(item.control.controlId)
                }

                AnonymousSendResult.Unauthorized -> {
                    pauseControlForStaleDeliveryKey(database, contact)
                }

                is AnonymousSendResult.RateLimited -> {
                    retryControl(database, item, HTTP_TOO_MANY_REQUESTS, sendResult.retryAfterSeconds)
                }

                is AnonymousSendResult.PermanentFailure -> {
                    database.outboxStore.completeControl(item.control.controlId)
                }

                is AnonymousSendResult.TransientFailure -> {
                    retryControl(database, item, sendResult.statusCode ?: HTTP_BAD_GATEWAY, null)
                }

                AnonymousSendResult.TransportFailure -> {
                    retryControl(database, item, ERROR_TRANSPORT, null)
                }

                AnonymousSendResult.InvalidResponse -> {
                    retryControl(database, item, HTTP_BAD_GATEWAY, null)
                }
            }
        }

        private suspend fun pauseControlForStaleDeliveryKey(
            database: ValenceDatabase,
            contact: ContactSecurityStorage,
        ) {
            when (
                database.outboxStore.pauseControlForContactAtRevision(
                    contact.contactId,
                    contact.deliveryKeyRevision,
                )
            ) {
                DeliveryKeyPauseResult.Paused -> Unit
                DeliveryKeyPauseResult.RevisionChanged -> workScheduler.scheduleNow()
            }
        }

        private suspend fun retryControl(
            database: ValenceDatabase,
            item: StoredControlOutboxItem,
            errorCode: Int,
            retryAfterSeconds: Long?,
        ) {
            val nowMillis = clock.nowMillis()
            if (nowMillis >= item.control.expiresAtMillis) {
                database.outboxStore.completeControl(item.control.controlId)
                return
            }
            val attemptCount = item.control.attemptCount + 1
            val nextAttemptAt =
                minOf(
                    safeAdd(nowMillis, retryPolicy.delayMillis(attemptCount, retryAfterSeconds)),
                    item.control.expiresAtMillis,
                )
            database.outboxStore.scheduleControlRetry(
                item.control.controlId,
                attemptCount,
                nextAttemptAt,
                errorCode.coerceIn(0, MAX_ERROR_CODE),
            )
        }

        private suspend fun retryControls(
            database: ValenceDatabase,
            items: List<StoredControlOutboxItem>,
            errorCode: Int,
            retryAfterSeconds: Long?,
        ) {
            items.forEach { item -> retryControl(database, item, errorCode, retryAfterSeconds) }
        }

        @Suppress("ReturnCount")
        private suspend fun dispatch(
            contactId: ContactId,
            messageId: MessageId,
        ) {
            val database = openDatabase()
            val initial = database.outboxStore.dueItem(messageId, clock.nowMillis()) ?: return
            if (database.contactStore.getSecurityByContactId(contactId)?.blocked == true) {
                database.outboxStore.failMessage(messageId)
                return
            }
            if (initial.envelope == null) {
                when (val session = sessionRepository.get().ensureSession(contactId)) {
                    SessionSetupResult.Established,
                    SessionSetupResult.AlreadyEstablished,
                    -> {}

                    SessionSetupResult.Blocked,
                    SessionSetupResult.IdentityChanged,
                    -> {
                        LOGGER.warning("Outbound send deferred (contact identity requires review)")
                        database.outboxStore.pauseForIdentityChange(contactId)
                        return
                    }

                    SessionSetupResult.StaleDeliveryKey -> {
                        LOGGER.warning("Outbound send deferred (recipient delivery key is stale)")
                        val contact = database.contactStore.getSecurityByContactId(contactId) ?: return
                        pauseForStaleDeliveryKey(database, contact)
                        return
                    }

                    SessionSetupResult.ContactBlocked -> {
                        database.outboxStore.failMessage(messageId)
                        return
                    }

                    is SessionSetupResult.RateLimited -> {
                        LOGGER.warning("Outbound send deferred (prekey request was rate limited)")
                        retry(database, initial, HTTP_TOO_MANY_REQUESTS, session.retryAfterSeconds)
                        return
                    }

                    SessionSetupResult.UnknownContact -> {
                        LOGGER.warning("Outbound send stopped (contact is unavailable)")
                        database.outboxStore.failMessage(messageId)
                        return
                    }

                    SessionSetupResult.AccountUnavailable,
                    SessionSetupResult.InvalidBundle,
                    SessionSetupResult.CryptographicFailure,
                    SessionSetupResult.PersistenceFailure,
                    SessionSetupResult.NetworkFailure,
                    -> {
                        LOGGER.warning("Outbound send deferred (session setup: ${session.javaClass.simpleName})")
                        retry(database, initial, HTTP_BAD_GATEWAY, null)
                        return
                    }
                }
            }
            contactOperations.withContactLock(contactId) {
                dispatchLocked(database, contactId, messageId)
            }
        }

        @Suppress("ReturnCount")
        private suspend fun dispatchLocked(
            database: ValenceDatabase,
            contactId: ContactId,
            messageId: MessageId,
        ) {
            val nowMillis = clock.nowMillis()
            val item = database.outboxStore.dueItem(messageId, nowMillis) ?: return
            if (item.outbox.expiresAtMillis <= nowMillis) {
                database.outboxStore.failMessage(messageId)
                return
            }
            val contact = database.contactStore.getSecurityByContactId(contactId) ?: return
            if (contact.blocked) {
                database.outboxStore.failMessage(messageId)
                return
            }
            if (contact.trustState == ContactTrustState.CHANGED) {
                LOGGER.warning("Outbound send deferred (contact identity requires review)")
                database.outboxStore.pauseForIdentityChange(contactId)
                return
            }
            val envelope = loadEnvelopeForDispatch(database, item, contact) ?: return
            val currentContact =
                database.contactStore.getSecurityByContactId(contactId) ?: run {
                    envelope.fill(0)
                    return
                }
            if (currentContact.trustState == ContactTrustState.CHANGED) {
                envelope.fill(0)
                database.outboxStore.pauseForIdentityChange(contactId)
                return
            }
            sendEnvelope(database, item, currentContact, envelope)
        }

        @Suppress("ReturnCount")
        private suspend fun loadEnvelopeForDispatch(
            database: ValenceDatabase,
            item: StoredOutboxItem,
            contact: ContactSecurityStorage,
        ): ByteArray? {
            item.envelope?.copyBytes()?.let { return it }
            return when (val result = seal(database, item.message, contact)) {
                is SealResult.Ready -> {
                    result.envelope
                }

                is SealResult.Retry -> {
                    LOGGER.warning("Outbound send deferred (message sealing: ${result.reason})")
                    retry(database, item, HTTP_BAD_GATEWAY, null)
                    null
                }

                SealResult.IdentityChanged -> {
                    LOGGER.warning("Outbound send deferred (contact identity changed during sealing)")
                    database.outboxStore.pauseForIdentityChange(item.contactId)
                    null
                }

                SealResult.MissingOutbox -> {
                    null
                }

                SealResult.Expired -> {
                    database.outboxStore.failMessage(item.outbox.messageId)
                    null
                }
            }
        }

        private suspend fun sendEnvelope(
            database: ValenceDatabase,
            item: StoredOutboxItem,
            contact: ContactSecurityStorage,
            envelope: ByteArray,
        ) {
            val deliveryKey = contact.deliveryKey?.copyBytes()
            if (deliveryKey == null) {
                when (
                    database.outboxStore.pauseForContactAtRevision(
                        contact.contactId,
                        contact.deliveryKeyRevision,
                    )
                ) {
                    DeliveryKeyPauseResult.Paused -> Unit
                    DeliveryKeyPauseResult.RevisionChanged -> Unit
                }
                envelope.fill(0)
                return
            }
            val sendResult =
                try {
                    anonymousDeliveryApi.send(
                        mailboxId = contact.mailboxId,
                        deliveryKey = deliveryKey,
                        envelope = envelope,
                    )
                } finally {
                    deliveryKey.fill(0)
                    envelope.fill(0)
                }
            handleSendResult(database, item, contact, sendResult)
        }

        private suspend fun handleSendResult(
            database: ValenceDatabase,
            item: StoredOutboxItem,
            contact: ContactSecurityStorage,
            sendResult: AnonymousSendResult,
        ) {
            when (sendResult) {
                is AnonymousSendResult.Accepted -> {
                    markAccepted(database, item, sendResult)
                }

                AnonymousSendResult.Unauthorized -> {
                    LOGGER.warning("Outbound send deferred (recipient delivery key was rejected)")
                    when (
                        database.outboxStore.pauseForContactAtRevision(
                            contact.contactId,
                            contact.deliveryKeyRevision,
                        )
                    ) {
                        DeliveryKeyPauseResult.Paused -> Unit
                        DeliveryKeyPauseResult.RevisionChanged -> Unit
                    }
                }

                is AnonymousSendResult.RateLimited -> {
                    LOGGER.warning("Outbound send deferred (relay rate limited the request)")
                    retry(database, item, HTTP_TOO_MANY_REQUESTS, sendResult.retryAfterSeconds)
                }

                is AnonymousSendResult.PermanentFailure -> {
                    LOGGER.severe("Outbound send rejected permanently (HTTP ${sendResult.statusCode})")
                    database.outboxStore.failMessage(item.outbox.messageId)
                }

                is AnonymousSendResult.TransientFailure -> {
                    LOGGER.warning("Outbound send deferred (relay response: ${sendResult.statusCode ?: "unknown"})")
                    retry(database, item, sendResult.statusCode ?: HTTP_BAD_GATEWAY, null)
                }

                AnonymousSendResult.TransportFailure -> {
                    LOGGER.warning("Outbound send deferred (transport failure)")
                    retry(database, item, ERROR_TRANSPORT, null)
                }

                AnonymousSendResult.InvalidResponse -> {
                    LOGGER.warning("Outbound send deferred (invalid relay response)")
                    retry(database, item, HTTP_BAD_GATEWAY, null)
                }
            }
        }

        private suspend fun markAccepted(
            database: ValenceDatabase,
            item: StoredOutboxItem,
            accepted: AnonymousSendResult.Accepted,
        ) {
            when (database.messageStore.markSent(item.outbox.messageId, accepted.serverTsMillis)) {
                MessageMutationResult.Updated,
                MessageMutationResult.MissingOutbox,
                -> Unit

                MessageMutationResult.MissingMessage -> error("Accepted message is missing locally")

                MessageMutationResult.SessionConflict -> error("Accepted message session changed unexpectedly")
            }
        }

        @Suppress("ReturnCount")
        private suspend fun seal(
            database: ValenceDatabase,
            message: Message,
            contact: ContactSecurityStorage,
        ): SealResult {
            val nowMillis = clock.nowMillis()
            if (message.createdAtMillis + OUTBOX_TTL_MILLIS <= nowMillis) return SealResult.Expired
            val mailboxId = MailboxId(contact.mailboxId)
            val remoteUuid =
                mailboxUuidMapper.toUuid(mailboxId)?.toString()
                    ?: return SealResult.Retry("invalid recipient address")
            val operation =
                when (val opened = operationFactory.openForContact(mailboxId)) {
                    is SignalStateOperationResult.Opened -> {
                        opened.operation
                    }

                    is SignalStateOperationResult.Failed -> {
                        return if (opened.reason == SignalStateOperationFailure.IdentityChanged) {
                            SealResult.IdentityChanged
                        } else {
                            SealResult.Retry("signal state unavailable: ${opened.reason}")
                        }
                    }
                }
            return try {
                sealWithOperation(database, message, mailboxId, remoteUuid, nowMillis, operation)
            } finally {
                operation.close()
            }
        }

        @Suppress("ReturnCount")
        private suspend fun sealWithOperation(
            database: ValenceDatabase,
            message: Message,
            mailboxId: MailboxId,
            remoteUuid: String,
            nowMillis: Long,
            operation: SignalStateOperation,
        ): SealResult {
            if (operation.stateStore.getSession(remoteUuid) == null) return SealResult.Retry("session unavailable")
            val localMailboxId = operation.localMailboxId ?: return SealResult.Retry("local account unavailable")
            val certificate = senderCertificate(database) ?: return SealResult.Retry("sender certificate unavailable")
            return try {
                sealWithCertificate(
                    database,
                    message,
                    mailboxId,
                    nowMillis,
                    operation,
                    localMailboxId,
                    certificate,
                )
            } finally {
                certificate.fill(0)
            }
        }

        private suspend fun sealWithCertificate(
            database: ValenceDatabase,
            message: Message,
            mailboxId: MailboxId,
            nowMillis: Long,
            operation: SignalStateOperation,
            localMailboxId: MailboxId,
            certificate: ByteArray,
        ): SealResult {
            val senderProfile = senderProfile(database)
            val encoded =
                when (
                    val result =
                        plaintextCodec.encode(
                            Plaintext(
                                kind = message.kind,
                                messageId = message.id,
                                sentAt = message.sentAtMillis,
                                conversationId = message.conversationId,
                                body = message.body,
                                replyToId = message.replyToId,
                                senderProfile = senderProfile,
                                attachments = message.attachments,
                            ),
                        )
                ) {
                    is PlaintextCodecResult.Success -> result.value
                    is PlaintextCodecResult.Failure -> return SealResult.Retry("message encoding failed")
                }
            return try {
                when (
                    val sealed =
                        withContext(dispatchers.default) {
                            sealedSender.seal(
                                stateStore = operation.stateStore,
                                localMailboxId = localMailboxId,
                                remoteMailboxId = mailboxId,
                                senderCertificate = certificate,
                                plaintext = encoded,
                            )
                        }
                ) {
                    is CryptoResult.Failure -> SealResult.Retry("sealed sender failed: ${sealed.reason}")
                    is CryptoResult.Success -> commitSealedMessage(message, nowMillis, operation, sealed.value)
                }
            } finally {
                encoded.fill(0)
            }
        }

        private suspend fun senderProfile(database: ValenceDatabase): SenderProfile? {
            val account = database.keyStore.getAccountState()
            val generation = account?.nextDeliveryKeyGeneration?.minus(1)?.takeIf { it >= 1 }
            val displayName =
                database.preferencesStore
                    .get()
                    ?.nickname
                    ?.let(::sanitizeDisplayName)
                    ?.takeIf(String::isNotBlank)
            val storedKey = database.keyStore.getDeliveryKey()
            val keyBytes = storedKey?.keyBytes?.copyBytes()
            val deliveryKey =
                if (keyBytes != null && keyBytes.size == DELIVERY_KEY_BYTES && generation != null) {
                    Base64.getUrlEncoder().withoutPadding().encodeToString(keyBytes)
                } else {
                    null
                }
            keyBytes?.fill(0)
            return if (displayName == null && deliveryKey == null) {
                null
            } else {
                SenderProfile(
                    displayName = displayName,
                    deliveryKey = deliveryKey,
                    deliveryKeyGeneration = generation.takeIf { deliveryKey != null },
                )
            }
        }

        private fun sanitizeDisplayName(value: String): String {
            val result = StringBuilder()
            var index = 0
            var count = 0
            while (index < value.length && count < MAX_SENDER_NAME_CODE_POINTS) {
                val codePoint = value.codePointAt(index)
                if (!Character.isISOControl(codePoint)) {
                    result.appendCodePoint(codePoint)
                    count += 1
                }
                index += Character.charCount(codePoint)
            }
            return result.toString().trim()
        }

        private suspend fun commitSealedMessage(
            message: Message,
            nowMillis: Long,
            operation: SignalStateOperation,
            sealedEnvelope: ByteArray,
        ): SealResult =
            try {
                when (
                    operation.sealOutbound(
                        messageId = message.id,
                        envelope = sealedEnvelope,
                        updatedAtMillis = nowMillis,
                    )
                ) {
                    SignalStateCommitResult.Committed -> {
                        SealResult.Ready(sealedEnvelope.copyOf())
                    }

                    SignalStateCommitResult.IdentityChanged -> {
                        SealResult.IdentityChanged
                    }

                    SignalStateCommitResult.MissingOutbox,
                    SignalStateCommitResult.MissingMessage,
                    SignalStateCommitResult.Duplicate,
                    -> {
                        SealResult.MissingOutbox
                    }

                    SignalStateCommitResult.KeyMaterialUnavailable -> {
                        SealResult.Retry("session persistence unavailable")
                    }

                    SignalStateCommitResult.NotBlocked,
                    SignalStateCommitResult.SessionConflict,
                    SignalStateCommitResult.CapacityExceeded,
                    -> {
                        SealResult.Retry("outbox commit conflict")
                    }
                }
            } finally {
                sealedEnvelope.fill(0)
            }

        private suspend fun senderCertificate(database: ValenceDatabase): ByteArray? {
            val nowMillis = clock.nowMillis()
            val existing = database.keyStore.getSenderCertificate()
            if (existing != null && existing.expiresAtMillis > nowMillis) {
                if (existing.expiresAtMillis - nowMillis < CERTIFICATE_REFRESH_WINDOW_MILLIS) {
                    refreshCertificateInBackground()
                }
                return existing.certificate.copyBytes()
            }
            return if (authRepository.refreshSenderCertificate() == AuthOperationResult.Completed) {
                database.keyStore
                    .getSenderCertificate()
                    ?.takeIf { it.expiresAtMillis > clock.nowMillis() }
                    ?.certificate
                    ?.copyBytes()
            } else {
                null
            }
        }

        private fun refreshCertificateInBackground() {
            if (!certificateRefreshInProgress.compareAndSet(false, true)) return
            certificateRefreshScope.launch {
                try {
                    authRepository.refreshSenderCertificate()
                } finally {
                    certificateRefreshInProgress.set(false)
                }
            }
        }

        private suspend fun pauseForStaleDeliveryKey(
            database: ValenceDatabase,
            contact: ContactSecurityStorage,
        ) {
            when (
                database.outboxStore.pauseForContactAtRevision(
                    contact.contactId,
                    contact.deliveryKeyRevision,
                )
            ) {
                DeliveryKeyPauseResult.Paused -> Unit
                DeliveryKeyPauseResult.RevisionChanged -> workScheduler.scheduleNow()
            }
        }

        private suspend fun retry(
            database: ValenceDatabase,
            item: com.lnight.valence.core.database.StoredOutboxItem,
            errorCode: Int,
            retryAfterSeconds: Long?,
        ) {
            val nowMillis = clock.nowMillis()
            if (nowMillis >= item.outbox.expiresAtMillis) {
                database.outboxStore.failMessage(item.outbox.messageId)
                return
            }
            val nextAttemptCount = item.outbox.attemptCount + 1
            val delayMillis = retryPolicy.delayMillis(nextAttemptCount, retryAfterSeconds)
            val candidate = safeAdd(nowMillis, delayMillis)
            val nextAttemptAt = minOf(candidate, item.outbox.expiresAtMillis)
            database.outboxStore.scheduleRetry(
                messageId = item.outbox.messageId,
                attemptCount = nextAttemptCount,
                nextAttemptAtMillis = nextAttemptAt,
                lastErrorCode = errorCode.coerceIn(0, MAX_ERROR_CODE),
            )
        }

        private suspend fun openDatabase(): ValenceDatabase =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database
                is DatabaseOpenResult.OpenFailed -> throw result.cause
                DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
            }

        private fun safeAdd(
            left: Long,
            right: Long,
        ): Long = if (Long.MAX_VALUE - left < right) Long.MAX_VALUE else left + right

        private sealed interface SealResult {
            data class Ready(
                val envelope: ByteArray,
            ) : SealResult

            data class Retry(
                val reason: String,
            ) : SealResult

            data object IdentityChanged : SealResult

            data object MissingOutbox : SealResult

            data object Expired : SealResult
        }

        private companion object {
            const val TAG = "OutboundDrain"
            val LOGGER: Logger = Logger.getLogger(TAG)
            const val DELIVERY_KEY_BYTES = 16
            const val MAX_SENDER_NAME_CODE_POINTS = 64
            const val CERTIFICATE_REFRESH_WINDOW_MILLIS = 6 * 60 * 60 * 1_000L
            val OUTBOX_TTL_MILLIS = TimeUnit.DAYS.toMillis(30)
            const val MAX_ERROR_CODE = 9_999
            const val DUE_RECHECK_DELAY_MILLIS = 1_000L
            const val HTTP_TOO_MANY_REQUESTS = 429
            const val HTTP_BAD_GATEWAY = 502
            const val ERROR_TRANSPORT = 503
        }
    }
