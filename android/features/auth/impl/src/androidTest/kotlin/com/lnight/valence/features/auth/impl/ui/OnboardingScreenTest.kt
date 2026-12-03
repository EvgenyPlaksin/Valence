package com.lnight.valence.features.auth.impl.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.auth.impl.R
import com.lnight.valence.features.auth.impl.presentation.OnboardingFailure
import com.lnight.valence.features.auth.impl.presentation.OnboardingPhase
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiAction
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun idleStateRendersOnboardingCopyAndNicknameInput() {
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                OnboardingScreen(state = OnboardingUiState(), onAction = {})
            }
        }

        composeRule.onNodeWithText(resourceString(R.string.onboarding_title)).assertIsDisplayed()
        composeRule
            .onNodeWithText(
                resourceString(R.string.onboarding_nickname_label),
            ).assertIsDisplayed()
        composeRule
            .onNodeWithText(
                resourceString(R.string.onboarding_create_mailbox),
            ).assertIsDisplayed()
        composeRule.onNodeWithText(resourceString(R.string.onboarding_footer)).assertIsDisplayed()
        composeRule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).assertIsDisplayed()
    }

    @Test
    fun typingAndClickingDispatchesOnboardingActions() {
        val actions = mutableListOf<OnboardingUiAction>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                OnboardingScreen(state = OnboardingUiState(), onAction = actions::add)
            }
        }

        composeRule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).performTextInput("Alex")
        composeRule.onNodeWithText(resourceString(R.string.onboarding_create_mailbox)).performClick()

        assertEquals(OnboardingUiAction.UpdateNickname("Alex"), actions.first())
        assertEquals(OnboardingUiAction.CreateMailboxClicked, actions.last())
    }

    @Test
    fun createButtonStaysNearBottomWhenContentCanFit() {
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                Box(Modifier.size(width = 360.dp, height = 800.dp)) {
                    OnboardingScreen(state = OnboardingUiState(), onAction = {})
                }
            }
        }

        val buttonTop =
            composeRule
                .onNodeWithTag(ONBOARDING_CREATE_BUTTON_TAG)
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue(buttonTop >= with(composeRule.density) { 620.dp.toPx() })
    }

    @Test
    fun registeringStateShowsProgressAndDisablesRepeatedSubmission() {
        val actions = mutableListOf<OnboardingUiAction>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                OnboardingScreen(
                    state = OnboardingUiState(phase = OnboardingPhase.Registering),
                    onAction = actions::add,
                )
            }
        }

        composeRule
            .onNodeWithText(
                resourceString(R.string.onboarding_generating_keys),
            ).assertIsDisplayed()
        composeRule.onNodeWithTag(ONBOARDING_CREATE_BUTTON_TAG).assertIsNotEnabled().performClick()

        assertEquals(emptyList<OnboardingUiAction>(), actions)
    }

    @Test
    fun errorDismissDispatchesActionAndKeepsNicknameVisible() {
        val actions = mutableListOf<OnboardingUiAction>()
        composeRule.setContent {
            ValenceTheme(dynamicColor = false) {
                OnboardingScreen(
                    state =
                        OnboardingUiState(
                            nickname = "Alex",
                            phase = OnboardingPhase.Error,
                            failure = OnboardingFailure.ConnectionFailed,
                        ),
                    onAction = actions::add,
                )
            }
        }

        composeRule
            .onNodeWithText(
                resourceString(R.string.onboarding_error_connection),
            ).assertIsDisplayed()
        composeRule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Alex")),
        )
        composeRule.onNodeWithTag(ONBOARDING_DISMISS_ERROR_TAG).performClick()

        assertEquals(listOf(OnboardingUiAction.DismissError), actions)
        composeRule.onNodeWithTag(ONBOARDING_NICKNAME_TAG).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("Alex")),
        )
    }

    private fun resourceString(resourceId: Int): String =
        InstrumentationRegistry
            .getInstrumentation()
            .targetContext
            .getString(resourceId)
}
