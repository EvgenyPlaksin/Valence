package com.lnight.valence.core.database

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import javax.inject.Inject

internal class ContactEntityMapper
    @Inject
    constructor() {
        fun toDomain(entity: ContactEntity): Contact =
            Contact(
                id = ContactId(entity.contactId),
                mailboxId = MailboxId(entity.mailboxId),
                displayName = entity.displayName,
                createdAtMillis = entity.createdAtMillis,
                trustState = toContactTrustState(entity.trustState),
                blocked = entity.blocked != 0,
            )

        fun toSecurityStorage(entity: ContactEntity): ContactSecurityStorage =
            ContactSecurityStorage(
                contactId = ContactId(entity.contactId),
                mailboxId = entity.mailboxId,
                identityKey = entity.identityKey?.let(::ImmutableBytes),
                pendingIdentityKey = entity.pendingIdentityKey?.let(::ImmutableBytes),
                deliveryKey = entity.deliveryKey?.let(::ImmutableBytes),
                deliveryKeyRevision = entity.deliveryKeyRevision,
                trustState = toContactTrustState(entity.trustState),
                blocked = entity.blocked != 0,
                acceptedDeliveryKeyGeneration = entity.acceptedDeliveryKeyGeneration,
            )

        fun toEntity(
            domain: Contact,
            keys: ContactKeyStorage,
        ): ContactEntity =
            ContactEntity(
                contactId = domain.id.value,
                mailboxId = domain.mailboxId.value,
                displayName = domain.displayName,
                identityKey = keys.identityKey?.copyBytes(),
                pendingIdentityKey = keys.pendingIdentityKey?.copyBytes(),
                deliveryKey = keys.deliveryKey?.copyBytes(),
                trustState = toStorageValue(keys.trustState),
                safetyNumberHash = keys.safetyNumberHash?.copyBytes(),
                createdAtMillis = domain.createdAtMillis,
                acceptedDeliveryKeyGeneration = keys.acceptedDeliveryKeyGeneration,
                blocked = if (domain.blocked) 1 else 0,
            )

        fun toContactTrustState(value: Int): ContactTrustState =
            when (value) {
                PENDING_TOFU_VALUE -> ContactTrustState.PENDING_TOFU
                TOFU_VALUE -> ContactTrustState.TOFU
                VERIFIED_VALUE -> ContactTrustState.VERIFIED
                CHANGED_VALUE -> ContactTrustState.CHANGED
                else -> throw IllegalArgumentException("Unknown contact trust state")
            }

        fun toStorageValue(value: ContactTrustState): Int =
            when (value) {
                ContactTrustState.PENDING_TOFU -> PENDING_TOFU_VALUE
                ContactTrustState.TOFU -> TOFU_VALUE
                ContactTrustState.VERIFIED -> VERIFIED_VALUE
                ContactTrustState.CHANGED -> CHANGED_VALUE
            }

        private companion object {
            const val PENDING_TOFU_VALUE = 0
            const val TOFU_VALUE = 1
            const val VERIFIED_VALUE = 2
            const val CHANGED_VALUE = 3
        }
    }
