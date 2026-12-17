package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.crypto.SealedUnsealResult
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryReceiptOutboxCandidate
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundDispositionResult
import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.database.QuarantineReason
import com.lnight.valence.core.database.QuarantineResult
import com.lnight.valence.core.database.QuarantinedInboundStorage
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactIdentityChangedEvent
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.DecodedPlaintext
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.Plaintext
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler
import com.lnight.valence.core.model.repository.IdentityChangeObserver
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import kotlinx.coroutines.withContext
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

internal interface InboundQuarantineReplayer {
    suspend fun replayForMailbox(mailboxId: String)
}

internal interface InboundDeliveryPipeline {
    suspend fun process(
        serverSeq: Long,
        serverTsMillis: Long,
        envelope: ByteArray,
    ): Long?

    suspend fun confirmedCursor(): Long?
}

@Singleton
@Suppress("LargeClass")
internal class InboundFrameProcessor
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val operationFactory: SignalStateOperationFactory,
        private val sealedSender: SealedSender,
        private val plaintextCodec: PlaintextCodec,
        private val idGenerator: IdGenerator,
        private val identityChangeObserver: IdentityChangeObserver,
        private val contactOperations: ContactOperationCoordinator,
        private val outboundDrainCoordinator: OutboundDrainCoordinator,
        private val attachmentDownloadWorkScheduler: AttachmentDownloadWorkScheduler,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : InboundQuarantineReplayer,
        InboundDeliveryPipeline {
        override suspend fun replayForMailbox(mailboxId: String) {
            val database = openDatabase() ?: return
            database.inboundStore.quarantinedForMailbox(mailboxId).forEach { item ->
                processEnvelope(
                    serverSeq = item.serverSeq,
                    serverTsMillis = item.serverTsMillis,
                    envelope = item.envelope.copyBytes(),
                    quarantinedServerSeq = item.serverSeq,
                )
            }
        }

        override suspend fun process(
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
        ): Long? = processEnvelope(serverSeq, serverTsMillis, envelope, null)

        @Suppress("CyclomaticComplexMethod", "LongMethod", "ReturnCount")
        private suspend fun processEnvelope(
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            quarantinedServerSeq: Long?,
        ): Long? {
            try {
                val database = openDatabase() ?: return null
                if (quarantinedServerSeq == null && database.inboundStore.isSettled(serverSeq)) {
                    return database.inboundStore.confirmedCursor()
                }
                repeat(MAX_SESSION_CONFLICT_RETRIES) {
                    when (val opened = operationFactory.openInboundSnapshot()) {
                        is SignalStateOperationResult.Failed -> {
                            return null
                        }

                        is SignalStateOperationResult.Opened -> {
                            val operation = opened.operation
                            try {
                                val result =
                                    withContext(dispatchers.default) {
                                        sealedSender.unseal(
                                            stateStore = operation.stateStore,
                                            localMailboxId = operation.localMailboxId ?: return@withContext null,
                                            envelope = envelope,
                                            serverTsMillis = serverTsMillis,
                                        )
                                    } ?: return null
                                if (operation.hasKeyMaterialFailure) return null
                                when (result) {
                                    is SealedUnsealResult.Rejected -> {
                                        return settle(database, serverSeq, InboundDisposition.Rejected)
                                    }

                                    SealedUnsealResult.Duplicate -> {
                                        return settle(database, serverSeq, InboundDisposition.Duplicate)
                                    }

                                    is SealedUnsealResult.IdentityChanged -> {
                                        handleIdentityChange(
                                            database,
                                            operation,
                                            serverSeq,
                                            serverTsMillis,
                                            envelope,
                                            result.senderMailboxId,
                                            result.verifiedIdentityKey,
                                        )
                                        return database.inboundStore.confirmedCursor()
                                    }

                                    is SealedUnsealResult.Decrypted -> {
                                        when (
                                            processDecrypted(
                                                database = database,
                                                operation = operation,
                                                serverSeq = serverSeq,
                                                serverTsMillis = serverTsMillis,
                                                envelope = envelope,
                                                result = result,
                                                quarantinedServerSeq = quarantinedServerSeq,
                                            )
                                        ) {
                                            DecryptedProcessingResult.Committed,
                                            DecryptedProcessingResult.Settled,
                                            -> return database.inboundStore.confirmedCursor()

                                            DecryptedProcessingResult.Retry -> return@repeat

                                            DecryptedProcessingResult.Failed -> return null
                                        }
                                    }
                                }
                            } finally {
                                operation.close()
                            }
                        }
                    }
                }
                return null
            } finally {
                envelope.fill(0)
            }
        }

        private suspend fun processDecrypted(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            result: SealedUnsealResult.Decrypted,
            quarantinedServerSeq: Long?,
        ): DecryptedProcessingResult {
            val senderMailboxId = result.message.senderMailboxId
            val contactSnapshot = operation.contactForMailbox(senderMailboxId)
            if (contactSnapshot == null) {
                return settleUnknownSender(
                    database,
                    operation,
                    serverSeq,
                    serverTsMillis,
                    envelope,
                    senderMailboxId,
                    result,
                )
            }
            var drainAfterCommit = false
            val processing =
                contactOperations.withContactLock(contactSnapshot.contactId) {
                    val contact =
                        database.contactStore.getSecurityByMailboxId(senderMailboxId.value)
                            ?: run {
                                return@withContactLock settleUnknownSender(
                                    database,
                                    operation,
                                    serverSeq,
                                    serverTsMillis,
                                    envelope,
                                    senderMailboxId,
                                    result,
                                )
                            }
                    processDecryptedLocked(
                        database = database,
                        operation = operation,
                        serverSeq = serverSeq,
                        serverTsMillis = serverTsMillis,
                        envelope = envelope,
                        contact = contact,
                        result = result,
                        quarantinedServerSeq = quarantinedServerSeq,
                        onOutboundWorkQueued = { drainAfterCommit = true },
                    )
                }
            if (drainAfterCommit) outboundDrainCoordinator.drainDue()
            return processing
        }

        private suspend fun processDecryptedLocked(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            contact: ContactSecurityStorage,
            result: SealedUnsealResult.Decrypted,
            quarantinedServerSeq: Long?,
            onOutboundWorkQueued: () -> Unit,
        ): DecryptedProcessingResult =
            when {
                contact.blocked -> {
                    processBlockedContact(
                        database,
                        operation,
                        serverSeq,
                        serverTsMillis,
                        envelope,
                        contact,
                        result,
                        quarantinedServerSeq,
                    )
                }

                contact.trustState == ContactTrustState.CHANGED -> {
                    quarantine(
                        database,
                        serverSeq,
                        serverTsMillis,
                        envelope,
                        MailboxId(contact.mailboxId),
                        QuarantineReason.IdentityChanged,
                    )
                    DecryptedProcessingResult.Settled
                }

                else -> {
                    processTrustedContact(
                        database,
                        operation,
                        serverSeq,
                        serverTsMillis,
                        envelope,
                        contact,
                        result,
                        quarantinedServerSeq,
                        onOutboundWorkQueued,
                    )
                }
            }

        private suspend fun processBlockedContact(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            contact: ContactSecurityStorage,
            result: SealedUnsealResult.Decrypted,
            quarantinedServerSeq: Long?,
        ): DecryptedProcessingResult =
            if (operation.hasKeyMaterialFailure) {
                DecryptedProcessingResult.Failed
            } else {
                commitDecrypted(
                    database = database,
                    operation = operation,
                    serverSeq = serverSeq,
                    serverTsMillis = serverTsMillis,
                    envelope = envelope,
                    contact = contact,
                    identityKey = result.message.senderIdentityKey,
                    message = null,
                    control = null,
                    deliveryReceiptCandidate = null,
                    disposition = InboundDisposition.Blocked,
                    quarantinedServerSeq = quarantinedServerSeq,
                )
            }

        private suspend fun processTrustedContact(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            contact: ContactSecurityStorage,
            result: SealedUnsealResult.Decrypted,
            quarantinedServerSeq: Long?,
            onOutboundWorkQueued: () -> Unit,
        ): DecryptedProcessingResult {
            val decoded = decodePlaintext(result)
            return if (operation.hasKeyMaterialFailure) {
                DecryptedProcessingResult.Failed
            } else {
                val plaintextMessage = (decoded as? DecodedPlaintext.Message)?.plaintext
                val message = plaintextMessage?.toInboundMessage(serverSeq, serverTsMillis)
                val isDuplicate = message?.let { database.messageStore.getMessage(it.id) != null } == true
                val deliveryReceiptCandidate =
                    if (message != null && !isDuplicate) {
                        createDeliveryReceiptCandidate(message)
                    } else {
                        null
                    }
                if (message != null && !isDuplicate && deliveryReceiptCandidate == null) {
                    return DecryptedProcessingResult.Failed
                }
                val control = (decoded as? DecodedPlaintext.Control)?.value
                val disposition = dispositionFor(message, control)
                val commit =
                    commitDecrypted(
                        database = database,
                        operation = operation,
                        serverSeq = serverSeq,
                        serverTsMillis = serverTsMillis,
                        envelope = envelope,
                        contact = contact,
                        identityKey = result.message.senderIdentityKey,
                        message = message,
                        control = control,
                        deliveryReceiptCandidate = deliveryReceiptCandidate,
                        disposition = disposition,
                        quarantinedServerSeq = quarantinedServerSeq,
                    )
                if (
                    commit == DecryptedProcessingResult.Committed &&
                    (message != null || control is PlaintextControl.DeliveryKeyRotation)
                ) {
                    if (message?.attachments?.isNotEmpty() == true) {
                        attachmentDownloadWorkScheduler.scheduleNow()
                    }
                    onOutboundWorkQueued()
                }
                commit
            }
        }

        private fun dispositionFor(
            message: Message?,
            control: PlaintextControl?,
        ): InboundDisposition =
            when {
                message != null -> InboundDisposition.Stored
                control is PlaintextControl.DeliveryKeyRotation -> InboundDisposition.DeliveryKeyRotation
                control is PlaintextControl.DeliveryReceipt -> InboundDisposition.DeliveryReceipt
                else -> InboundDisposition.Rejected
            }

        private suspend fun createDeliveryReceiptCandidate(message: Message): DeliveryReceiptOutboxCandidate? {
            val controlId = idGenerator.newMessageId()
            val nowMillis = clock.nowMillis()
            val encoded =
                withContext(dispatchers.default) {
                    plaintextCodec.encodeControl(
                        control = PlaintextControl.DeliveryReceipt(listOf(message.id)),
                        messageId = controlId,
                        sentAtMillis = nowMillis,
                    )
                }
            return when (encoded) {
                is PlaintextCodecResult.Failure -> {
                    null
                }

                is PlaintextCodecResult.Success -> {
                    val bytes = encoded.value
                    try {
                        DeliveryReceiptOutboxCandidate(
                            controlId = controlId.value,
                            payloadBlob = ImmutableBytes(bytes),
                            nextAttemptAtMillis = Math.addExact(nowMillis, RECEIPT_DEBOUNCE_MILLIS),
                            expiresAtMillis = Math.addExact(nowMillis, CONTROL_EXPIRY_MILLIS),
                        )
                    } finally {
                        bytes.fill(0)
                    }
                }
            }
        }

        private suspend fun decodePlaintext(result: SealedUnsealResult.Decrypted): DecodedPlaintext? =
            result.message.plaintext.copyBytes().let { plaintextBytes ->
                try {
                    withContext(dispatchers.default) {
                        when (val plaintext = plaintextCodec.decode(plaintextBytes)) {
                            is PlaintextCodecResult.Success -> plaintext.value
                            is PlaintextCodecResult.Failure -> null
                        }
                    }
                } finally {
                    plaintextBytes.fill(0)
                }
            }

        private fun Plaintext.toInboundMessage(
            serverSeq: Long,
            serverTsMillis: Long,
        ): Message? {
            if (sentAt < 0) return null
            val now = clock.nowMillis()
            return Message(
                id = messageId,
                conversationId = idGenerator.newConversationId(),
                direction = MessageDirection.Inbound,
                status = MessageStatus.Delivered,
                kind = kind,
                body = body,
                replyToId = replyToId,
                attachments = attachments,
                sentAtMillis = sentAt,
                serverSeq = serverSeq,
                serverTsMillis = serverTsMillis,
                receivedAtMillis = now,
                createdAtMillis = now,
            )
        }

        @Suppress("CyclomaticComplexMethod", "LongMethod", "NestedBlockDepth")
        private suspend fun settleUnknownSender(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            senderMailboxId: MailboxId,
            result: SealedUnsealResult.Decrypted,
        ): DecryptedProcessingResult {
            val plaintextBytes = result.message.plaintext.copyBytes()
            return try {
                val decoded =
                    withContext(dispatchers.default) {
                        when (val plaintext = plaintextCodec.decode(plaintextBytes)) {
                            is PlaintextCodecResult.Success -> plaintext.value
                            is PlaintextCodecResult.Failure -> null
                        }
                    }
                when (decoded) {
                    is DecodedPlaintext.Control -> {
                        settle(database, serverSeq, InboundDisposition.Rejected)
                            ?.let { DecryptedProcessingResult.Settled }
                            ?: DecryptedProcessingResult.Failed
                    }

                    is DecodedPlaintext.Message -> {
                        val profile = decoded.plaintext.senderProfile
                        if (profile == null) {
                            quarantineUnknownSender(database, serverSeq, serverTsMillis, envelope, senderMailboxId)
                        } else {
                            val nowMillis = clock.nowMillis()
                            val deliveryKey =
                                profile.deliveryKey?.let { Base64.getUrlDecoder().decode(it) }
                            val request =
                                MessageRequestStorage(
                                    requestId = idGenerator.newMessageId().value,
                                    senderMailboxId = senderMailboxId.value,
                                    serverSeq = serverSeq,
                                    serverTsMillis = serverTsMillis,
                                    envelope = ImmutableBytes(envelope),
                                    plaintextPayload = ImmutableBytes(plaintextBytes),
                                    messageId = decoded.plaintext.messageId.value,
                                    kind = decoded.plaintext.kind.ordinal,
                                    sentAtMillis = decoded.plaintext.sentAt,
                                    replyToId = decoded.plaintext.replyToId?.value,
                                    body = decoded.plaintext.body,
                                    displayName = profile.displayName,
                                    deliveryKey = deliveryKey?.let(::ImmutableBytes),
                                    deliveryKeyGeneration = profile.deliveryKeyGeneration,
                                    receivedAtMillis = nowMillis,
                                    expiresAtMillis = nowMillis + MESSAGE_REQUEST_RETENTION_MILLIS,
                                )
                            try {
                                when (
                                    operation.commitPendingSenderInbound(
                                        PendingSenderInboundRequest(
                                            serverSeq = serverSeq,
                                            serverTsMillis = serverTsMillis,
                                            senderMailboxId = senderMailboxId,
                                            identityKey = result.message.senderIdentityKey,
                                            messageRequest = request,
                                            disposition = InboundDisposition.MessageRequest,
                                            committedAtMillis = nowMillis,
                                            expiresAtMillis = request.expiresAtMillis,
                                        ),
                                    )
                                ) {
                                    SignalStateCommitResult.Committed,
                                    SignalStateCommitResult.Duplicate,
                                    -> {
                                        DecryptedProcessingResult.Committed
                                    }

                                    SignalStateCommitResult.CapacityExceeded -> {
                                        quarantineUnknownSender(
                                            database,
                                            serverSeq,
                                            serverTsMillis,
                                            envelope,
                                            senderMailboxId,
                                        )
                                    }

                                    SignalStateCommitResult.SessionConflict -> {
                                        DecryptedProcessingResult.Retry
                                    }

                                    SignalStateCommitResult.NotBlocked -> {
                                        DecryptedProcessingResult.Retry
                                    }

                                    SignalStateCommitResult.IdentityChanged -> {
                                        DecryptedProcessingResult.Failed
                                    }

                                    SignalStateCommitResult.KeyMaterialUnavailable,
                                    SignalStateCommitResult.MissingMessage,
                                    SignalStateCommitResult.MissingOutbox,
                                    -> {
                                        DecryptedProcessingResult.Failed
                                    }
                                }
                            } finally {
                                deliveryKey?.fill(0)
                            }
                        }
                    }

                    null -> {
                        quarantineUnknownSender(database, serverSeq, serverTsMillis, envelope, senderMailboxId)
                    }
                }
            } finally {
                plaintextBytes.fill(0)
            }
        }

        private suspend fun quarantineUnknownSender(
            database: ValenceDatabase,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            senderMailboxId: MailboxId,
        ): DecryptedProcessingResult =
            when (
                quarantine(
                    database,
                    serverSeq,
                    serverTsMillis,
                    envelope,
                    senderMailboxId,
                    QuarantineReason.UnknownSender,
                )
            ) {
                is QuarantineResult.Stored,
                is QuarantineResult.AlreadySettled,
                -> DecryptedProcessingResult.Settled

                QuarantineResult.CapacityExceeded -> DecryptedProcessingResult.Failed
            }

        private suspend fun commitDecrypted(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            contact: ContactSecurityStorage,
            identityKey: CryptoBytes,
            message: Message?,
            control: PlaintextControl?,
            deliveryReceiptCandidate: DeliveryReceiptOutboxCandidate?,
            disposition: InboundDisposition,
            quarantinedServerSeq: Long?,
        ): DecryptedProcessingResult {
            val commitResult =
                operation.commitInbound(
                    InboundCommitRequest(
                        serverSeq = serverSeq,
                        serverTsMillis = serverTsMillis,
                        contact = contact,
                        identityKey = identityKey,
                        message = message,
                        control = control,
                        deliveryReceiptCandidate = deliveryReceiptCandidate,
                        disposition = disposition,
                        committedAtMillis = clock.nowMillis(),
                        quarantinedServerSeq = quarantinedServerSeq,
                        allowSettledReplay = quarantinedServerSeq != null,
                    ),
                )
            return when (commitResult) {
                SignalStateCommitResult.Committed,
                SignalStateCommitResult.Duplicate,
                -> {
                    DecryptedProcessingResult.Committed
                }

                SignalStateCommitResult.SessionConflict,
                SignalStateCommitResult.NotBlocked,
                SignalStateCommitResult.CapacityExceeded,
                -> {
                    DecryptedProcessingResult.Retry
                }

                SignalStateCommitResult.IdentityChanged -> {
                    handleIdentityChangeLocked(
                        database = database,
                        operation = operation,
                        serverSeq = serverSeq,
                        serverTsMillis = serverTsMillis,
                        envelope = envelope,
                        senderMailboxId = contact.mailboxId.let(::MailboxId),
                        verifiedIdentityKey = identityKey,
                        quarantinedServerSeq = quarantinedServerSeq,
                    )
                    DecryptedProcessingResult.Settled
                }

                SignalStateCommitResult.KeyMaterialUnavailable,
                SignalStateCommitResult.MissingMessage,
                SignalStateCommitResult.MissingOutbox,
                -> {
                    DecryptedProcessingResult.Failed
                }
            }
        }

        private suspend fun handleIdentityChange(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            senderMailboxId: MailboxId,
            verifiedIdentityKey: CryptoBytes,
        ) {
            val contact = operation.contactForMailbox(senderMailboxId)
            if (contact == null) {
                quarantine(
                    database,
                    serverSeq,
                    serverTsMillis,
                    envelope,
                    senderMailboxId,
                    QuarantineReason.UnknownSender,
                )
                return
            }
            contactOperations.withContactLock(contact.contactId) {
                handleIdentityChangeLocked(
                    database = database,
                    operation = operation,
                    serverSeq = serverSeq,
                    serverTsMillis = serverTsMillis,
                    envelope = envelope,
                    senderMailboxId = senderMailboxId,
                    verifiedIdentityKey = verifiedIdentityKey,
                    quarantinedServerSeq = null,
                )
            }
        }

        private suspend fun handleIdentityChangeLocked(
            database: ValenceDatabase,
            operation: SignalStateOperation,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            senderMailboxId: MailboxId,
            verifiedIdentityKey: CryptoBytes,
            quarantinedServerSeq: Long?,
        ) {
            val contact = operation.contactForMailbox(senderMailboxId) ?: return
            when (
                database.inboundStore.recordBlockedDisposition(
                    contactId = contact.contactId,
                    serverSeq = serverSeq,
                    createdAtMillis = clock.nowMillis(),
                    quarantinedServerSeq = quarantinedServerSeq,
                )
            ) {
                is InboundDispositionResult.Settled,
                is InboundDispositionResult.AlreadySettled,
                -> {
                    return
                }

                InboundDispositionResult.NotBlocked -> {}
            }
            val update = operation.recordPendingIdentity(contact.contactId, verifiedIdentityKey)
            if (update == ContactIdentityUpdateResult.Recorded) {
                identityChangeObserver.notifyIdentityChanged(
                    ContactIdentityChangedEvent(contact.contactId, senderMailboxId),
                )
            }
            quarantine(
                database,
                serverSeq,
                serverTsMillis,
                envelope,
                senderMailboxId,
                QuarantineReason.IdentityChanged,
            )
        }

        private suspend fun quarantine(
            database: ValenceDatabase,
            serverSeq: Long,
            serverTsMillis: Long,
            envelope: ByteArray,
            senderMailboxId: MailboxId,
            reason: QuarantineReason,
        ): QuarantineResult {
            val now = clock.nowMillis()
            return database.inboundStore.quarantine(
                QuarantinedInboundStorage(
                    serverSeq = serverSeq,
                    senderMailboxId = senderMailboxId.value,
                    serverTsMillis = serverTsMillis,
                    envelope = ImmutableBytes(envelope),
                    reason = reason,
                    expiresAtMillis = now + QUARANTINE_RETENTION_MILLIS,
                ),
                now,
            )
        }

        private suspend fun settle(
            database: ValenceDatabase,
            serverSeq: Long,
            disposition: InboundDisposition,
        ): Long? =
            when (
                database.inboundStore.recordDisposition(
                    serverSeq = serverSeq,
                    disposition = disposition,
                    createdAtMillis = clock.nowMillis(),
                )
            ) {
                is InboundDispositionResult.Settled,
                is InboundDispositionResult.AlreadySettled,
                -> database.inboundStore.confirmedCursor()

                InboundDispositionResult.NotBlocked -> null
            }

        private suspend fun openDatabase(): ValenceDatabase? =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database

                is DatabaseOpenResult.OpenFailed,
                DatabaseOpenResult.PassphraseUnavailable,
                -> null
            }

        override suspend fun confirmedCursor(): Long? = openDatabase()?.inboundStore?.confirmedCursor()

        private companion object {
            const val MAX_SESSION_CONFLICT_RETRIES = 3
            const val QUARANTINE_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
            const val RECEIPT_DEBOUNCE_MILLIS = 250L
            val CONTROL_EXPIRY_MILLIS = TimeUnit.DAYS.toMillis(30)
            val MESSAGE_REQUEST_RETENTION_MILLIS = TimeUnit.DAYS.toMillis(30)
        }

        private enum class DecryptedProcessingResult {
            Committed,
            Settled,
            Retry,
            Failed,
        }
    }
