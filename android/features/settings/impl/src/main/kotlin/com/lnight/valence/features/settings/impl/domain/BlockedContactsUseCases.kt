package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveBlockedContactsUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        operator fun invoke(): Flow<List<Contact>> = contacts.observeBlockedContacts()
    }

class UnblockContactUseCase
    @Inject
    constructor(
        private val contacts: ContactRepository,
    ) {
        suspend operator fun invoke(contactId: ContactId): Boolean =
            contacts.setBlocked(contactId, false) == ContactMutationResult.Updated
    }
