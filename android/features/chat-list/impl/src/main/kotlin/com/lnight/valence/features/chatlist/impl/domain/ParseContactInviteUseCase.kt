package com.lnight.valence.features.chatlist.impl.domain

import com.lnight.valence.core.model.ContactInvitePreviewResult
import com.lnight.valence.core.model.repository.ContactRepository
import javax.inject.Inject

class ParseContactInviteUseCase
    @Inject
    constructor(
        private val contactRepository: ContactRepository,
    ) {
        suspend operator fun invoke(invite: String): ContactInvitePreviewResult =
            contactRepository.previewInvite(invite)
    }
