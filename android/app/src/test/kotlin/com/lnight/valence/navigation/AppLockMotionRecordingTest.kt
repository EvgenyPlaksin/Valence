package com.lnight.valence.navigation

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoboVideoOptions
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.recordRoboVideo
import com.lnight.valence.core.uitheme.ValenceTheme
import kotlinx.coroutines.delay
import org.junit.Assert.assertFalse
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
@Config(application = Application::class, sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class AppLockMotionRecordingTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun recordsAppLockEmblemGifWhenOptedIn() {
        assumeTrue(java.lang.Boolean.getBoolean("valence.animation.record"))
        val gif = Paths.get("build/outputs/roborazzi/app_lock_emblem.gif")
        Files.createDirectories(gif.parent)
        Files.deleteIfExists(gif)
        composeRule.mainClock.autoAdvance = false
        val inheritedDensity = composeRule.density
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(inheritedDensity.density, fontScale = 1f)) {
                ValenceTheme(darkTheme = false, dynamicColor = false) {
                    AppLockScreen(
                        error = null,
                        openSecuritySettings = false,
                        onUnlock = {},
                        onOpenSecuritySettings = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val initialFrame = composeRule.onRoot().captureToImage().asAndroidBitmap()
        composeRule.mainClock.advanceTimeBy(500L, ignoreFrameDuration = true)
        val animatedFrame = composeRule.onRoot().captureToImage().asAndroidBitmap()
        assertFalse("App Lock emblem did not animate with the Compose test clock", initialFrame.sameAs(animatedFrame))

        composeRule.onRoot().recordRoboVideo(
            composeRule = composeRule,
            filePath = gif.toAbsolutePath().toString(),
            videoOptions = RoboVideoOptions(fps = 20, settleTimeoutMillis = 0),
        ) {
            delay(2_500L)
        }
        assertTrue("App Lock GIF was not recorded at ${gif.toAbsolutePath()}", gif.toFile().isFile)
    }
}
