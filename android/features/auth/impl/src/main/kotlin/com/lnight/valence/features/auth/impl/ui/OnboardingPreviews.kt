package com.lnight.valence.features.auth.impl.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.impl.presentation.OnboardingFailure
import com.lnight.valence.features.auth.impl.presentation.OnboardingPhase
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiState

@Preview(name = "Onboarding idle light", showBackground = true)
@Composable
private fun OnboardingIdleLightPreview() {
    OnboardingPreview(darkTheme = false, state = OnboardingUiState())
}

@Preview(name = "Onboarding idle dark", showBackground = true)
@Composable
private fun OnboardingIdleDarkPreview() {
    OnboardingPreview(darkTheme = true, state = OnboardingUiState())
}

@Preview(name = "Onboarding loading light", showBackground = true)
@Composable
private fun OnboardingLoadingLightPreview() {
    OnboardingPreview(
        darkTheme = false,
        state = OnboardingUiState(phase = OnboardingPhase.Registering),
    )
}

@Preview(name = "Onboarding loading dark", showBackground = true)
@Composable
private fun OnboardingLoadingDarkPreview() {
    OnboardingPreview(
        darkTheme = true,
        state = OnboardingUiState(phase = OnboardingPhase.Registering),
    )
}

@Preview(name = "Onboarding error light", showBackground = true)
@Composable
private fun OnboardingErrorLightPreview() {
    OnboardingPreview(
        darkTheme = false,
        state =
            OnboardingUiState(
                nickname = "Alex",
                phase = OnboardingPhase.Error,
                failure = OnboardingFailure.ConnectionFailed,
            ),
    )
}

@Preview(name = "Onboarding error dark", showBackground = true)
@Composable
private fun OnboardingErrorDarkPreview() {
    OnboardingPreview(
        darkTheme = true,
        state =
            OnboardingUiState(
                nickname = "Alex",
                phase = OnboardingPhase.Error,
                failure = OnboardingFailure.ConnectionFailed,
            ),
    )
}

@Composable
private fun OnboardingPreview(
    darkTheme: Boolean,
    state: OnboardingUiState,
) {
    ValenceTheme(darkTheme = darkTheme, dynamicColor = false) {
        OnboardingScreen(state = state, onAction = {})
    }
}
