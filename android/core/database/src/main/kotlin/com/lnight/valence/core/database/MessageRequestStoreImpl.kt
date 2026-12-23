package com.lnight.valence.core.database

import androidx.room.withTransaction
import com.lnight.valence.core.common.Clock
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.Conversation
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageDirection
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.MessageRequestPreview
import com.lnight.valence.core.model.MessageRequestSummary
import com.lnight.valence.core.model.MessageStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.security.MessageDigest

internal class MessageRequestStoreImpl(
    private val database: RoomValenceDatabase,
    private val contactMapper: ContactEntityMapper,
    private val conversationMapper: ConversationEntityMapper,
    private val messageMapper: MessageEntityMapper,
    private val attachmentStore: LocalAttachmentStore,
    private val clock: Clock,
) : LocalMessageRequestStore {
    override fun observeRequests(): Flow<List<MessageRequestSummary>> =
        combine(
            database.messageRequestDao().observeAll(),
            database.inboundDao().observeQuarantineRequests(QuarantineReason.UnknownSender.storageValue),
        ) { staged, quarantined ->
            val stagedBySender = staged.groupBy(MessageRequestEntity::senderMailboxId)
            val quarantinedBySender = quarantined.groupBy(QuarantinedInboundEntity::senderMailboxId)
            (stagedBySender.keys + quarantinedBySender.keys)
                .distinct()
                .map { senderMailboxId ->
                    val stagedForSender = stagedBySender[senderMailboxId].orEmpty()
                    val quarantinedForSender = quarantinedBySender[senderMailboxId].orEmpty()
                    val messages =
                        stagedForSender
                            .sortedBy(MessageRequestEntity::receivedAtMillis)
                            .map { request ->
                                MessageRequestPreview(
                                    messageId = request.messageId,
                                    body = request.body,
                                    kind = MessageKind.entries.getOrNull(request.kind) ?: MessageKind.Text,
                                    sentAtMillis = request.sentAtMillis,
                                    receivedAtMillis = request.receivedAtMillis,
                                )
                            }
                    val latest = stagedForSender.maxByOrNull(MessageRequestEntity::receivedAtMillis)
                    MessageRequestSummary(
                        senderMailboxId =
                            com.lnight.valence.core.model
                                .MailboxId(senderMailboxId),
                        displayName = latest?.displayName,
                        preview = messages.lastOrNull()?.body,
                        receivedAtMillis =
                            maxOf(
                                latest?.receivedAtMillis ?: 0L,
                                quarantinedForSender.maxOfOrNull(QuarantinedInboundEntity::serverTsMillis) ?: 0L,
                            ),
                        messageCount = stagedForSender.size + quarantinedForSender.size,
                        requiresInvite =
                            stagedForSender.none { it.deliveryKey != null && it.deliveryKeyGeneration != null },
                        messages = messages,
                    )
                }.sortedByDescending(MessageRequestSummary::receivedAtMillis)
        }

    override suspend fun pendingSessions(): List<PendingSenderSessionStorage> =
        database.withTransaction {
            val sessionDao = database.pendingSenderSessionDao()
            sessionDao.pruneExpired(clock.nowMillis())
            sessionDao.getAll().map { it.toStorage() }
        }

    override suspend fun requestsForMailbox(mailboxId: String): List<MessageRequestStorage> =
        database.messageRequestDao().getForMailbox(mailboxId).map { it.toStorage() }

    override suspend fun pendingSession(mailboxId: String): PendingSenderSessionStorage? =
        database.withTransaction {
            val sessionDao = database.pendingSenderSessionDao()
            sessionDao.pruneExpired(clock.nowMillis())
            sessionDao.get(mailboxId)?.toStorage()
        }

    @Suppress("CyclomaticComplexMethod", "LongMethod", "ComplexCondition")
    override suspend fun accept(commit: MessageRequestAcceptCommit): MessageRequestStoreResult =
        database.withTransaction {
            val mailboxId = commit.senderMailboxId.value
            val requests = database.messageRequestDao().getForMailbox(mailboxId)
            if (requests.isEmpty()) {
                return@withTransaction if (database.inboundDao().quarantineCountForMailbox(mailboxId) > 0) {
                    MessageRequestStoreResult.MissingDeliveryKey
                } else {
                    MessageRequestStoreResult.NotFound
                }
            }
            if (
                commit.messages.map { it.id.value }.toSet() != requests.map(MessageRequestEntity::messageId).toSet() ||
                commit.messages.size != requests.size ||
                commit.receiptCandidates.size != commit.messages.size ||
                commit.contact.mailboxId.value != mailboxId ||
                commit.contactKeys.contactId != commit.contact.id.value
            ) {
                return@withTransaction MessageRequestStoreResult.PersistenceFailure
            }
            if (
                commit.messages.any {
                    it.direction != MessageDirection.Inbound || it.status != MessageStatus.Delivered
                }
            ) {
                return@withTransaction MessageRequestStoreResult.PersistenceFailure
            }
            val pending =
                database.pendingSenderSessionDao().get(mailboxId)
                    ?: return@withTransaction MessageRequestStoreResult.PersistenceFailure
            val contactDao = database.contactDao()
            val existing = contactDao.getContactByMailboxId(mailboxId)
            if (existing?.blocked == 1) return@withTransaction MessageRequestStoreResult.Blocked
            if (existing?.trustState == contactMapper.toStorageValue(ContactTrustState.CHANGED)) {
                return@withTransaction MessageRequestStoreResult.ChangedIdentity
            }
            val identityKey = pending.verifiedIdentityKey
            val pinnedIdentity = existing?.identityKey
            if (pinnedIdentity != null && !MessageDigest.isEqual(pinnedIdentity, identityKey)) {
                return@withTransaction MessageRequestStoreResult.ChangedIdentity
            }
            val returnKey =
                when (val selected = selectDeliveryKey(requests)) {
                    DeliveryKeySelection.Missing -> {
                        return@withTransaction MessageRequestStoreResult.MissingDeliveryKey
                    }

                    DeliveryKeySelection.Conflict -> {
                        return@withTransaction MessageRequestStoreResult.ConflictingDeliveryKey
                    }

                    is DeliveryKeySelection.Selected -> {
                        selected
                    }
                }
            val suppliedDeliveryKey =
                commit.contactKeys.deliveryKey?.copyBytes()
                    ?: return@withTransaction MessageRequestStoreResult.MissingDeliveryKey
            if (!MessageDigest.isEqual(suppliedDeliveryKey, returnKey.bytes)) {
                return@withTransaction MessageRequestStoreResult.ConflictingDeliveryKey
            }
            val updateDeliveryKey =
                when {
                    existing == null -> {
                        true
                    }

                    existing.acceptedDeliveryKeyGeneration > returnKey.generation -> {
                        if (existing.deliveryKey == null) {
                            return@withTransaction MessageRequestStoreResult.MissingDeliveryKey
                        }
                        false
                    }

                    existing.acceptedDeliveryKeyGeneration == returnKey.generation -> {
                        val existingKey =
                            existing.deliveryKey
                                ?: return@withTransaction MessageRequestStoreResult.MissingDeliveryKey
                        if (!MessageDigest.isEqual(existingKey, returnKey.bytes)) {
                            return@withTransaction MessageRequestStoreResult.ConflictingDeliveryKey
                        }
                        false
                    }

                    else -> {
                        true
                    }
                }
            if (existing != null && pinnedIdentity == null &&
                existing.trustState != contactMapper.toStorageValue(ContactTrustState.PENDING_TOFU)
            ) {
                return@withTransaction MessageRequestStoreResult.ChangedIdentity
            }
            if (existing != null && database.sessionDao().getSession(existing.contactId) != null) {
                return@withTransaction MessageRequestStoreResult.PersistenceFailure
            }
            val contact =
                if (existing == null) {
                    val entity =
                        contactMapper.toEntity(
                            commit.contact.copy(
                                displayName = commit.contact.displayName.ifBlank { mailboxId },
                                trustState = ContactTrustState.TOFU,
                                blocked = false,
                            ),
                            commit.contactKeys.copy(
                                identityKey = ImmutableBytes(identityKey),
                                deliveryKey = ImmutableBytes(returnKey.bytes),
                                trustState = ContactTrustState.TOFU,
                                acceptedDeliveryKeyGeneration = returnKey.generation,
                            ),
                        )
                    check(contactDao.insertContactIfAbsent(entity) != -1L) { "Accepted contact insertion failed" }
                    entity
                } else {
                    existing
                }
            if (existing != null && pinnedIdentity == null) {
                check(
                    contactDao.pinFirstIdentity(
                        contactId = existing.contactId,
                        identityKey = identityKey,
                        trustState = contactMapper.toStorageValue(ContactTrustState.TOFU),
                        pendingState = contactMapper.toStorageValue(ContactTrustState.PENDING_TOFU),
                    ) == 1,
                ) { "Accepted contact identity pin failed" }
            }
            if (existing != null && updateDeliveryKey) {
                check(
                    contactDao.updateAcceptedDeliveryKey(
                        contactId = existing.contactId,
                        deliveryKey = returnKey.bytes,
                        expectedGeneration = existing.acceptedDeliveryKeyGeneration,
                        generation = returnKey.generation,
                    ) == 1,
                ) { "Accepted contact delivery key update failed" }
            }
            check(
                database.sessionDao().getSession(contact.contactId) == null,
            ) { "Accepted contact session already exists" }
            database.sessionDao().insertSessionNew(
                pending.toContactSession(contact.contactId),
            )
            database.pendingSenderSessionDao().delete(mailboxId)
            val conversationDao = database.conversationDao()
            val conversation =
                conversationDao.getConversationByContactId(contact.contactId)
                    ?: run {
                        val newConversation =
                            Conversation(
                                id = commit.conversationId,
                                contactId =
                                    com.lnight.valence.core.model
                                        .ContactId(contact.contactId),
                                lastMessageId = null,
                                lastMessageAtMillis = null,
                                unreadCount = 0,
                                pinned = false,
                                mutedUntilMillis = null,
                            )
                        conversationDao.insertConversationNew(conversationMapper.toEntity(newConversation))
                        conversationDao.getConversationByContactId(contact.contactId)
                    }
            val localConversation = checkNotNull(conversation) { "Accepted conversation creation failed" }
            val orderedMessages = commit.messages.sortedWith(compareBy(Message::sentAtMillis, { it.id.value }))
            for (message in orderedMessages) {
                val localMessage =
                    message.copy(
                        conversationId =
                            com.lnight.valence.core.model
                                .ConversationId(localConversation.conversationId),
                    )
                check(database.messageDao().insertMessage(messageMapper.toEntity(localMessage)) != -1L) {
                    "Accepted message insertion failed"
                }
                attachmentStore.insertForMessage(
                    localMessage.id,
                    localMessage.attachments,
                    AttachmentTransferState.PENDING_DOWNLOAD,
                    localMessage.localAttachments,
                )
                check(
                    conversationDao.updateSummary(
                        conversationId = localConversation.conversationId,
                        lastMessageId = localMessage.id.value,
                        lastMessageAtMillis = localMessage.sentAtMillis,
                        unreadDelta = 1,
                    ) == 1,
                ) { "Accepted conversation summary update failed" }
            }
            val controlDao = database.controlOutboxDao()
            var generation =
                maxOf(
                    (database.syncCursorDao().getLastConfirmedSeq() ?: 0) + 1,
                    controlDao.getMaxGeneration(contact.contactId, DELIVERY_RECEIPT_CONTROL_KIND) + 1,
                )
            commit.receiptCandidates.forEach { candidate ->
                controlDao.debouncePendingDeliveryReceipts(
                    contactId = contact.contactId,
                    nextAttemptAtMillis = candidate.nextAttemptAtMillis,
                )
                check(
                    controlDao.insert(
                        ControlOutboxEntity(
                            controlId = candidate.controlId,
                            contactId = contact.contactId,
                            controlKind = DELIVERY_RECEIPT_CONTROL_KIND,
                            generation = generation++,
                            payloadBlob = candidate.payloadBlob.copyBytes(),
                            envelopeBlob = null,
                            state = ControlOutboxState.READY.storageValue,
                            attemptCount = 0,
                            nextAttemptAtMillis = candidate.nextAttemptAtMillis,
                            expiresAtMillis = candidate.expiresAtMillis,
                            lastErrorCode = null,
                        ),
                    ) != -1L,
                ) { "Accepted message receipt enqueue failed" }
            }
            database.messageRequestDao().deleteForMailbox(mailboxId)
            MessageRequestStoreResult.Accepted(
                com.lnight.valence.core.model
                    .ContactId(contact.contactId),
            )
        }

    override suspend fun decline(mailboxId: String): MessageRequestStoreResult =
        database.withTransaction {
            val deleted = database.messageRequestDao().deleteForMailbox(mailboxId)
            val quarantined = database.inboundDao().deleteQuarantineForMailbox(mailboxId)
            if (deleted + quarantined > 0) MessageRequestStoreResult.Deleted else MessageRequestStoreResult.NotFound
        }

    override suspend fun declineAll(): MessageRequestStoreResult =
        database.withTransaction {
            val deleted = database.messageRequestDao().deleteAll()
            val quarantined =
                database.inboundDao().deleteQuarantineForReason(QuarantineReason.UnknownSender.storageValue)
            if (deleted + quarantined > 0) MessageRequestStoreResult.Deleted else MessageRequestStoreResult.NotFound
        }

    override suspend fun block(
        contact: Contact,
        keys: ContactKeyStorage,
        nowMillis: Long,
    ): MessageRequestStoreResult =
        database.withTransaction {
            val mailboxId = contact.mailboxId.value
            val contactDao = database.contactDao()
            val existing = contactDao.getContactByMailboxId(mailboxId)
            if (existing == null) {
                contactDao.insertContact(
                    contactMapper.toEntity(
                        contact.copy(displayName = contact.displayName.ifBlank { mailboxId }, blocked = true),
                        keys.copy(
                            contactId = contact.id.value,
                            identityKey = null,
                            deliveryKey = null,
                            trustState = ContactTrustState.PENDING_TOFU,
                            acceptedDeliveryKeyGeneration = 0,
                        ),
                    ),
                )
            } else {
                contactDao.setBlocked(existing.contactId, true)
                database.outboxDao().failAndDeleteForContact(existing.contactId)
                database.controlOutboxDao().deleteForContact(existing.contactId)
            }
            database.messageRequestDao().deleteForMailbox(mailboxId)
            database.inboundDao().deleteQuarantineForMailbox(mailboxId)
            database.pendingSenderSessionDao().delete(mailboxId)
            database.pendingSenderSessionDao().pruneExpired(nowMillis)
            MessageRequestStoreResult.Deleted
        }

    override suspend fun pruneExpired(nowMillis: Long): Int =
        database.withTransaction {
            val requests = database.messageRequestDao().pruneExpired(nowMillis)
            val sessions = database.pendingSenderSessionDao().pruneExpired(nowMillis)
            requests + sessions
        }

    private fun selectDeliveryKey(requests: List<MessageRequestEntity>): DeliveryKeySelection {
        val candidates =
            requests.mapNotNull { request ->
                val key = request.deliveryKey ?: return@mapNotNull null
                val generation = request.deliveryKeyGeneration ?: return@mapNotNull null
                key to generation
            }
        return when {
            candidates.isEmpty() -> {
                DeliveryKeySelection.Missing
            }

            else -> {
                val generation = candidates.maxOf(Pair<ByteArray, Long>::second)
                val latest = candidates.filter { it.second == generation }
                val key = latest.first().first
                if (latest.any { !MessageDigest.isEqual(it.first, key) }) {
                    DeliveryKeySelection.Conflict
                } else {
                    DeliveryKeySelection.Selected(key, generation)
                }
            }
        }
    }

    private fun MessageRequestEntity.toStorage(): MessageRequestStorage =
        MessageRequestStorage(
            requestId = requestId,
            senderMailboxId = senderMailboxId,
            serverSeq = serverSeq,
            serverTsMillis = serverTsMillis,
            envelope = ImmutableBytes(envelope),
            plaintextPayload = ImmutableBytes(plaintextPayload),
            messageId = messageId,
            kind = kind,
            sentAtMillis = sentAtMillis,
            replyToId = replyToId,
            body = body,
            displayName = displayName,
            deliveryKey = deliveryKey?.let(::ImmutableBytes),
            deliveryKeyGeneration = deliveryKeyGeneration,
            receivedAtMillis = receivedAtMillis,
            expiresAtMillis = expiresAtMillis,
        )

    private fun PendingSenderSessionEntity.toStorage(): PendingSenderSessionStorage =
        PendingSenderSessionStorage(
            senderMailboxId = senderMailboxId,
            verifiedIdentityKey = ImmutableBytes(verifiedIdentityKey),
            recordBlob = ImmutableBytes(recordBlob),
            recordIv = ImmutableBytes(recordIv),
            recordVersion = recordVersion,
            expectedSessionRevision = sessionRevision,
            updatedAtMillis = updatedAtMillis,
            expiresAtMillis = expiresAtMillis,
        )

    private fun PendingSenderSessionEntity.toContactSession(contactId: String): SignalSessionEntity =
        SignalSessionEntity(
            contactId = contactId,
            recordBlob = recordBlob,
            recordIv = recordIv,
            recordVersion = recordVersion,
            updatedAtMillis = updatedAtMillis,
            sessionRevision = sessionRevision,
        )

    private sealed interface DeliveryKeySelection {
        data object Missing : DeliveryKeySelection

        data object Conflict : DeliveryKeySelection

        data class Selected(
            val bytes: ByteArray,
            val generation: Long,
        ) : DeliveryKeySelection
    }
}
