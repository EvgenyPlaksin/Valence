package com.lnight.valence.core.data

import com.lnight.valence.core.crypto.RegistrationKeyMaterial
import com.lnight.valence.core.crypto.SignalStateStore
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

    suspend fun persistRegistrationMaterial(material: RegistrationKeyMaterial): SignalStateCommitResult

    suspend fun commitInbound(message: Message): SignalStateCommitResult

    suspend fun sealOutbound(
        messageId: MessageId,
        envelope: ByteArray,
        updatedAtMillis: Long,
    ): SignalStateCommitResult

    override fun close()
}
