package com.lnight.valence.core.data

import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.InboundDispositionResult
import com.lnight.valence.core.database.LocalInboundStore
import com.lnight.valence.core.database.QuarantineResult
import com.lnight.valence.core.database.QuarantinedInboundStorage

internal object NoOpInboundStore : LocalInboundStore {
    override suspend fun confirmedCursor(): Long = 0

    override suspend fun isSettled(serverSeq: Long): Boolean = false

    override suspend fun recordRejected(
        serverSeq: Long,
        createdAtMillis: Long,
    ): InboundDispositionResult = InboundDispositionResult.Settled(0)

    override suspend fun recordDisposition(
        serverSeq: Long,
        disposition: InboundDisposition,
        createdAtMillis: Long,
    ): InboundDispositionResult = InboundDispositionResult.Settled(0)

    override suspend fun quarantine(
        item: QuarantinedInboundStorage,
        createdAtMillis: Long,
    ): QuarantineResult = QuarantineResult.Stored(0)

    override suspend fun quarantinedForMailbox(mailboxId: String): List<QuarantinedInboundStorage> = emptyList()

    override suspend fun pruneExpiredQuarantine(nowMillis: Long): Int = 0
}
