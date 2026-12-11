package com.lnight.valence.features.auth.impl.ui

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.impl.R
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
        waitForImeVisibility(true)
        assertKeyboardLayout()

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        waitForImeVisibility(false)
        composeRule.onNodeWithTag(ONBOARDING_EMBLEM_TAG).assertIsDisplayed()
        waitForRestoredDescription()
    }

    private fun assertKeyboardLayout() {
        val keyboardTop = keyboardTop()
        assertEmblemAndHelperFit(keyboardTop)
        assertCreateButtonFits(keyboardTop)
    }

    private fun assertEmblemAndHelperFit(keyboardTop: Int) {
        val fullEmblemSize = with(composeRule.density) { 156.dp.toPx() }
        composeRule.waitUntil(2_000) {
            composeRule
                .onNodeWithTag(ONBOARDING_EMBLEM_TAG)
                .fetchSemanticsNode()
                .boundsInWindow
                .width >= fullEmblemSize * 0.95f
        }
        val emblemBounds =
            composeRule
                .onNodeWithTag(ONBOARDING_EMBLEM_TAG)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInWindow
        val emblemRetainsFullSize =
            emblemBounds.width >= fullEmblemSize * 0.95f && emblemBounds.width <= fullEmblemSize * 1.05f
        assertTrue(
            "The onboarding emblem should keep its full size while the keyboard is visible",
            emblemRetainsFullSize,
        )
        composeRule.onNodeWithTag(ONBOARDING_DESCRIPTION_TAG).assertDoesNotExist()
        val helperBounds =
            composeRule
                .onNodeWithText(
                    composeRule.activity.getString(R.string.onboarding_nickname_supporting_text),
                    useUnmergedTree = true,
                ).fetchSemanticsNode()
                .boundsInWindow
        val twoLineHelperHeight = with(composeRule.density) { 24.dp.toPx() }
        val helperFitsAboveKeyboard =
            helperBounds.height >= twoLineHelperHeight &&
                helperBounds.top >= 0f &&
                helperBounds.bottom <= keyboardTop
        assertTrue(
            "Nickname helper should wrap to two visible lines above the keyboard",
            helperFitsAboveKeyboard,
        )
    }

    private fun assertCreateButtonFits(keyboardTop: Int) {
        val buttonBounds =
            composeRule
                .onNodeWithTag(ONBOARDING_CREATE_BUTTON_TAG)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInWindow
        val minimumButtonHeight = with(composeRule.density) { 56.dp.toPx() }
        val buttonRetainsFullHeight = buttonBounds.height >= minimumButtonHeight
        assertTrue(
            "Create button height ${buttonBounds.height}px must retain its full 56 dp",
            buttonRetainsFullHeight,
        )
        assertTrue(buttonBounds.bottom <= keyboardTop)
    }

    private fun keyboardTop(): Int {
        val decorView = composeRule.activity.window.decorView
        val imeInsets = ViewCompat.getRootWindowInsets(decorView) ?: error("IME insets unavailable")
        return decorView.height - imeInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
    }

    private fun waitForImeVisibility(visible: Boolean) {
        val decorView = composeRule.activity.window.decorView
        composeRule.waitUntil(5_000) {
            ViewCompat
                .getRootWindowInsets(decorView)
                ?.isVisible(WindowInsetsCompat.Type.ime()) == visible
        }
    }

    private fun waitForRestoredDescription() {
        val restoredDescriptionHeight = with(composeRule.density) { 20.dp.toPx() }
        composeRule.waitUntil(2_000) {
            composeRule
                .onNodeWithTag(ONBOARDING_DESCRIPTION_TAG)
                .fetchSemanticsNode()
                .boundsInWindow
                .height >= restoredDescriptionHeight
        }
    }
}
