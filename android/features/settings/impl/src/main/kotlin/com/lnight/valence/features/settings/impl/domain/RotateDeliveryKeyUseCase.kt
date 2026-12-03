package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import javax.inject.Inject

class RotateDeliveryKeyUseCase
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) {
        suspend operator fun invoke(): AuthOperationResult = authRepository.rotateDeliveryKey()
    }
