package com.lnight.valence.features.auth.impl.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.impl.presentation.OnboardingPhase
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiAction
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiState
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class OnboardingMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recordsOnboardingButtonMorphGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val state = mutableStateOf(OnboardingUiState())
        composeRule.setContent {
            OnboardingMotionTheme {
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
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/onboarding_button_morph.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule.onNodeWithTag(ONBOARDING_CREATE_BUTTON_TAG).performClick()
            delay(700L)
        }
    }

    @Test
    fun recordsOnboardingKeyboardCompactGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        composeRule.setContent {
            OnboardingMotionTheme {
                OnboardingScreen(
                    state = OnboardingUiState(),
                    onAction = {},
                    modifier = Modifier,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = "build/outputs/roborazzi/onboarding_keyboard_compact.gif",
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).performClick()
            delay(700L)
        }
    }
}

@androidx.compose.runtime.Composable
private fun OnboardingMotionTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(darkTheme = false, dynamicColor = false, content = content)
    }
}
