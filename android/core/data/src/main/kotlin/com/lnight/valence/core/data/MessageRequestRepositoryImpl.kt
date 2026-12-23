package com.lnight.valence.core.data

import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.common.DispatcherProvider
import com.lnight.valence.core.common.IdGenerator
import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.DatabaseOpenResult
import com.lnight.valence.core.database.DeliveryReceiptOutboxCandidate
import com.lnight.valence.core.database.ImmutableBytes
import com.lnight.valence.core.database.MessageRequestAcceptCommit
import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.database.MessageRequestStoreResult
import com.lnight.valence.core.database.ValenceDatabase
import com.lnight.valence.core.database.ValenceDatabaseProvider
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.model.PlaintextCodec
import com.lnight.valence.core.model.PlaintextCodecResult
import com.lnight.valence.core.model.PlaintextControl
import com.lnight.valence.core.model.repository.AttachmentDownloadWorkScheduler
import com.lnight.valence.core.model.repository.MessageRequestRepository
import com.lnight.valence.core.model.repository.MessageRequestResult
import com.lnight.valence.core.model.repository.OutboundDrainCoordinator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_DISPLAY_NAME_LENGTH = 64

@Singleton
internal class MessageRequestRepositoryImpl
    @Inject
    constructor(
        private val databaseProvider: ValenceDatabaseProvider,
        private val contactIdentifiers: ContactIdentifierGenerator,
        private val idGenerator: IdGenerator,
        private val plaintextCodec: PlaintextCodec,
        private val messageRequestMessageMapper: MessageRequestMessageMapper,
        private val quarantineReplayer: InboundQuarantineReplayer,
        private val attachmentDownloadWorkScheduler: AttachmentDownloadWorkScheduler,
        private val outboundDrainCoordinator: OutboundDrainCoordinator,
        private val clock: Clock,
        private val dispatchers: DispatcherProvider,
    ) : MessageRequestRepository {
        override fun observeRequests(): Flow<List<MessageRequestSummary>> =
            flow {
                val database = withContext(dispatchers.io) { openDatabase() }
                emitAll(database.messageRequestStore.observeRequests())
            }

        @Suppress("CyclomaticComplexMethod", "LongMethod")
        override suspend fun accept(
            senderMailboxId: MailboxId,
            displayName: String?,
        ): MessageRequestResult =
            withContext(dispatchers.io) {
                val database = openDatabase()
                val mailboxId = senderMailboxId.value
                val requests = database.messageRequestStore.requestsForMailbox(mailboxId)
                val pending =
                    database.messageRequestStore.pendingSession(mailboxId)
                        ?: return@withContext if (requests.isEmpty()) {
                            MessageRequestResult.RequiresInvite
                        } else {
                            MessageRequestResult.PersistenceFailure
                        }
                if (requests.isEmpty()) return@withContext MessageRequestResult.RequiresInvite
                val returnKey =
                    when (val selection = selectDeliveryKey(requests)) {
                        DeliveryKeySelection.Missing -> {
                            return@withContext MessageRequestResult.RequiresInvite
                        }

                        DeliveryKeySelection.Conflict -> {
                            return@withContext MessageRequestResult.ConflictingDeliveryKey
                        }

                        is DeliveryKeySelection.Selected -> {
                            selection.value
                        }
                    }
                val returnKeyBytes = returnKey.first
                val existing = database.contactStore.getSecurityByMailboxId(mailboxId)
                if (existing?.blocked == true) {
                    returnKeyBytes.fill(0)
                    return@withContext MessageRequestResult.PersistenceFailure
                }
                val contactId = existing?.contactId ?: contactIdentifiers.newContactId()
                val conversationId = contactIdentifiers.newConversationId()
                val existingContact = existing?.let { database.contactStore.getContact(it.contactId) }
                val acceptedDisplayName =
                    sanitizeDisplayName(displayName)
                        ?: sanitizeDisplayName(existingContact?.displayName)
                        ?: requests.asReversed().firstNotNullOfOrNull { sanitizeDisplayName(it.displayName) }
                        ?: mailboxId
                val nowMillis = clock.nowMillis()
                val messages = mutableListOf<Message>()
                for (request in requests) {
                    when (
                        val result =
                            withContext(dispatchers.default) {
                                messageRequestMessageMapper.toDomain(request, conversationId)
                            }
                    ) {
                        is PlaintextCodecResult.Failure -> {
                            returnKeyBytes.fill(0)
                            return@withContext MessageRequestResult.PersistenceFailure
                        }

                        is PlaintextCodecResult.Success -> {
                            messages += result.value
                        }
                    }
                }
                val receiptCandidates = mutableListOf<DeliveryReceiptOutboxCandidate>()
                for (request in requests) {
                    val candidate = createReceiptCandidate(request.messageId, nowMillis)
                    if (candidate == null) {
                        returnKeyBytes.fill(0)
                        return@withContext MessageRequestResult.PersistenceFailure
                    }
                    receiptCandidates += candidate
                }
                val contact =
                    Contact(
                        id = contactId,
                        mailboxId = senderMailboxId,
                        displayName = acceptedDisplayName,
                        createdAtMillis = existingContact?.createdAtMillis ?: nowMillis,
                        trustState = ContactTrustState.TOFU,
                    )
                val result =
                    try {
                        database.messageRequestStore.accept(
                            MessageRequestAcceptCommit(
                                senderMailboxId = senderMailboxId,
                                contact = contact,
                                contactKeys =
                                    ContactKeyStorage(
                                        contactId = contactId.value,
                                        identityKey = pending.verifiedIdentityKey,
                                        deliveryKey = ImmutableBytes(returnKeyBytes),
                                        safetyNumberHash = null,
                                        trustState = ContactTrustState.TOFU,
                                        acceptedDeliveryKeyGeneration = returnKey.second,
                                    ),
                                conversationId = conversationId,
                                messages = messages,
                                receiptCandidates = receiptCandidates,
                                nowMillis = nowMillis,
                            ),
                        )
                    } finally {
                        returnKeyBytes.fill(0)
                    }
                when (result) {
                    is MessageRequestStoreResult.Accepted -> {
                        if (messages.any { it.attachments.isNotEmpty() }) {
                            attachmentDownloadWorkScheduler.scheduleNow()
                        }
                        quarantineReplayer.replayForMailbox(mailboxId)
                        outboundDrainCoordinator.drainDue()
                        MessageRequestResult.Accepted(result.contactId)
                    }

                    MessageRequestStoreResult.ChangedIdentity -> {
                        MessageRequestResult.IdentityChanged
                    }

                    MessageRequestStoreResult.ConflictingDeliveryKey -> {
                        MessageRequestResult.ConflictingDeliveryKey
                    }

                    MessageRequestStoreResult.MissingDeliveryKey -> {
                        MessageRequestResult.RequiresInvite
                    }

                    MessageRequestStoreResult.Blocked,
                    MessageRequestStoreResult.PersistenceFailure,
                    -> {
                        MessageRequestResult.PersistenceFailure
                    }

                    MessageRequestStoreResult.NotFound -> {
                        MessageRequestResult.NotFound
                    }

                    MessageRequestStoreResult.Deleted -> {
                        MessageRequestResult.PersistenceFailure
                    }
                }
            }

        override suspend fun decline(senderMailboxId: MailboxId): MessageRequestResult =
            withContext(dispatchers.io) {
                val database = openDatabase()
                when (val result = database.messageRequestStore.decline(senderMailboxId.value)) {
                    MessageRequestStoreResult.Deleted -> MessageRequestResult.Declined
                    MessageRequestStoreResult.NotFound -> MessageRequestResult.NotFound
                    else -> MessageRequestResult.PersistenceFailure
                }
            }

        override suspend fun declineAll(): MessageRequestResult =
            withContext(dispatchers.io) {
                val database = openDatabase()
                when (database.messageRequestStore.declineAll()) {
                    MessageRequestStoreResult.Deleted -> MessageRequestResult.Declined
                    MessageRequestStoreResult.NotFound -> MessageRequestResult.NotFound
                    else -> MessageRequestResult.PersistenceFailure
                }
            }

        override suspend fun block(senderMailboxId: MailboxId): MessageRequestResult =
            withContext(dispatchers.io) {
                val database = openDatabase()
                val existing = database.contactStore.getSecurityByMailboxId(senderMailboxId.value)
                val nowMillis = clock.nowMillis()
                val contactId = existing?.contactId ?: contactIdentifiers.newContactId()
                val existingContact = existing?.let { database.contactStore.getContact(it.contactId) }
                val contact =
                    Contact(
                        id = contactId,
                        mailboxId = senderMailboxId,
                        displayName =
                            existingContact?.displayName
                                ?: database.messageRequestStore
                                    .requestsForMailbox(senderMailboxId.value)
                                    .asReversed()
                                    .firstNotNullOfOrNull { it.displayName }
                                ?: senderMailboxId.value,
                        createdAtMillis = existingContact?.createdAtMillis ?: nowMillis,
                        trustState = existing?.trustState ?: ContactTrustState.PENDING_TOFU,
                        blocked = true,
                    )
                when (
                    database.messageRequestStore.block(
                        contact = contact,
                        keys =
                            ContactKeyStorage(
                                contactId = contactId.value,
                                identityKey = existing?.identityKey,
                                deliveryKey = existing?.deliveryKey,
                                safetyNumberHash = null,
                                pendingIdentityKey = existing?.pendingIdentityKey,
                                trustState = contact.trustState,
                                acceptedDeliveryKeyGeneration = existing?.acceptedDeliveryKeyGeneration ?: 0,
                            ),
                        nowMillis = nowMillis,
                    )
                ) {
                    MessageRequestStoreResult.Deleted -> MessageRequestResult.Blocked
                    MessageRequestStoreResult.NotFound -> MessageRequestResult.NotFound
                    else -> MessageRequestResult.PersistenceFailure
                }
            }

        private fun selectDeliveryKey(requests: List<MessageRequestStorage>): DeliveryKeySelection {
            val candidates =
                requests.mapNotNull { request ->
                    val encoded = request.deliveryKey ?: return@mapNotNull null
                    val generation = request.deliveryKeyGeneration ?: return@mapNotNull null
                    encoded.copyBytes() to generation
                }
            return try {
                val generation =
                    candidates.maxOfOrNull(Pair<ByteArray, Long>::second)
                        ?: return DeliveryKeySelection.Missing
                val latest = candidates.filter { it.second == generation }
                val key = latest.first().first
                if (latest.any { !key.contentEquals(it.first) }) {
                    DeliveryKeySelection.Conflict
                } else {
                    DeliveryKeySelection.Selected(key.copyOf() to generation)
                }
            } finally {
                candidates.forEach { it.first.fill(0) }
            }
        }

        private fun sanitizeDisplayName(value: String?): String? =
            value
                ?.filterNot(Char::isISOControl)
                ?.trim()
                ?.take(MAX_DISPLAY_NAME_LENGTH)
                ?.takeIf(String::isNotBlank)

        private sealed interface DeliveryKeySelection {
            data object Missing : DeliveryKeySelection

            data object Conflict : DeliveryKeySelection

            data class Selected(
                val value: Pair<ByteArray, Long>,
            ) : DeliveryKeySelection
        }

        private suspend fun createReceiptCandidate(
            messageId: String,
            nowMillis: Long,
        ): DeliveryReceiptOutboxCandidate? {
            val controlId = idGenerator.newMessageId()
            val encoded =
                when (
                    val result =
                        plaintextCodec.encodeControl(
                            control = PlaintextControl.DeliveryReceipt(listOf(MessageId(messageId))),
                            messageId = controlId,
                            sentAtMillis = nowMillis,
                        )
                ) {
                    is PlaintextCodecResult.Success -> result.value
                    is PlaintextCodecResult.Failure -> return null
                }
            return try {
                DeliveryReceiptOutboxCandidate(
                    controlId = controlId.value,
                    payloadBlob = ImmutableBytes(encoded),
                    nextAttemptAtMillis = nowMillis + RECEIPT_DEBOUNCE_MILLIS,
                    expiresAtMillis = nowMillis + CONTROL_EXPIRY_MILLIS,
                )
            } finally {
                encoded.fill(0)
            }
        }

        private suspend fun openDatabase(): ValenceDatabase =
            when (val result = databaseProvider.open()) {
                is DatabaseOpenResult.Opened -> result.database
                is DatabaseOpenResult.OpenFailed -> throw result.cause
                DatabaseOpenResult.PassphraseUnavailable -> error("Database passphrase unavailable")
            }

        private companion object {
            val RECEIPT_DEBOUNCE_MILLIS = TimeUnit.MILLISECONDS.toMillis(250)
            val CONTROL_EXPIRY_MILLIS = TimeUnit.DAYS.toMillis(30)
        }
    }
