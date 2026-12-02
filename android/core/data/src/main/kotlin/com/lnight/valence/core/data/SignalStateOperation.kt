package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.CryptoBytes
import com.lnight.valence.core.crypto.RegistrationKeyMaterial
import com.lnight.valence.core.crypto.SignalStateStore
import com.lnight.valence.core.database.ContactIdentityUpdateResult
import com.lnight.valence.core.database.ContactSessionCommitResult
import com.lnight.valence.core.database.PreKeyIdReservation
import com.lnight.valence.core.database.PreKeyNamespace
import com.lnight.valence.core.model.ConversationId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.Message
import com.lnight.valence.core.model.MessageId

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

    data object MissingMessage : SignalStateCommitResult

    data object MissingOutbox : SignalStateCommitResult

    data object KeyMaterialUnavailable : SignalStateCommitResult
}

interface SignalStateOperationFactory {
    suspend fun openLocal(): SignalStateOperationResult

    suspend fun openForContact(mailboxId: MailboxId): SignalStateOperationResult
}

interface SignalStateOperation : AutoCloseable {
    val stateStore: SignalStateStore
    val localMailboxId: MailboxId?

    suspend fun reservePreKeyIds(
        namespace: PreKeyNamespace,
        count: Int,
    ): PreKeyIdReservation

    suspend fun persistRegistrationMaterial(
        material: RegistrationKeyMaterial,
        mailboxId: String,
        deliveryKey: CryptoBytes,
    ): SignalStateCommitResult

    suspend fun commitInbound(message: Message): SignalStateCommitResult

    suspend fun commitSessionSetup(
        identityKey: CryptoBytes,
        conversationId: ConversationId,
        nowMillis: Long,
    ): ContactSessionCommitResult

    suspend fun recordPendingIdentity(identityKey: CryptoBytes): ContactIdentityUpdateResult

    suspend fun sealOutbound(
        messageId: MessageId,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult

    override fun close()
}
