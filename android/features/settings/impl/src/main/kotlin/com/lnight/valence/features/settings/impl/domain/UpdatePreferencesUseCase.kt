package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.repository.PreferencesRepository
import javax.inject.Inject

class UpdatePreferencesUseCase
    @Inject
    constructor(
        private val preferencesRepository: PreferencesRepository,
    ) {
        suspend operator fun invoke(transform: (AppPreferences) -> AppPreferences): PreferencesUpdateResult =
            preferencesRepository.update(transform)
    }
