package com.lnight.valence.core.data

import com.lnight.valence.core.database.ContactKeyStorage
import com.lnight.valence.core.database.LocalMessageRequestStore
import com.lnight.valence.core.database.MessageRequestAcceptCommit
import com.lnight.valence.core.database.MessageRequestStorage
import com.lnight.valence.core.database.MessageRequestStoreResult
import com.lnight.valence.core.database.PendingSenderSessionStorage
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.MessageRequestSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal object NoOpMessageRequestStore : LocalMessageRequestStore {
    override fun observeRequests(): Flow<List<MessageRequestSummary>> = emptyFlow()

    override suspend fun pendingSessions(): List<PendingSenderSessionStorage> = emptyList()

    override suspend fun requestsForMailbox(mailboxId: String): List<MessageRequestStorage> = emptyList()

    override suspend fun pendingSession(mailboxId: String): PendingSenderSessionStorage? = null

    override suspend fun accept(commit: MessageRequestAcceptCommit) = MessageRequestStoreResult.NotFound

    override suspend fun decline(mailboxId: String) = MessageRequestStoreResult.NotFound

    override suspend fun declineAll() = MessageRequestStoreResult.NotFound

    override suspend fun block(
        contact: Contact,
        keys: ContactKeyStorage,
        nowMillis: Long,
    ) = MessageRequestStoreResult.NotFound

    override suspend fun pruneExpired(nowMillis: Long) = 0
}
