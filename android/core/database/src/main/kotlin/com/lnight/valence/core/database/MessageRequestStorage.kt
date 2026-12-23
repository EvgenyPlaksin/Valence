package com.lnight.valence.core.database

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageRequestSummary
import kotlinx.coroutines.flow.Flow

internal const val MESSAGE_REQUEST_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000

data class PendingSenderSessionStorage(
    val senderMailboxId: String,
    val verifiedIdentityKey: ImmutableBytes,
    val recordBlob: ImmutableBytes,
    val recordIv: ImmutableBytes,
    val recordVersion: Int,
    val expectedSessionRevision: Long?,
    val updatedAtMillis: Long,
    val expiresAtMillis: Long,
)

data class MessageRequestStorage(
    val requestId: String,
    val senderMailboxId: String,
    val serverSeq: Long?,
    val serverTsMillis: Long?,
    val envelope: ImmutableBytes,
    val plaintextPayload: ImmutableBytes,
    val messageId: String,
    val kind: Int,
    val sentAtMillis: Long,
    val replyToId: String?,
    val body: String?,
    val displayName: String?,
    val deliveryKey: ImmutableBytes?,
    val deliveryKeyGeneration: Long?,
    val receivedAtMillis: Long,
    val expiresAtMillis: Long,
)

data class PendingSenderInboundCommit(
    val serverSeq: Long,
    val serverTsMillis: Long,
    val senderMailboxId: String,
    val session: PendingSenderSessionStorage,
    val request: MessageRequestStorage?,
    val consumedOneTimePreKeyId: Int?,
    val consumedOneTimeKyberPreKeyId: Int?,
    val disposition: InboundDisposition,
    val committedAtMillis: Long,
    val quarantinedServerSeq: Long? = null,
)

sealed interface PendingSenderInboundResult {
    data class Committed(
        val confirmedCursor: Long,
    ) : PendingSenderInboundResult

    data class AlreadySettled(
        val confirmedCursor: Long,
    ) : PendingSenderInboundResult

    data object SessionConflict : PendingSenderInboundResult

    data object CapacityExceeded : PendingSenderInboundResult

    data object Blocked : PendingSenderInboundResult

    data object MissingConsumedPreKey : PendingSenderInboundResult
}

data class MessageRequestAcceptCommit(
    val senderMailboxId: MailboxId,
    val contact: Contact,
    val contactKeys: ContactKeyStorage,
    val conversationId: ConversationId,
    val messages: List<Message>,
    val receiptCandidates: List<DeliveryReceiptOutboxCandidate>,
    val nowMillis: Long,
)

sealed interface MessageRequestStoreResult {
    data class Accepted(
        val contactId: com.lnight.valence.core.model.ContactId,
    ) : MessageRequestStoreResult

    data object ChangedIdentity : MessageRequestStoreResult

    data object ConflictingDeliveryKey : MessageRequestStoreResult

    data object MissingDeliveryKey : MessageRequestStoreResult

    data object Blocked : MessageRequestStoreResult

    data object Deleted : MessageRequestStoreResult

    data object NotFound : MessageRequestStoreResult

    data object PersistenceFailure : MessageRequestStoreResult
}

interface LocalMessageRequestStore {
    fun observeRequests(): Flow<List<MessageRequestSummary>>

    suspend fun pendingSessions(): List<PendingSenderSessionStorage>

    suspend fun requestsForMailbox(mailboxId: String): List<MessageRequestStorage>

    suspend fun pendingSession(mailboxId: String): PendingSenderSessionStorage?

    suspend fun accept(commit: MessageRequestAcceptCommit): MessageRequestStoreResult

    suspend fun decline(mailboxId: String): MessageRequestStoreResult

    suspend fun declineAll(): MessageRequestStoreResult

    suspend fun block(
        contact: Contact,
        keys: ContactKeyStorage,
        nowMillis: Long,
    ): MessageRequestStoreResult

    suspend fun pruneExpired(nowMillis: Long): Int
}
