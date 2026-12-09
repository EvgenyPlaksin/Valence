package com.lnight.valence.features.auth.impl.presentation

enum class OnboardingPhase {
    Idle,
    EditingNickname,
    Registering,
    Success,
    Error,
}

data class OnboardingUiState(
    val nickname: String = "",
    val phase: OnboardingPhase = OnboardingPhase.Idle,
    val failure: OnboardingFailure? = null,
) {
    val isRegistering: Boolean
        get() = phase == OnboardingPhase.Registering

    val normalizedNickname: String
        get() = nickname.trim().take(MAX_NICKNAME_LENGTH)

    fun withNickname(value: String): OnboardingUiState {
        val cappedValue = value.take(MAX_NICKNAME_LENGTH)
        return copy(
            nickname = cappedValue,
            phase = if (cappedValue.isBlank()) OnboardingPhase.Idle else OnboardingPhase.EditingNickname,
            failure = null,
        )
    }

    fun forRegistration(): OnboardingUiState =
        copy(
            nickname = normalizedNickname,
            phase = OnboardingPhase.Registering,
            failure = null,
        )

    private companion object {
        const val MAX_NICKNAME_LENGTH = 32
    }
}

enum class OnboardingFailure {
    VerificationFailed,
    ConnectionFailed,
    RegistrationFailed,
    PreferencesSaveFailed,
}
