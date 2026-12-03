package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.repository.SessionRepository
import javax.inject.Inject

class LoadSafetyNumberUseCase
    @Inject
    constructor(
        private val sessionRepository: SessionRepository,
    ) {
        suspend operator fun invoke(contactId: ContactId): ContactSafetyNumberResult =
            sessionRepository.safetyNumber(contactId)
    }
