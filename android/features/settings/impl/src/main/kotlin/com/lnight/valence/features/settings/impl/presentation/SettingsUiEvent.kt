package com.lnight.valence.features.settings.impl.presentation

sealed interface SettingsUiEvent {
    data object DeliveryKeyRotated : SettingsUiEvent

    data object AppLockRequiresDeviceLock : SettingsUiEvent
}
