package com.lnight.valence.core.uitheme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.uitheme.components.ValenceAvatar
import com.lnight.valence.core.uitheme.components.ValenceAvatarBadge
import com.lnight.valence.core.uitheme.components.ValenceAvatarShape
import com.lnight.valence.core.uitheme.components.ValenceConnectionDot
import com.lnight.valence.core.uitheme.components.ValenceConnectionState
import com.lnight.valence.core.uitheme.components.ValenceDigitTile
import com.lnight.valence.core.uitheme.components.ValencePastel
import com.lnight.valence.core.uitheme.components.ValenceTrustPill
import com.lnight.valence.core.uitheme.components.ValenceTrustState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class ValenceVisualSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun logoUsesSelectedAccentPaletteWhenDynamicColorIsDisabled() {
        val selection = mutableStateOf(ThemeSelection(ValenceAccent.ElectricIndigo, darkTheme = false))
        val palette = mutableStateOf<ValenceLogoPalette?>(null)
        composeRule.setContent {
            val current = selection.value
            SnapshotTheme(darkTheme = current.darkTheme, accent = current.accent) {
                val currentPalette = LocalValenceLogoPalette.current
                SideEffect { palette.value = currentPalette }
                LogoSnapshot()
            }
        }

        listOf(
            ThemeSelection(ValenceAccent.ElectricIndigo, darkTheme = false),
            ThemeSelection(ValenceAccent.ElectricIndigo, darkTheme = true),
            ThemeSelection(ValenceAccent.Teal, darkTheme = false),
            ThemeSelection(ValenceAccent.Teal, darkTheme = true),
        ).forEach { current ->
            composeRule.runOnIdle { selection.value = current }
            composeRule
                .onRoot()
                .captureRoboImage(
                    snapshotPath("logo/${current.accent.name.lowercase()}_${current.mode}.png"),
                )
            composeRule.runOnIdle {
                val colorScheme = schemeFromSeed(current.accent.seedHex, current.darkTheme)
                assertEquals(
                    ValenceLogoPalette(colorScheme.primary, colorScheme.primaryContainer, colorScheme.tertiary),
                    palette.value,
                )
                assertEquals(
                    colorScheme.tertiary,
                    palette.value?.link,
                )
            }
        }
    }

    @Test
    fun logoUsesSystemPaletteWhenDynamicColorIsEnabled() {
        val logoPalette = mutableStateOf<ValenceLogoPalette?>(null)
        val systemPalette = mutableStateOf<ValenceLogoPalette?>(null)
        composeRule.setContent {
            ValenceTheme(dynamicColor = true, accent = null) {
                val colorScheme = MaterialTheme.colorScheme
                val currentPalette = LocalValenceLogoPalette.current
                SideEffect {
                    logoPalette.value = currentPalette
                    systemPalette.value =
                        ValenceLogoPalette(colorScheme.primary, colorScheme.primaryContainer, colorScheme.tertiary)
                }
                LogoSnapshot()
            }
        }

        composeRule.runOnIdle {
            assertEquals(systemPalette.value, logoPalette.value)
        }
    }

    @Test
    fun allAccentPalettesRenderInLightAndDarkThemes() {
        val selection = mutableStateOf(ThemeSelection(ValenceAccent.ElectricIndigo, darkTheme = false))
        composeRule.setContent {
            val current = selection.value
            SnapshotTheme(darkTheme = current.darkTheme, accent = current.accent) {
                PaletteSnapshot()
            }
        }

        ValenceAccent.entries.forEach { accent ->
            listOf(false, true).forEach { darkTheme ->
                val current = ThemeSelection(accent, darkTheme)
                composeRule.runOnIdle { selection.value = current }
                composeRule
                    .onRoot()
                    .captureRoboImage(
                        snapshotPath("palette/${accent.name.lowercase()}_${current.mode}.png"),
                    )
            }
        }
    }

    @Test
    fun avatarsRenderEveryShapeAndPastelPair() {
        composeRule.setContent {
            SnapshotTheme {
                AvatarGridSnapshot()
            }
        }

        composeRule.onRoot().captureRoboImage(snapshotPath("avatar/shape_pastel_matrix.png"))
    }

    @Test
    fun avatarBadgesRenderForLightAndDarkThemes() {
        val darkTheme = mutableStateOf(false)
        composeRule.setContent {
            SnapshotTheme(darkTheme = darkTheme.value) {
                AvatarBadgeSnapshot()
            }
        }

        listOf(false, true).forEach { dark ->
            composeRule.runOnIdle { darkTheme.value = dark }
            composeRule
                .onRoot()
                .captureRoboImage(snapshotPath("avatar/badges_${if (dark) "dark" else "light"}.png"))
        }
    }

    @Test
    fun connectionDotsRenderAtAFixedAnimationFrame() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SnapshotTheme {
                ConnectionDotsSnapshot()
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)

        composeRule.onRoot().captureRoboImage(snapshotPath("connection/dots.png"))
    }

    @Test
    fun trustPillsRenderEveryState() {
        composeRule.setContent {
            SnapshotTheme {
                TrustPillsSnapshot()
            }
        }

        composeRule.onRoot().captureRoboImage(snapshotPath("trust/pills.png"))
    }

    @Test
    fun digitTilesRenderNormalAndHighlightedStates() {
        composeRule.setContent {
            SnapshotTheme {
                DigitTilesSnapshot()
            }
        }

        composeRule.onRoot().captureRoboImage(snapshotPath("digit-tile/states.png"))
    }

    private fun snapshotPath(fileName: String) = "src/test/snapshots/images/$fileName"

    private data class ThemeSelection(
        val accent: ValenceAccent,
        val darkTheme: Boolean,
    ) {
        val mode: String
            get() = if (darkTheme) "dark" else "light"
    }
}

