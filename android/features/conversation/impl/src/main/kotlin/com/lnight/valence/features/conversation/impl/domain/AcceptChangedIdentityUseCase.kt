package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.IdentityChangeConfirmation
import com.lnight.valence.core.model.IdentityChangeConfirmationResult
import com.lnight.valence.core.model.repository.SessionRepository
import javax.inject.Inject

sealed interface AcceptChangedIdentityResult {
    data object Accepted : AcceptChangedIdentityResult

    data object Failed : AcceptChangedIdentityResult
}

class AcceptChangedIdentityUseCase
    @Inject
    constructor(
        private val sessionRepository: SessionRepository,
    ) {
        suspend operator fun invoke(contactId: ContactId): AcceptChangedIdentityResult =
            when (
                sessionRepository.confirmIdentityChange(
                    contactId,
                    IdentityChangeConfirmation.ACCEPT_UNVERIFIED,
                )
            ) {
                IdentityChangeConfirmationResult.Confirmed -> AcceptChangedIdentityResult.Accepted

                IdentityChangeConfirmationResult.NoPendingIdentity,
                IdentityChangeConfirmationResult.UnknownContact,
                IdentityChangeConfirmationResult.PersistenceFailure,
                -> AcceptChangedIdentityResult.Failed
            }
    }
