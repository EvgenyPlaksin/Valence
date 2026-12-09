package com.lnight.valence.features.auth.impl.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.filters.SdkSuppress
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 29)
class OnboardingImeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun createMailboxButtonRemainsAboveKeyboard() {
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                OnboardingScreen(
                    state = OnboardingUiState(),
                    onAction = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        composeRule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).performClick()
        composeRule.waitUntil(5_000) {
            ViewCompat
                .getRootWindowInsets(composeRule.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }

        val decorView = composeRule.activity.window.decorView
        val imeInsets = ViewCompat.getRootWindowInsets(decorView) ?: error("IME insets unavailable")
        val keyboardTop = decorView.height - imeInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        val buttonBottom =
            composeRule
                .onNodeWithTag(ONBOARDING_CREATE_BUTTON_TAG)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInWindow
                .bottom
        assertTrue(buttonBottom <= keyboardTop)
    }
}
