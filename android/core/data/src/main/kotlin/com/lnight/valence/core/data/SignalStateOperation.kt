package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.RegistrationKeyMaterial
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSecurityStorage
import com.lnight.valence.core.database.ContactSessionCommitResult
import com.lnight.valence.core.database.DeliveryReceiptOutboxCandidate
import com.lnight.valence.core.database.InboundDisposition
import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.database.QuarantinedInboundStorage
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId
import com.lnight.valence.core.model.PlaintextControl

sealed interface SignalStateOperationResult {
    data class Opened(
        val operation: SignalStateOperation,
    ) : SignalStateOperationResult

    data class Failed(
        val reason: SignalStateOperationFailure,
    ) : SignalStateOperationResult
}

enum class SignalStateOperationFailure {
    DatabaseUnavailable,
    UnknownContact,
    IdentityChanged,
    InvalidContact,
    KeyMaterialUnavailable,
}

sealed interface SignalStateCommitResult {
    data object Committed : SignalStateCommitResult

    data object Duplicate : SignalStateCommitResult

    data object IdentityChanged : SignalStateCommitResult

    data object NotBlocked : SignalStateCommitResult

    data object MissingMessage : SignalStateCommitResult

    data object MissingOutbox : SignalStateCommitResult

    data object KeyMaterialUnavailable : SignalStateCommitResult

    data object SessionConflict : SignalStateCommitResult

    data object CapacityExceeded : SignalStateCommitResult
}

data class PendingSenderInboundRequest(
    val serverSeq: Long,
    val serverTsMillis: Long,
    val senderMailboxId: MailboxId,
    val identityKey: CryptoBytes,
    val messageRequest: MessageRequestStorage?,
    val disposition: InboundDisposition,
    val committedAtMillis: Long,
    val expiresAtMillis: Long,
)

data class InboundCommitRequest(
    val serverSeq: Long,
    val serverTsMillis: Long,
    val contact: ContactSecurityStorage,
    val identityKey: CryptoBytes,
    val message: Message?,
    val control: PlaintextControl? = null,
    val deliveryReceiptCandidate: DeliveryReceiptOutboxCandidate? = null,
    val disposition: InboundDisposition,
    val committedAtMillis: Long,
    val quarantinedServerSeq: Long? = null,
    val allowSettledReplay: Boolean = false,
)

interface SignalStateOperationFactory {
    suspend fun openLocal(): SignalStateOperationResult

    suspend fun openForContact(mailboxId: MailboxId): SignalStateOperationResult

    suspend fun openInboundSnapshot(): SignalStateOperationResult
}

@Suppress("TooManyFunctions")
interface SignalStateOperation : AutoCloseable {
    val stateStore: SignalStateStore
    val localMailboxId: MailboxId?
    val hasKeyMaterialFailure: Boolean

    fun contactForMailbox(mailboxId: MailboxId): ContactSecurityStorage?

    fun hasSessionForMailbox(mailboxId: MailboxId): Boolean = false

    suspend fun reservePreKeyIds(
        namespace: PreKeyNamespace,
        count: Int,
    ): PreKeyIdReservation

    suspend fun persistRegistrationMaterial(
        material: RegistrationKeyMaterial,
        mailboxId: String,
        deliveryKey: CryptoBytes,
    ): SignalStateCommitResult

    suspend fun commitInbound(request: InboundCommitRequest): SignalStateCommitResult

    suspend fun commitPendingSenderInbound(request: PendingSenderInboundRequest): SignalStateCommitResult =
        SignalStateCommitResult.KeyMaterialUnavailable

    suspend fun commitSessionSetup(
        identityKey: CryptoBytes,
        conversationId: ConversationId,
        nowMillis: Long,
    ): ContactSessionCommitResult

    suspend fun commitControlSessionSetup(
        identityKey: CryptoBytes,
        nowMillis: Long,
    ): ContactSessionCommitResult = ContactSessionCommitResult.PersistenceFailure

    suspend fun recordPendingIdentity(
        contactId: ContactId,
        identityKey: CryptoBytes,
    ): ContactIdentityUpdateResult

    suspend fun sealOutbound(
        messageId: MessageId,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult

    suspend fun sealControlOutbound(
        controlId: String,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult = SignalStateCommitResult.MissingOutbox

    suspend fun sealControlBatchOutbound(
        controlIds: List<String>,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult =
        if (controlIds.size == 1) {
            sealControlOutbound(controlIds.single(), envelope, updatedAtMillis)
        } else {
            SignalStateCommitResult.MissingOutbox
        }

    override fun close()
}
