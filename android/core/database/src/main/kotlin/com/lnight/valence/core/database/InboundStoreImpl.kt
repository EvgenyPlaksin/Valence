package com.lnight.valence.core.database

import androidx.room.withTransaction
import com.lnight.valence.core.model.ContactId
import kotlinx.coroutines.flow.Flow

internal class InboundStoreImpl(
    private val database: RoomValenceDatabase,
) : LocalInboundStore {
    override fun observeUnknownSenderCount(): Flow<Int> =
        database.inboundDao().observeQuarantineCount(QuarantineReason.UnknownSender.storageValue)

    override suspend fun confirmedCursor(): Long = database.syncCursorDao().getLastConfirmedSeq() ?: 0

    override suspend fun isSettled(serverSeq: Long): Boolean =
        serverSeq <= confirmedCursor() ||
            database.inboundDao().getDisposition(serverSeq) != null ||
            database.messageDao().getMessageByServerSeq(serverSeq) != null

    override suspend fun recordRejected(
        serverSeq: Long,
        createdAtMillis: Long,
    ): InboundDispositionResult = recordDisposition(serverSeq, InboundDisposition.Rejected, createdAtMillis)

    override suspend fun recordDisposition(
        serverSeq: Long,
        disposition: InboundDisposition,
        createdAtMillis: Long,
    ): InboundDispositionResult =
        database.withTransaction {
            val cursor = database.syncCursorDao().getLastConfirmedSeq() ?: 0
            if (serverSeq <= cursor || database.inboundDao().getDisposition(serverSeq) != null) {
                return@withTransaction InboundDispositionResult.AlreadySettled(cursor)
            }
            val inserted =
                database.inboundDao().insertDisposition(
                    InboundDispositionEntity(
                        serverSeq = serverSeq,
                        disposition = disposition.storageValue,
                        createdAtMillis = createdAtMillis,
                    ),
                )
            if (inserted == -1L) {
                InboundDispositionResult.AlreadySettled(cursor)
            } else {
                InboundDispositionResult.Settled(advanceCursor(cursor))
            }
        }

    override suspend fun recordBlockedDisposition(
        contactId: ContactId,
        serverSeq: Long,
        createdAtMillis: Long,
        quarantinedServerSeq: Long?,
    ): InboundDispositionResult =
        database.withTransaction {
            val contact = database.contactDao().getContact(contactId.value)
            if (contact?.blocked != 1) return@withTransaction InboundDispositionResult.NotBlocked
            val cursor = database.syncCursorDao().getLastConfirmedSeq() ?: 0
            val inboundDao = database.inboundDao()
            val replayingQuarantined =
                quarantinedServerSeq == serverSeq && inboundDao.getQuarantine(serverSeq) != null
            if (serverSeq <= cursor) {
                if (replayingQuarantined) inboundDao.deleteQuarantine(serverSeq)
                return@withTransaction InboundDispositionResult.AlreadySettled(cursor)
            }
            if (inboundDao.getDisposition(serverSeq) != null && !replayingQuarantined) {
                return@withTransaction InboundDispositionResult.AlreadySettled(cursor)
            }
            if (replayingQuarantined) inboundDao.deleteDisposition(serverSeq)
            val inserted =
                inboundDao.insertDisposition(
                    InboundDispositionEntity(
                        serverSeq = serverSeq,
                        disposition = InboundDisposition.Blocked.storageValue,
                        createdAtMillis = createdAtMillis,
                    ),
                )
            if (inserted == -1L) {
                InboundDispositionResult.AlreadySettled(cursor)
            } else {
                if (replayingQuarantined) inboundDao.deleteQuarantine(serverSeq)
                InboundDispositionResult.Settled(advanceCursor(cursor))
            }
        }

    override suspend fun quarantine(
        item: QuarantinedInboundStorage,
        createdAtMillis: Long,
    ): QuarantineResult =
        database.withTransaction {
            val cursor = database.syncCursorDao().getLastConfirmedSeq() ?: 0
            if (
                item.serverSeq <= cursor ||
                database.inboundDao().getDisposition(item.serverSeq) != null ||
                database.inboundDao().getQuarantine(item.serverSeq) != null
            ) {
                return@withTransaction QuarantineResult.AlreadySettled(cursor)
            }
            if (
                item.envelope.copyBytes().size > MAX_ENVELOPE_BYTES ||
                item.expiresAtMillis <= createdAtMillis ||
                item.expiresAtMillis > createdAtMillis + QUARANTINE_RETENTION_MILLIS
            ) {
                return@withTransaction QuarantineResult.CapacityExceeded
            }
            database.inboundDao().pruneExpiredQuarantine(createdAtMillis)
            if (
                database.inboundDao().quarantineCount() >= MAX_QUARANTINED_TOTAL ||
                database.inboundDao().quarantineCount(item.senderMailboxId) >=
                MAX_QUARANTINED_PER_SENDER
            ) {
                return@withTransaction QuarantineResult.CapacityExceeded
            }
            val inserted =
                database.inboundDao().insertQuarantine(
                    QuarantinedInboundEntity(
                        serverSeq = item.serverSeq,
                        senderMailboxId = item.senderMailboxId,
                        serverTsMillis = item.serverTsMillis,
                        envelope = item.envelope.copyBytes(),
                        reason = item.reason.storageValue,
                        expiresAtMillis = item.expiresAtMillis,
                    ),
                )
            if (inserted == -1L) {
                QuarantineResult.AlreadySettled(cursor)
            } else {
                database.inboundDao().insertDisposition(
                    InboundDispositionEntity(
                        serverSeq = item.serverSeq,
                        disposition = InboundDisposition.Quarantined.storageValue,
                        createdAtMillis = createdAtMillis,
                    ),
                )
                QuarantineResult.Stored(advanceCursor(cursor))
            }
        }

    override suspend fun quarantinedForMailbox(mailboxId: String): List<QuarantinedInboundStorage> =
        database.inboundDao().getQuarantineForMailbox(mailboxId).map { entity ->
            QuarantinedInboundStorage(
                serverSeq = entity.serverSeq,
                senderMailboxId = entity.senderMailboxId,
                serverTsMillis = entity.serverTsMillis,
                envelope = ImmutableBytes(entity.envelope),
                reason = QuarantineReason.entries[entity.reason],
                expiresAtMillis = entity.expiresAtMillis,
            )
        }

    override suspend fun pruneExpiredQuarantine(nowMillis: Long): Int =
        database.withTransaction {
            database.inboundDao().pruneExpiredQuarantine(nowMillis)
        }

    @Suppress("CyclomaticComplexMethod", "LongMethod", "ComplexCondition")
    override suspend fun commitPendingSenderInbound(commit: PendingSenderInboundCommit): PendingSenderInboundResult =
        database.withTransaction {
            val inboundDao = database.inboundDao()
            val requestDao = database.messageRequestDao()
            val sessionDao = database.pendingSenderSessionDao()
            val cursor = database.syncCursorDao().getLastConfirmedSeq() ?: 0
            if (
                commit.serverSeq <= cursor ||
                inboundDao.getDisposition(commit.serverSeq) != null ||
                database.messageDao().getMessageByServerSeq(commit.serverSeq) != null
            ) {
                return@withTransaction PendingSenderInboundResult.AlreadySettled(cursor)
            }
            val storedSession = sessionDao.get(commit.senderMailboxId)
            val expectedRevision = commit.session.expectedSessionRevision
            if (
                (expectedRevision == null && storedSession != null) ||
                (expectedRevision != null && storedSession?.sessionRevision != expectedRevision) ||
                (
                    storedSession != null &&
                        !storedSession.verifiedIdentityKey.contentEquals(
                            commit.session.verifiedIdentityKey.copyBytes(),
                        )
                )
            ) {
                return@withTransaction PendingSenderInboundResult.SessionConflict
            }
            val contact = database.contactDao().getContactByMailboxId(commit.senderMailboxId)
            if (contact?.blocked == 1) {
                return@withTransaction PendingSenderInboundResult.Blocked
            }
            if (
                contact != null &&
                database.sessionDao().getSession(contact.contactId) != null
            ) {
                return@withTransaction PendingSenderInboundResult.SessionConflict
            }
            if (
                commit.consumedOneTimePreKeyId?.let { database.keyDao().getOneTimePreKey(it) == null } == true ||
                commit.consumedOneTimeKyberPreKeyId?.let {
                    database.keyDao().getOneTimeKyberPreKey(it) == null
                } == true
            ) {
                return@withTransaction PendingSenderInboundResult.MissingConsumedPreKey
            }
            val request = commit.request
            if (request != null) {
                database.messageRequestDao().pruneExpired(commit.committedAtMillis)
                sessionDao.pruneExpired(commit.committedAtMillis)
                if (
                    request.serverSeq != commit.serverSeq ||
                    request.senderMailboxId != commit.senderMailboxId ||
                    request.expiresAtMillis <= commit.committedAtMillis ||
                    request.expiresAtMillis >
                    commit.committedAtMillis + MESSAGE_REQUEST_RETENTION_MILLIS ||
                    request.envelope.copyBytes().size > MAX_ENVELOPE_BYTES ||
                    request.plaintextPayload.copyBytes().size > MAX_ENVELOPE_BYTES ||
                    requestDao.countAll() >= MAX_MESSAGE_REQUESTS ||
                    requestDao.countForMailbox(commit.senderMailboxId) >= MAX_MESSAGE_REQUESTS_PER_SENDER
                ) {
                    return@withTransaction PendingSenderInboundResult.CapacityExceeded
                }
            }
            sessionDao.put(
                PendingSenderSessionEntity(
                    senderMailboxId = commit.senderMailboxId,
                    verifiedIdentityKey = commit.session.verifiedIdentityKey.copyBytes(),
                    recordBlob = commit.session.recordBlob.copyBytes(),
                    recordIv = commit.session.recordIv.copyBytes(),
                    recordVersion = commit.session.recordVersion,
                    sessionRevision = (storedSession?.sessionRevision ?: -1L) + 1,
                    updatedAtMillis = commit.session.updatedAtMillis,
                    expiresAtMillis = commit.session.expiresAtMillis,
                ),
            )
            commit.consumedOneTimePreKeyId?.let { id ->
                check(database.keyDao().deleteOneTimePreKey(id) == 1) { "Consumed EC prekey is missing" }
            }
            commit.consumedOneTimeKyberPreKeyId?.let { id ->
                check(database.keyDao().deleteOneTimeKyberPreKey(id) == 1) {
                    "Consumed one-time Kyber prekey is missing"
                }
            }
            if (request != null) {
                check(requestDao.insert(request.toEntity()) != -1L) { "Message request insertion failed" }
            }
            check(
                inboundDao.insertDisposition(
                    InboundDispositionEntity(
                        serverSeq = commit.serverSeq,
                        disposition = commit.disposition.storageValue,
                        createdAtMillis = commit.committedAtMillis,
                    ),
                ) != -1L,
            ) { "Inbound sequence disposition already exists" }
            commit.quarantinedServerSeq?.let { inboundDao.deleteQuarantine(it) }
            PendingSenderInboundResult.Committed(advanceCursor(cursor))
        }

    private suspend fun advanceCursor(current: Long): Long {
        var cursor = current
        while (database.inboundDao().getDisposition(cursor + 1) != null) {
            cursor += 1
        }

        if (cursor > current) {
            database.syncCursorDao().setLastConfirmedSeq(SyncCursorEntity(lastConfirmedSeq = cursor))
            database.inboundDao().deleteDispositionsThrough(cursor)
        }
        return cursor
    }

    private fun MessageRequestStorage.toEntity(): MessageRequestEntity =
        MessageRequestEntity(
            requestId = requestId,
            senderMailboxId = senderMailboxId,
            serverSeq = serverSeq,
            serverTsMillis = serverTsMillis,
            envelope = envelope.copyBytes(),
            plaintextPayload = plaintextPayload.copyBytes(),
            messageId = messageId,
            kind = kind,
            sentAtMillis = sentAtMillis,
            replyToId = replyToId,
            body = body,
            displayName = displayName,
            deliveryKey = deliveryKey?.copyBytes(),
            deliveryKeyGeneration = deliveryKeyGeneration,
            receivedAtMillis = receivedAtMillis,
            expiresAtMillis = expiresAtMillis,
        )

    private companion object {
        const val MAX_ENVELOPE_BYTES = 65_536
        const val MAX_QUARANTINED_TOTAL = 200
        const val MAX_QUARANTINED_PER_SENDER = 100
        const val QUARANTINE_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val MAX_MESSAGE_REQUESTS = 200
        const val MAX_MESSAGE_REQUESTS_PER_SENDER = 100
        const val MESSAGE_REQUEST_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
