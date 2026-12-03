package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactSafetyNumberVerificationResult
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.IdentityChangeConfirmation
import com.lnight.valence.core.model.IdentityChangeConfirmationResult
import com.lnight.valence.core.model.repository.ContactRepository
import com.lnight.valence.core.model.repository.SessionRepository
import javax.inject.Inject

sealed interface VerifySafetyNumberResult {
    data object Verified : VerifySafetyNumberResult

    data object NotReady : VerifySafetyNumberResult

    data object Failed : VerifySafetyNumberResult
}

class VerifySafetyNumberUseCase
    @Inject
    constructor(
        private val contactRepository: ContactRepository,
        private val sessionRepository: SessionRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            trustState: ContactTrustState,
        ): VerifySafetyNumberResult =
            when (trustState) {
                ContactTrustState.TOFU -> {
                    when (contactRepository.verifyTofuSafetyNumber(contactId)) {
                        ContactSafetyNumberVerificationResult.Verified -> VerifySafetyNumberResult.Verified

                        ContactSafetyNumberVerificationResult.IdentityUnavailable,
                        ContactSafetyNumberVerificationResult.NotTofu,
                        ContactSafetyNumberVerificationResult.UnknownContact,
                        ContactSafetyNumberVerificationResult.CryptographicFailure,
                        ContactSafetyNumberVerificationResult.PersistenceFailure,
                        -> VerifySafetyNumberResult.Failed
                    }
                }

                ContactTrustState.CHANGED -> {
                    when (
                        sessionRepository.confirmIdentityChange(
                            contactId,
                            IdentityChangeConfirmation.VERIFY_SAFETY_NUMBER,
                        )
                    ) {
                        IdentityChangeConfirmationResult.Confirmed -> VerifySafetyNumberResult.Verified

                        IdentityChangeConfirmationResult.NoPendingIdentity,
                        IdentityChangeConfirmationResult.UnknownContact,
                        IdentityChangeConfirmationResult.PersistenceFailure,
                        -> VerifySafetyNumberResult.Failed
                    }
                }

                ContactTrustState.PENDING_TOFU -> {
                    VerifySafetyNumberResult.NotReady
                }

                ContactTrustState.VERIFIED -> {
                    VerifySafetyNumberResult.Verified
                }
            }
    }
