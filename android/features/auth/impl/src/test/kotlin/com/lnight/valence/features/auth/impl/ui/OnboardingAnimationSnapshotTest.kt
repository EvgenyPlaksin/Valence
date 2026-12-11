package com.lnight.valence.features.auth.impl.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.impl.presentation.OnboardingPhase
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiAction
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class OnboardingAnimationSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun onboardingAnimationKeyframesRenderInLightTheme() {
        captureOnboardingKeyframes(composeRule, false, "light")
    }

    @Test
    fun onboardingAnimationKeyframesRenderInDarkTheme() {
        captureOnboardingKeyframes(composeRule, true, "dark")
    }

    @Test
    fun onboardingKeyboardAnimationRendersInLightTheme() {
        captureKeyboardKeyframes(composeRule, false, "light")
    }

    @Test
    fun onboardingKeyboardAnimationRendersInDarkTheme() {
        captureKeyboardKeyframes(composeRule, true, "dark")
    }

    private fun captureOnboardingKeyframes(
        rule: ComposeContentTestRule,
        darkTheme: Boolean,
        themeName: String,
    ) {
        rule.mainClock.autoAdvance = false
        val state = mutableStateOf(OnboardingUiState())
        rule.setContent {
            OnboardingSnapshotTheme(darkTheme) {
                OnboardingScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action == OnboardingUiAction.CreateMailboxClicked) {
                            state.value = state.value.copy(phase = OnboardingPhase.Registering)
                        }
                    },
                    modifier = Modifier,
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(snapshotPath("onboarding/initial_$themeName.png"))
        state.value = state.value.copy(phase = OnboardingPhase.Registering)
        rule.waitForIdle()
        rule.mainClock.advanceTimeByFrame()
        rule.onRoot().captureRoboImage(snapshotPath("onboarding/button-morph-000ms_$themeName.png"))

        rule.mainClock.advanceTimeBy(250L, ignoreFrameDuration = true)
        rule.onRoot().captureRoboImage(snapshotPath("onboarding/button-morph-250ms_$themeName.png"))

        rule.mainClock.advanceTimeBy(450L, ignoreFrameDuration = true)
        rule.onRoot().captureRoboImage(snapshotPath("onboarding/button-morph-700ms_$themeName.png"))
    }

    private fun captureKeyboardKeyframes(
        rule: ComposeContentTestRule,
        darkTheme: Boolean,
        themeName: String,
    ) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OnboardingSnapshotTheme(darkTheme) {
                OnboardingScreen(
                    state = OnboardingUiState(),
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).performClick()
        rule.mainClock.advanceTimeBy(250L, ignoreFrameDuration = true)
        rule.onRoot().captureRoboImage(snapshotPath("onboarding/keyboard-compact-250ms_$themeName.png"))
        rule.mainClock.advanceTimeBy(250L, ignoreFrameDuration = true)
        rule.onRoot().captureRoboImage(snapshotPath("onboarding/keyboard-compact-500ms_$themeName.png"))
    }

    private fun snapshotPath(fileName: String) = "src/test/snapshots/images/$fileName"
}

@androidx.compose.runtime.Composable
private fun OnboardingSnapshotTheme(
    darkTheme: Boolean,
    content: @androidx.compose.runtime.Composable () -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = darkTheme, dynamicColor = false, content = content)
    }
}
