package com.lnight.valence.features.conversation.impl.domain

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ScannedSafetyNumberVerificationResult
import com.lnight.valence.core.model.repository.SessionRepository
import javax.inject.Inject

sealed interface VerifyScannedSafetyNumberResult {
    data object Verified : VerifyScannedSafetyNumberResult

    data object Mismatch : VerifyScannedSafetyNumberResult

    data object InvalidFormat : VerifyScannedSafetyNumberResult

    data object Failed : VerifyScannedSafetyNumberResult
}

class VerifyScannedSafetyNumberUseCase
    @Inject
    constructor(
        private val sessionRepository: SessionRepository,
    ) {
        suspend operator fun invoke(
            contactId: ContactId,
            scannedPayload: String,
        ): VerifyScannedSafetyNumberResult =
            when (sessionRepository.verifyScannedSafetyNumber(contactId, scannedPayload)) {
                ScannedSafetyNumberVerificationResult.Verified -> {
                    VerifyScannedSafetyNumberResult.Verified
                }

                ScannedSafetyNumberVerificationResult.Mismatch -> {
                    VerifyScannedSafetyNumberResult.Mismatch
                }

                ScannedSafetyNumberVerificationResult.InvalidFormat -> {
                    VerifyScannedSafetyNumberResult.InvalidFormat
                }

                ScannedSafetyNumberVerificationResult.UnknownContact,
                ScannedSafetyNumberVerificationResult.NotVerifiable,
                ScannedSafetyNumberVerificationResult.IdentityUnavailable,
                ScannedSafetyNumberVerificationResult.IdentityChanged,
                ScannedSafetyNumberVerificationResult.CryptographicFailure,
                ScannedSafetyNumberVerificationResult.PersistenceFailure,
                -> {
                    VerifyScannedSafetyNumberResult.Failed
                }
            }
    }
