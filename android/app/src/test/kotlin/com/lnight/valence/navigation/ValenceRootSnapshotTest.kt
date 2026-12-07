package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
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
class ValenceRootSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun brandedLoadingSurfaceRendersInLightTheme() {
        captureLoadingSurface(false, "loading/light.png")
    }

    @Test
    fun brandedLoadingSurfaceRendersInDarkTheme() {
        captureLoadingSurface(true, "loading/dark.png")
    }

    private fun captureLoadingSurface(
        darkTheme: Boolean,
        snapshotPath: String,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                ValenceTheme(darkTheme = darkTheme, dynamicColor = false) {
                    LoadingSurface()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Loading Valence").assertExists()
        composeRule.onRoot().captureRoboImage("src/test/snapshots/images/$snapshotPath")
    }
}
