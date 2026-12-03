package com.lnight.valence.features.auth.impl.presentation

sealed interface OnboardingUiEvent {
    data object NavigateToChatList : OnboardingUiEvent
}
