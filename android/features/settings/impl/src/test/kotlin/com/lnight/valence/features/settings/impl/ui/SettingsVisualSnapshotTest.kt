package com.lnight.valence.features.settings.impl.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.RoborazziRule
import com.github.takahirom.roborazzi.captureRoboImage
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.Contact
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.features.settings.impl.R
import com.lnight.valence.features.settings.impl.presentation.SettingsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-mdpi")
class SettingsVisualSnapshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val roborazziRule = RoborazziRule()

    @Test
    fun settingsHeroRendersInLightTheme() {
        captureSettings(false, AppPreferences(), "settings/hero_light.png")
    }

    @Test
    fun settingsHeroRendersInDarkTheme() {
        captureSettings(true, AppPreferences(), "settings/hero_dark.png")
    }

    @Test
    fun settingsAppearanceWithDynamicColorRendersInLightTheme() {
        captureSettings(
            darkTheme = false,
            preferences = AppPreferences(dynamicColor = true),
            fileName = "settings/appearance_dynamic_light.png",
            scrollToText = "Accent Color",
        )
    }

    @Test
    fun settingsAppearanceWithManualAccentRendersInLightTheme() {
        captureSettings(
            darkTheme = false,
            preferences = AppPreferences(dynamicColor = false, accentKey = AccentKey.RoyalBlue),
            fileName = "settings/appearance_manual_light.png",
            scrollToText = "Accent Color",
        )
    }

    @Test
    fun settingsAppearanceWithManualAccentRendersInDarkTheme() {
        captureSettings(
            darkTheme = true,
            preferences = AppPreferences(dynamicColor = false, accentKey = AccentKey.Violet),
            fileName = "settings/appearance_manual_dark.png",
            scrollToText = "Accent Color",
        )
    }

    @Test
    fun settingsBottomRendersInLightTheme() {
        captureSettings(
            darkTheme = false,
            preferences =
                AppPreferences(
                    dynamicColor = false,
                    accentKey = AccentKey.Teal,
                    appLockEnabled = true,
                    appLockTimeoutMinutes = 1,
                ),
            fileName = "settings/bottom_light.png",
            scrollToText = "Valence v0.1.0 (Build 1) · Zero-Knowledge Relay",
        )
    }

    @Test
    fun settingsBottomRendersInDarkTheme() {
        captureSettings(
            darkTheme = true,
            preferences =
                AppPreferences(
                    dynamicColor = false,
                    accentKey = AccentKey.Teal,
                    appLockEnabled = true,
                    appLockTimeoutMinutes = 1,
                ),
            fileName = "settings/bottom_dark.png",
            scrollToText = "Valence v0.1.0 (Build 1) · Zero-Knowledge Relay",
        )
    }

    @Test
    fun aboutLicensesSheetRendersInLightTheme() {
        captureSettings(
            darkTheme = false,
            preferences = AppPreferences(),
            fileName = "settings/about_light.png",
            aboutVisible = true,
        )
    }

    @Test
    fun aboutLicensesSheetRendersInDarkTheme() {
        captureSettings(
            darkTheme = true,
            preferences = AppPreferences(dynamicColor = false, accentKey = AccentKey.Teal),
            fileName = "settings/about_dark.png",
            aboutVisible = true,
        )
    }

    @Test
    fun lightSnackbarRendersWithTonalColors() {
        captureSettings(
            darkTheme = false,
            preferences = AppPreferences(),
            fileName = "settings/snackbar_light.png",
            showSnackbar = true,
        )
    }

    @Test
    fun darkSnackbarRendersWithTonalColors() {
        captureSettings(
            darkTheme = true,
            preferences = AppPreferences(dynamicColor = false, accentKey = AccentKey.Teal),
            fileName = "settings/snackbar_dark.png",
            showSnackbar = true,
        )
    }

    @Test
    fun blockedContactsSheetRendersInLightTheme() {
        captureSettings(
            darkTheme = false,
            preferences = AppPreferences(),
            fileName = "settings/blocked-contacts_light.png",
            blockedContactsVisible = true,
        )
    }

    @Test
    fun blockedContactsSheetRendersInDarkTheme() {
        captureSettings(
            darkTheme = true,
            preferences = AppPreferences(dynamicColor = false, accentKey = AccentKey.Teal),
            fileName = "settings/blocked-contacts_dark.png",
            blockedContactsVisible = true,
        )
    }

    private fun captureSettings(
        darkTheme: Boolean,
        preferences: AppPreferences,
        fileName: String,
        scrollToText: String? = null,
        aboutVisible: Boolean = false,
        blockedContactsVisible: Boolean = false,
        showSnackbar: Boolean = false,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            val snackbarHostState = remember { SnackbarHostState() }
            val snackbarMessage = stringResource(R.string.settings_invite_copied)
            LaunchedEffect(showSnackbar) {
                if (showSnackbar) snackbarHostState.showSnackbar(snackbarMessage)
            }
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                ValenceTheme(
                    darkTheme = darkTheme,
                    dynamicColor = preferences.dynamicColor,
                    accent = if (preferences.dynamicColor) null else preferences.accentKey.toValenceAccent(),
                ) {
                    SettingsScreen(
                        state =
                            SettingsUiState(
                                mailboxId = MailboxId("mbx_snapshot"),
                                preferences = preferences,
                                inviteLink = "valence://invite/v1?m=mbx_snapshot&d=sample",
                                isLoading = false,
                                isAboutVisible = aboutVisible,
                                isBlockedContactsVisible = blockedContactsVisible,
                                blockedContacts =
                                    if (blockedContactsVisible) {
                                        listOf(
                                            Contact(
                                                id = ContactId("blocked"),
                                                mailboxId = MailboxId("mbx_blocked"),
                                                displayName = "Maya Chen",
                                                createdAtMillis = 1L,
                                                trustState = ContactTrustState.VERIFIED,
                                                blocked = true,
                                            ),
                                        )
                                    } else {
                                        emptyList()
                                    },
                            ),
                        versionName = "0.1.0",
                        versionCode = 1,
                        snackbarHostState = snackbarHostState,
                        onAction = {},
                        onBack = {},
                        onCopyMailboxId = {},
                        onCopyInvite = {},
                        onShareInvite = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        scrollToText?.let { composeRule.onNodeWithText(it).performScrollTo() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(snapshotPath(fileName))
    }

    private fun snapshotPath(fileName: String) = "src/test/snapshots/images/$fileName"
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
