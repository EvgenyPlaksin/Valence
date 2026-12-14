package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.MessageRequestSummary
import kotlinx.coroutines.flow.Flow

interface MessageRequestRepository {
    fun observeRequests(): Flow<List<MessageRequestSummary>>

    suspend fun accept(
        senderMailboxId: MailboxId,
        displayName: String? = null,
    ): MessageRequestResult

    suspend fun decline(senderMailboxId: MailboxId): MessageRequestResult

    suspend fun declineAll(): MessageRequestResult

    suspend fun block(senderMailboxId: MailboxId): MessageRequestResult
}

sealed interface MessageRequestResult {
    data class Accepted(
        val contactId: ContactId,
    ) : MessageRequestResult

    data object Declined : MessageRequestResult

    data object Blocked : MessageRequestResult

    data object RequiresInvite : MessageRequestResult

    data object IdentityChanged : MessageRequestResult

    data object ConflictingDeliveryKey : MessageRequestResult

    data object NotFound : MessageRequestResult

    data object PersistenceFailure : MessageRequestResult
}
