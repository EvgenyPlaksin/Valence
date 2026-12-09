package com.lnight.valence.features.auth.impl.domain

import com.lnight.valence.core.model.PreferencesUpdateResult
import com.lnight.valence.core.model.repository.PreferencesRepository
import javax.inject.Inject

class SaveOnboardingNicknameUseCase
    @Inject
    constructor(
        private val preferencesRepository: PreferencesRepository,
    ) {
        suspend operator fun invoke(nickname: String): PreferencesUpdateResult =
            preferencesRepository.update { preferences ->
                preferences.copy(nickname = nickname.trim().takeIf(String::isNotBlank))
            }
    }
