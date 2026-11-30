package com.lnight.valence.core.database

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import kotlinx.coroutines.flow.Flow

interface LocalContactStore {
    fun observeContacts(): Flow<List<Contact>>

    suspend fun getContact(contactId: ContactId): Contact?

    suspend fun getSecurityByMailboxId(mailboxId: String): ContactSecurityStorage?

    suspend fun putContact(
        contact: Contact,
        keys: ContactKeyStorage,
    )

    suspend fun updateDeliveryKeyAndResumeOutbox(
        contactId: ContactId,
        deliveryKey: ImmutableBytes,
        nowMillis: Long,
    ): ContactDeliveryKeyUpdateResult
}

data class ContactSecurityStorage(
    val contactId: ContactId,
    val mailboxId: String,
    val identityKey: ImmutableBytes,
    val deliveryKey: ImmutableBytes,
    val trustState: Int,
)

sealed interface ContactDeliveryKeyUpdateResult {
    data class Updated(
        val resumedOutboxCount: Int,
    ) : ContactDeliveryKeyUpdateResult

    data object UnknownContact : ContactDeliveryKeyUpdateResult
}
