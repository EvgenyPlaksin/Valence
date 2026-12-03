package com.lnight.valence.features.auth.impl.presentation

sealed interface OnboardingUiAction {
    data class UpdateNickname(
        val value: String,
    ) : OnboardingUiAction

    data object CreateMailboxClicked : OnboardingUiAction

    data object DismissError : OnboardingUiAction
}
