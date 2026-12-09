package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.repository.ContactMutationResult
import com.lnight.valence.core.model.repository.ContactRepository
import javax.inject.Inject

class RenameContactUseCase
    @Inject
    constructor(
        private val contactRepository: ContactRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            displayName: String,
        ): Boolean {
            val normalizedName = displayName.trim()
            if (normalizedName.isBlank()) return false
            return contactRepository.updateDisplayName(contactId, normalizedName) == ContactMutationResult.Updated
        }
    }
