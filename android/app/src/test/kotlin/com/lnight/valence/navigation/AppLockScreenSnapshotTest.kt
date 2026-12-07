package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.ValenceTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class AppLockScreenSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun lockedScreenUsesLightTheme() {
        captureLockScreen(darkTheme = false)
    }

    @Test
    fun lockedScreenUsesDarkTheme() {
        captureLockScreen(darkTheme = true)
    }

    @Test
    fun lockedScreenShowsRecoveryAction() {
        captureLockScreen(
            darkTheme = false,
            error = AppLockError.AuthenticationUnavailable,
            openSecuritySettings = true,
            snapshotName = "recovery_light",
        )
    }

    @Test
    fun lockedScreenUsesSelectedTealAccentInLightTheme() {
        captureLockScreen(
            darkTheme = false,
            accent = ValenceAccent.Teal,
            snapshotName = "teal_light",
        )
    }

    @Test
    fun lockedScreenUsesSelectedTealAccentInDarkTheme() {
        captureLockScreen(
            darkTheme = true,
            accent = ValenceAccent.Teal,
            snapshotName = "teal_dark",
        )
    }

    private fun captureLockScreen(
        darkTheme: Boolean,
        accent: ValenceAccent? = null,
        error: AppLockError? = null,
        openSecuritySettings: Boolean = false,
        snapshotName: String = themeName(darkTheme),
    ) {
        composeRule.mainClock.autoAdvance = false
        val inheritedDensity = composeRule.density
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(inheritedDensity.density, fontScale = 1f)) {
                ValenceTheme(darkTheme = darkTheme, dynamicColor = false, accent = accent) {
                    AppLockScreen(
                        error = error,
                        openSecuritySettings = openSecuritySettings,
                        onUnlock = {},
                        onOpenSecuritySettings = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Valence is locked").assertExists()
        composeRule.onNodeWithText("End-to-end encrypted · Locked").assertExists()
        if (openSecuritySettings) {
            composeRule.onNodeWithText("Open device security settings").assertExists()
        }
        composeRule.onRoot().captureRoboImage("src/test/snapshots/images/app-lock/$snapshotName.png")
    }

    private fun themeName(darkTheme: Boolean) = if (darkTheme) "dark" else "light"
}
