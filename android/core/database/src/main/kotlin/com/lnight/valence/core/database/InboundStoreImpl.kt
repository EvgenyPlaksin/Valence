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

    private companion object {
        const val MAX_ENVELOPE_BYTES = 65_536
        const val MAX_QUARANTINED_TOTAL = 200
        const val MAX_QUARANTINED_PER_SENDER = 100
        const val QUARANTINE_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
