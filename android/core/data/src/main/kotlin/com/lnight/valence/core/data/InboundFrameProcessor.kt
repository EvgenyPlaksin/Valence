package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.SealedSender
import com.lnight.valence.core.crypto.SealedUnsealResult
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundDispositionResult
import com.lnight.valence.core.database.QuarantineReason
import com.lnight.valence.core.database.QuarantinedInboundStorage
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.ContactIdentityChangedEvent
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageStatus
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.repository.IdentityChangeObserver
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

internal interface InboundQuarantineReplayer {
    suspend fun replayForMailbox(mailboxId: String)
}

@Singleton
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
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : InboundQuarantineReplayer {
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

        suspend fun process(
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
                                        val senderMailboxId = result.message.senderMailboxId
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
                                            return database.inboundStore.confirmedCursor()
                                        }
                                        if (contact.trustState == ContactTrustState.CHANGED) {
                                            quarantine(
                                                database,
                                                serverSeq,
                                                serverTsMillis,
                                                envelope,
                                                senderMailboxId,
                                                QuarantineReason.IdentityChanged,
                                            )
                                            return database.inboundStore.confirmedCursor()
                                        }
                                        val decoded =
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
                                        if (decoded != null && decoded.sentAt >= 0) {
                                            val now = clock.nowMillis()
                                            val message =
                                                Message(
                                                    id = decoded.messageId,
                                                    conversationId = idGenerator.newConversationId(),
                                                    direction = MessageDirection.Inbound,
                                                    status = MessageStatus.Delivered,
                                                    kind = decoded.kind,
                                                    body = decoded.body,
                                                    replyToId = decoded.replyToId,
                                                    sentAtMillis = decoded.sentAt,
                                                    serverSeq = serverSeq,
                                                    serverTsMillis = serverTsMillis,
                                                    receivedAtMillis = now,
                                                    createdAtMillis = now,
                                                )
                                            val commitResult =
                                                contactOperations.withContactLock(contact.contactId) {
                                                    operation.commitInbound(
                                                        InboundCommitRequest(
                                                            serverSeq = serverSeq,
                                                            serverTsMillis = serverTsMillis,
                                                            contact = contact,
                                                            identityKey = result.message.senderIdentityKey,
                                                            message = message,
                                                            disposition = InboundDisposition.Stored,
                                                            committedAtMillis = now,
                                                            quarantinedServerSeq = quarantinedServerSeq,
                                                            allowSettledReplay = quarantinedServerSeq != null,
                                                        ),
                                                    )
                                                }
                                            when (commitResult) {
                                                SignalStateCommitResult.Committed,
                                                SignalStateCommitResult.Duplicate,
                                                -> {
                                                    return database.inboundStore.confirmedCursor()
                                                }

                                                SignalStateCommitResult.SessionConflict -> {
                                                    return@repeat
                                                }

                                                SignalStateCommitResult.IdentityChanged -> {
                                                    handleIdentityChange(
                                                        database,
                                                        operation,
                                                        serverSeq,
                                                        serverTsMillis,
                                                        envelope,
                                                        senderMailboxId,
                                                        result.message.senderIdentityKey,
                                                    )
                                                    return database.inboundStore.confirmedCursor()
                                                }

                                                SignalStateCommitResult.KeyMaterialUnavailable,
                                                SignalStateCommitResult.MissingMessage,
                                                SignalStateCommitResult.MissingOutbox,
                                                -> {
                                                    return null
                                                }
                                            }
                                        } else {
                                            if (operation.hasKeyMaterialFailure) return null
                                            val commitResult =
                                                contactOperations.withContactLock(contact.contactId) {
                                                    operation.commitInbound(
                                                        InboundCommitRequest(
                                                            serverSeq = serverSeq,
                                                            serverTsMillis = serverTsMillis,
                                                            contact = contact,
                                                            identityKey = result.message.senderIdentityKey,
                                                            message = null,
                                                            disposition = InboundDisposition.Rejected,
                                                            committedAtMillis = clock.nowMillis(),
                                                            quarantinedServerSeq = quarantinedServerSeq,
                                                            allowSettledReplay = quarantinedServerSeq != null,
                                                        ),
                                                    )
                                                }
                                            when (commitResult) {
                                                SignalStateCommitResult.Committed,
                                                SignalStateCommitResult.Duplicate,
                                                -> return database.inboundStore.confirmedCursor()

                                                SignalStateCommitResult.SessionConflict -> return@repeat

                                                SignalStateCommitResult.IdentityChanged,
                                                SignalStateCommitResult.KeyMaterialUnavailable,
                                                SignalStateCommitResult.MissingMessage,
                                                SignalStateCommitResult.MissingOutbox,
                                                -> return null
                                            }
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
            val update =
                contactOperations.withContactLock(contact.contactId) {
                    operation.recordPendingIdentity(contact.contactId, verifiedIdentityKey)
                }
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
        ) {
            val now = clock.nowMillis()
            database.inboundStore.quarantine(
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
            }

        private suspend fun openDatabase(): ValenceDatabase? =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database

                is DatabaseOpenResult.OpenFailed,
                DatabaseOpenResult.PassphraseUnavailable,
                -> null
            }

        suspend fun confirmedCursor(): Long? = openDatabase()?.inboundStore?.confirmedCursor()

        private companion object {
            const val MAX_SESSION_CONFLICT_RETRIES = 3
            const val QUARANTINE_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
        }
    }
