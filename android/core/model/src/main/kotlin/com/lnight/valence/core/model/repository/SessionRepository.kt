package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactSafetyNumberResult
import com.lnight.valence.core.model.IdentityChangeConfirmation
import com.lnight.valence.core.model.IdentityChangeConfirmationResult
import com.lnight.valence.core.model.ScannedSafetyNumberVerificationResult
import com.lnight.valence.core.model.SessionSetupResult

interface SessionRepository {
    suspend fun ensureSession(contactId: ContactId): SessionSetupResult

    suspend fun ensureControlSession(contactId: ContactId): SessionSetupResult = ensureSession(contactId)

    suspend fun safetyNumber(contactId: ContactId): ContactSafetyNumberResult

    suspend fun confirmIdentityChange(
        contactId: ContactId,
        confirmation: IdentityChangeConfirmation,
    ): IdentityChangeConfirmationResult

    suspend fun verifyScannedSafetyNumber(
        contactId: ContactId,
        scannedPayload: String,
    ): ScannedSafetyNumberVerificationResult = ScannedSafetyNumberVerificationResult.NotVerifiable
}
