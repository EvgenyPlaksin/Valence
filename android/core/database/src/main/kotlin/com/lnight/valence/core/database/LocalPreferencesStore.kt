package com.lnight.valence.core.database

import com.lnight.valence.core.model.AppPreferences
import kotlinx.coroutines.flow.Flow

interface LocalPreferencesStore {
    fun observe(): Flow<AppPreferences?>

    suspend fun get(): AppPreferences?

    suspend fun put(preferences: AppPreferences)
}
