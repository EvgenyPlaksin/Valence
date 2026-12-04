package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.features.settings.api.AppLockCapability
import javax.inject.Inject

class CanEnableAppLockUseCase
    @Inject
    constructor(
        private val appLockCapability: AppLockCapability,
    ) {
        operator fun invoke(): Boolean = appLockCapability.canAuthenticate()
    }
