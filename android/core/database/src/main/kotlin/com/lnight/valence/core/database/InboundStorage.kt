package com.lnight.valence.core.database

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.PlaintextControl
import kotlinx.coroutines.flow.Flow

@Suppress("MagicNumber")
enum class InboundDisposition(
    val storageValue: Int,
) {
    Stored(0),
    Duplicate(1),
    Rejected(2),
    Quarantined(3),
    Blocked(4),
    DeliveryKeyRotation(5),
    StaleDeliveryKeyRotation(6),
    DuplicateDeliveryKeyRotation(7),
    DeliveryReceipt(8),
    MessageRequest(9),
}

enum class QuarantineReason(
    val storageValue: Int,
) {
    UnknownSender(0),
    IdentityChanged(1),
}

data class QuarantinedInboundStorage(
    val serverSeq: Long,
    val senderMailboxId: String,
    val serverTsMillis: Long,
    val envelope: ImmutableBytes,
    val reason: QuarantineReason,
    val expiresAtMillis: Long,
)

data class InboundMessageCommit(
    val serverSeq: Long,
    val serverTsMillis: Long,
    val contactId: ContactId,
    val identityKey: ImmutableBytes,
    val expectedSessionRevision: Long?,
    val session: SignalSessionStorage,
    val message: Message?,
    val control: PlaintextControl? = null,
    val deliveryReceiptCandidate: DeliveryReceiptOutboxCandidate? = null,
    val disposition: InboundDisposition,
    val consumedOneTimePreKeyId: Int?,
    val consumedOneTimeKyberPreKeyId: Int?,
    val quarantinedServerSeq: Long? = null,
    val committedAtMillis: Long,
    val allowSettledReplay: Boolean = false,
)

sealed interface InboundCommitResult {
    data class Committed(
        val disposition: InboundDisposition,
        val confirmedCursor: Long,
    ) : InboundCommitResult

    data class AlreadySettled(
        val confirmedCursor: Long,
    ) : InboundCommitResult

    data object SessionConflict : InboundCommitResult

    data object IdentityChanged : InboundCommitResult

    data object NotBlocked : InboundCommitResult

    data object UnknownContact : InboundCommitResult

    data object MissingConsumedPreKey : InboundCommitResult
}

sealed interface QuarantineResult {
    data class Stored(
        val confirmedCursor: Long,
    ) : QuarantineResult

    data class AlreadySettled(
        val confirmedCursor: Long,
    ) : QuarantineResult

    data object CapacityExceeded : QuarantineResult
}

sealed interface InboundDispositionResult {
    data class Settled(
        val confirmedCursor: Long,
    ) : InboundDispositionResult

    data class AlreadySettled(
        val confirmedCursor: Long,
    ) : InboundDispositionResult

    data object NotBlocked : InboundDispositionResult
}

interface LocalInboundStore {
    fun observeUnknownSenderCount(): Flow<Int>

    suspend fun confirmedCursor(): Long

    suspend fun isSettled(serverSeq: Long): Boolean

    suspend fun recordRejected(
        serverSeq: Long,
        createdAtMillis: Long,
    ): InboundDispositionResult

    suspend fun recordDisposition(
        serverSeq: Long,
        disposition: InboundDisposition,
        createdAtMillis: Long,
    ): InboundDispositionResult

    suspend fun recordBlockedDisposition(
        contactId: ContactId,
        serverSeq: Long,
        createdAtMillis: Long,
        quarantinedServerSeq: Long? = null,
    ): InboundDispositionResult = InboundDispositionResult.NotBlocked

    suspend fun quarantine(
        item: QuarantinedInboundStorage,
        createdAtMillis: Long,
    ): QuarantineResult

    suspend fun quarantinedForMailbox(mailboxId: String): List<QuarantinedInboundStorage>

    suspend fun pruneExpiredQuarantine(nowMillis: Long): Int

    suspend fun commitPendingSenderInbound(commit: PendingSenderInboundCommit): PendingSenderInboundResult =
        PendingSenderInboundResult.SessionConflict
}
