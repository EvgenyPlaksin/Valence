package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.crypto.CryptoResult
import com.lnight.valence.core.crypto.MailboxUuidMapper
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ControlOutboxStorage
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
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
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
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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
                database.outboxStore
                    .dueControlItems(
                        nowMillis,
                    ).forEach { dispatchControl(it.control.contactId, it.control.controlId) }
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
        ): SignalStateOperation? {
            val remoteUuid = mailboxUuidMapper.toUuid(mailboxId)?.toString()
            if (remoteUuid == null) {
                retryControl(database, item, HTTP_BAD_GATEWAY, null)
                return null
            }
            val operation =
                when (val opened = operationFactory.openForContact(mailboxId)) {
                    is SignalStateOperationResult.Opened -> {
                        opened.operation
                    }

                    is SignalStateOperationResult.Failed -> {
                        retryControl(database, item, HTTP_BAD_GATEWAY, null)
                        return null
                    }
                }
            if (operation.stateStore.getSession(remoteUuid) == null) {
                operation.close()
                retryControl(database, item, HTTP_BAD_GATEWAY, null)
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
        ): ByteArray? {
            val localMailboxId = operation.localMailboxId ?: return null
            val certificate =
                senderCertificate(database) ?: run {
                    retryControl(database, item, HTTP_BAD_GATEWAY, null)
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
                        retryControl(database, item, HTTP_BAD_GATEWAY, null)
                        null
                    }

                    is CryptoResult.Success -> {
                        persistSealedControl(database, item, operation, sealed.value, nowMillis)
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
        ): ByteArray? =
            try {
                when (operation.sealControlOutbound(item.control.controlId, envelope, nowMillis)) {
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
                    -> {
                        retryControl(database, item, HTTP_BAD_GATEWAY, null)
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
            val deliveryKey = contact.deliveryKey.copyBytes()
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
                        database.outboxStore.pauseForIdentityChange(contactId)
                        return
                    }

                    SessionSetupResult.StaleDeliveryKey -> {
                        val contact = database.contactStore.getSecurityByContactId(contactId) ?: return
                        pauseForStaleDeliveryKey(database, contact)
                        return
                    }

                    SessionSetupResult.ContactBlocked -> {
                        database.outboxStore.failMessage(messageId)
                        return
                    }

                    is SessionSetupResult.RateLimited -> {
                        retry(database, initial, HTTP_TOO_MANY_REQUESTS, session.retryAfterSeconds)
                        return
                    }

                    SessionSetupResult.UnknownContact -> {
                        database.outboxStore.failMessage(messageId)
                        return
                    }

                    SessionSetupResult.AccountUnavailable,
                    SessionSetupResult.InvalidBundle,
                    SessionSetupResult.CryptographicFailure,
                    SessionSetupResult.PersistenceFailure,
                    SessionSetupResult.NetworkFailure,
                    -> {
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

                SealResult.Retry -> {
                    retry(database, item, HTTP_BAD_GATEWAY, null)
                    null
                }

                SealResult.IdentityChanged -> {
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
            val deliveryKey = contact.deliveryKey.copyBytes()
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
                    markAccepted(database, item, sendResult)
                }

                AnonymousSendResult.Unauthorized -> {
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
                    retry(database, item, HTTP_TOO_MANY_REQUESTS, sendResult.retryAfterSeconds)
                }

                is AnonymousSendResult.PermanentFailure -> {
                    database.outboxStore.failMessage(item.outbox.messageId)
                }

                is AnonymousSendResult.TransientFailure -> {
                    retry(database, item, sendResult.statusCode ?: HTTP_BAD_GATEWAY, null)
                }

                AnonymousSendResult.TransportFailure -> {
                    retry(database, item, ERROR_TRANSPORT, null)
                }

                AnonymousSendResult.InvalidResponse -> {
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
            val remoteUuid = mailboxUuidMapper.toUuid(mailboxId)?.toString() ?: return SealResult.Retry
            val operation =
                when (val opened = operationFactory.openForContact(mailboxId)) {
                    is SignalStateOperationResult.Opened -> {
                        opened.operation
                    }

                    is SignalStateOperationResult.Failed -> {
                        return if (opened.reason == SignalStateOperationFailure.IdentityChanged) {
                            SealResult.IdentityChanged
                        } else {
                            SealResult.Retry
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
            if (operation.stateStore.getSession(remoteUuid) == null) return SealResult.Retry
            val localMailboxId = operation.localMailboxId ?: return SealResult.Retry
            val certificate = senderCertificate(database) ?: return SealResult.Retry
            return try {
                sealWithCertificate(message, mailboxId, nowMillis, operation, localMailboxId, certificate)
            } finally {
                certificate.fill(0)
            }
        }

        private suspend fun sealWithCertificate(
            message: Message,
            mailboxId: MailboxId,
            nowMillis: Long,
            operation: SignalStateOperation,
            localMailboxId: MailboxId,
            certificate: ByteArray,
        ): SealResult {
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
                            ),
                        )
                ) {
                    is PlaintextCodecResult.Success -> result.value
                    is PlaintextCodecResult.Failure -> return SealResult.Retry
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
                    is CryptoResult.Failure -> SealResult.Retry
                    is CryptoResult.Success -> commitSealedMessage(message, nowMillis, operation, sealed.value)
                }
            } finally {
                encoded.fill(0)
            }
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
                    SignalStateCommitResult.Committed -> SealResult.Ready(sealedEnvelope.copyOf())

                    SignalStateCommitResult.IdentityChanged -> SealResult.IdentityChanged

                    SignalStateCommitResult.MissingOutbox,
                    SignalStateCommitResult.MissingMessage,
                    SignalStateCommitResult.Duplicate,
                    -> SealResult.MissingOutbox

                    SignalStateCommitResult.KeyMaterialUnavailable -> SealResult.Retry

                    SignalStateCommitResult.NotBlocked,
                    SignalStateCommitResult.SessionConflict,
                    -> SealResult.Retry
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

            data object Retry : SealResult

            data object IdentityChanged : SealResult

            data object MissingOutbox : SealResult

            data object Expired : SealResult
        }

        private companion object {
            const val CERTIFICATE_REFRESH_WINDOW_MILLIS = 6 * 60 * 60 * 1_000L
            val OUTBOX_TTL_MILLIS = TimeUnit.DAYS.toMillis(30)
            const val MAX_ERROR_CODE = 9_999
            const val DUE_RECHECK_DELAY_MILLIS = 1_000L
            const val HTTP_TOO_MANY_REQUESTS = 429
            const val HTTP_BAD_GATEWAY = 502
            const val ERROR_TRANSPORT = 503
        }
    }
