package com.lnight.valence.features.settings.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.settings.impl.presentation.SettingsUiAction
import com.lnight.valence.features.settings.impl.presentation.SettingsUiState
import kotlinx.coroutines.delay
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.nio.file.Files
import java.nio.file.Paths

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class SettingsMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recordsAccentColorSwitchGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val gif = Paths.get("build/outputs/roborazzi/settings_accent_color_switch.gif")
        Files.createDirectories(gif.parent)
        val state =
            mutableStateOf(
                SettingsUiState(
                    mailboxId = MailboxId("mbx_snapshot"),
                    preferences = AppPreferences(dynamicColor = true),
                    inviteLink = "valence://invite/v1?m=mbx_snapshot&d=sample",
                    isLoading = false,
                ),
            )
        composeRule.setContent { SettingsMotionContent(state) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Accent Color").performScrollTo()
        composeRule.waitForIdle()

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            composeRule.onNodeWithContentDescription("Royal Blue accent").performClick()
            delay(600L)
            composeRule.onNodeWithContentDescription("Rose accent").performClick()
            delay(600L)
        }

        assertTrue("Settings GIF was not recorded", gif.toFile().isFile)
    }
}

@Composable
private fun SettingsMotionContent(state: MutableState<SettingsUiState>) {
    val density = LocalDensity.current
    val preferences = state.value.preferences
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        ValenceTheme(
            darkTheme = false,
            dynamicColor = preferences.dynamicColor,
            accent = if (preferences.dynamicColor) null else preferences.accentKey.toValenceAccent(),
        ) {
            SettingsScreen(
                state = state.value,
                versionName = "0.1.0",
                versionCode = 1,
                snackbarHostState = remember { SnackbarHostState() },
                onAction = { action ->
                    if (action is SettingsUiAction.SelectAccent) {
                        state.value =
                            state.value.copy(
                                preferences =
                                    state.value.preferences.copy(
                                        dynamicColor = false,
                                        accentKey = action.accent,
                                    ),
                            )
                    }
                },
                onBack = {},
                onCopyMailboxId = {},
                onCopyInvite = {},
                onShareInvite = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun AccentKey.toValenceAccent(): ValenceAccent =
    when (this) {
        AccentKey.ElectricIndigo -> ValenceAccent.ElectricIndigo
        AccentKey.RoyalBlue -> ValenceAccent.RoyalBlue
        AccentKey.Violet -> ValenceAccent.Violet
        AccentKey.Teal -> ValenceAccent.Teal
        AccentKey.Emerald -> ValenceAccent.Emerald
        AccentKey.Rose -> ValenceAccent.Rose
        AccentKey.Amber -> ValenceAccent.Amber
    }
