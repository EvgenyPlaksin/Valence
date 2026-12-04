package com.lnight.valence.core.model.repository

import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.PreferencesUpdateResult
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    fun observe(): Flow<AppPreferences>

    suspend fun update(transform: (AppPreferences) -> AppPreferences): PreferencesUpdateResult
}
