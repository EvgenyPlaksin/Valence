package com.lnight.valence.features.settings.impl.domain

import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObservePreferencesUseCase
    @Inject
    constructor(
        private val preferencesRepository: PreferencesRepository,
    ) {
        operator fun invoke(): Flow<AppPreferences> = preferencesRepository.observe()
    }
