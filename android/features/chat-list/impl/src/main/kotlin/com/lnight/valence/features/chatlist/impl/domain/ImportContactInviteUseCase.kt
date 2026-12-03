package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ContactImportResult
import com.lnight.valence.core.model.repository.ContactRepository
import javax.inject.Inject

class ImportContactInviteUseCase
    @Inject
    constructor(
        private val contactRepository: ContactRepository,
    ) {
        suspend operator fun invoke(
            invite: String,
            displayNameOverride: String?,
        ): ContactImportResult = contactRepository.importInvite(invite, displayNameOverride)
    }
