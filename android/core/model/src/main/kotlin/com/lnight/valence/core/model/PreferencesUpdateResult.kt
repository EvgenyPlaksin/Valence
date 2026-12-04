package com.lnight.valence.core.model

sealed interface PreferencesUpdateResult {
    data object Saved : PreferencesUpdateResult

    data object PersistenceFailure : PreferencesUpdateResult
}