@Composable
private fun SnapshotTheme(
    darkTheme: Boolean = false,
    accent: ValenceAccent = ValenceAccent.ElectricIndigo,
    content: @Composable () -> Unit,
) {
    val inheritedDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density = inheritedDensity.density, fontScale = 1f),
    ) {
        ValenceTheme(darkTheme = darkTheme, dynamicColor = false, accent = accent, content = content)
    }
}

@Composable
private fun LogoSnapshot() {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        ValenceLogo(Modifier.size(240.dp))
    }
}

@Composable
private fun PaletteSnapshot() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaletteSwatch(colors.primary)
            PaletteSwatch(colors.primaryContainer)
            PaletteSwatch(colors.secondary)
            PaletteSwatch(colors.secondaryContainer)
            PaletteSwatch(colors.tertiary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaletteSwatch(colors.surface)
            PaletteSwatch(colors.surfaceVariant)
            PaletteSwatch(colors.surfaceContainer)
            PaletteSwatch(colors.surfaceContainerHighest)
            PaletteSwatch(colors.errorContainer)
        }
        ValenceLogo(Modifier.size(112.dp))
    }
}

@Composable
private fun PaletteSwatch(color: Color) {
    Box(
        modifier =
            Modifier
                .size(56.dp)
                .background(color),
    )
}

@Composable
private fun AvatarGridSnapshot() {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ValenceAvatarShape.entries.forEach { shape ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ValencePastel.entries.forEach { pastel ->
                    ValenceAvatar(
                        initials = "V",
                        shape = shape,
                        pastel = pastel,
                        size = 56.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AvatarBadgeSnapshot() {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ValenceAvatar(
            initials = "V",
            pastel = ValencePastel.Mint,
            badge = ValenceAvatarBadge.Verified,
            size = 88.dp,
        )
        ValenceAvatar(
            initials = "V",
            pastel = ValencePastel.Coral,
            badge = ValenceAvatarBadge.Changed,
            size = 88.dp,
        )
    }
}

@Composable
private fun ConnectionDotsSnapshot() {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ValenceConnectionState.entries.forEach { state ->
            ValenceConnectionDot(state)
        }
    }
}

@Composable
private fun TrustPillsSnapshot() {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ValenceTrustState.entries.forEach { state ->
            ValenceTrustPill(state)
        }
    }
}

@Composable
private fun DigitTilesSnapshot() {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ValenceDigitTile(digits = "123")
        ValenceDigitTile(digits = "456", highlighted = true)
    }
}
