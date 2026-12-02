package com.lnight.valence.features.auth.impl.domain

import com.lnight.valence.core.model.auth.AuthOperationResult
import com.lnight.valence.core.model.repository.AuthRepository
import javax.inject.Inject

class RegisterAccountUseCase
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) {
        suspend operator fun invoke(): AuthOperationResult = repository.register()
    }

class LoginUseCase
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) {
        suspend operator fun invoke(): AuthOperationResult = repository.login()
    }

class MaintainKeysUseCase
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) {
        suspend operator fun invoke(): AuthOperationResult = repository.maintainPreKeys()
    }

class RefreshSenderCertificateUseCase
    @Inject
    constructor(
        private val repository: AuthRepository,
    ) {
        suspend operator fun invoke(): AuthOperationResult = repository.refreshSenderCertificate()
    }
