@file:Suppress("MagicNumber")

package com.lnight.valence.features.settings.impl.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.ThemeMode
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.features.settings.impl.R
import com.lnight.valence.features.settings.impl.presentation.SettingsError
import com.lnight.valence.features.settings.impl.presentation.SettingsUiAction
import com.lnight.valence.features.settings.impl.presentation.SettingsUiState
import android.graphics.Color as AndroidColor

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun SettingsScreen(
    state: SettingsUiState,
    versionName: String,
    versionCode: Int,
    snackbarHostState: SnackbarHostState,
    onAction: (SettingsUiAction) -> Unit,
    onBack: () -> Unit,
    onCopyMailboxId: (String) -> Unit,
    onCopyInvite: (String) -> Unit,
    onShareInvite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { contentPadding ->
        SettingsPage(
            modifier = Modifier.fillMaxSize().padding(contentPadding),
            state = state,
            versionName = versionName,
            versionCode = versionCode,
            onAction = onAction,
            onBack = onBack,
            onCopyMailboxId = onCopyMailboxId,
            onCopyInvite = onCopyInvite,
            onShareInvite = onShareInvite,
        )
    }
    SettingsOverlays(state, onAction)
}

@Composable
private fun SettingsPage(
    modifier: Modifier,
    state: SettingsUiState,
    versionName: String,
    versionCode: Int,
    onAction: (SettingsUiAction) -> Unit,
    onBack: () -> Unit,
    onCopyMailboxId: (String) -> Unit,
    onCopyInvite: (String) -> Unit,
    onShareInvite: (String) -> Unit,
) {
    Column(modifier) {
        SettingsHeader(onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IdentityCard(
                mailbox = state.mailboxId,
                preferences = state.preferences,
                inviteLink = state.inviteLink,
                onAction = onAction,
                onCopyMailboxId = onCopyMailboxId,
                onCopyInvite = onCopyInvite,
                onShareInvite = onShareInvite,
            )
            AppearanceCard(state.preferences, onAction)
            SecurityCard(state, onAction)
            AboutCard(onClick = { onAction(SettingsUiAction.ShowAbout) })
            VersionFooter(versionName, versionCode)
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SettingsHeader(onBack: () -> Unit) {
    val backDescription = stringResource(R.string.settings_back)
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.IconButton(
            onClick = onBack,
            modifier =
                Modifier.semantics {
                    contentDescription = backDescription
                    role = Role.Button
                },
        ) {
            SettingsGlyph(SettingsGlyphKind.Back, Modifier.size(24.dp))
        }
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun VersionFooter(
    versionName: String,
    versionCode: Int,
) {
    Text(
        text = stringResource(R.string.settings_version_footer, versionName, versionCode),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 14.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.labelSmall,
        textAlign = TextAlign.Center,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SettingsOverlays(
    state: SettingsUiState,
    onAction: (SettingsUiAction) -> Unit,
) {
    if (state.isRotateConfirmationVisible) {
        AlertDialog(
            onDismissRequest = { onAction(SettingsUiAction.DismissRotateConfirmation) },
            title = { Text(stringResource(R.string.settings_rotate_confirm_title)) },
            text = { Text(stringResource(R.string.settings_rotate_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = { onAction(SettingsUiAction.ConfirmRotateDeliveryKey) },
                    enabled = !state.isRotating,
                ) {
                    Text(stringResource(R.string.settings_rotate_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(SettingsUiAction.DismissRotateConfirmation) }) {
                    Text(stringResource(R.string.settings_rotate_cancel))
                }
            },
        )
    }

    if (state.isAboutVisible) {
        ModalBottomSheet(
            onDismissRequest = { onAction(SettingsUiAction.DismissAbout) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            LicensesSheet()
        }
    }
}

@Composable
private fun IdentityCard(
    mailbox: MailboxId?,
    preferences: AppPreferences,
    inviteLink: String?,
    onAction: (SettingsUiAction) -> Unit,
    onCopyMailboxId: (String) -> Unit,
    onCopyInvite: (String) -> Unit,
    onShareInvite: (String) -> Unit,
) {
    SettingsCard {
        SectionTitle(SettingsGlyphKind.Identity, stringResource(R.string.settings_identity_title))
        NicknameField(preferences.nickname.orEmpty()) { onAction(SettingsUiAction.UpdateNickname(it)) }
        mailbox?.let { MailboxPill(it, onCopyMailboxId) }
        InviteContent(inviteLink)
        InviteActions(inviteLink, onCopyInvite, onShareInvite)
    }
}

@Composable
private fun NicknameField(
    nickname: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = nickname,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.settings_display_nickname)) },
        placeholder = { Text(stringResource(R.string.settings_nickname_hint)) },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    )
}

@Composable
private fun MailboxPill(
    mailbox: MailboxId,
    onCopy: (String) -> Unit,
) {
    val description = stringResource(R.string.settings_mailbox_id_accessibility, mailbox.value)
    Surface(
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable { onCopy(mailbox.value) }
                .semantics {
                    contentDescription = description
                    role = Role.Button
                },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = mailbox.value.abbreviatedMailboxId(),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )
            SettingsGlyph(SettingsGlyphKind.Copy, Modifier.size(16.dp))
        }
    }
}

@Composable
private fun InviteContent(inviteLink: String?) {
    if (inviteLink == null) {
        InviteLoadingIndicator()
        return
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        InviteQrCode(
            invite = inviteLink,
            modifier =
                Modifier
                    .size(252.dp)
                    .border(6.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), RoundedCornerShape(30.dp))
                    .padding(6.dp),
        )
    }
    InviteLinkBox(inviteLink)
}

@Composable
private fun InviteLoadingIndicator() {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFFF7F5FF)),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun InviteLinkBox(inviteLink: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        SelectionContainer {
            Text(
                text = inviteLink,
                modifier = Modifier.fillMaxWidth().padding(13.dp),
                color = MaterialTheme.colorScheme.primary,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun InviteActions(
    inviteLink: String?,
    onCopyInvite: (String) -> Unit,
    onShareInvite: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { inviteLink?.let(onCopyInvite) },
            enabled = inviteLink != null,
            modifier = Modifier.weight(1f),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
        ) {
            SettingsGlyph(SettingsGlyphKind.Copy, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_copy_link))
        }
        Button(
            onClick = { inviteLink?.let(onShareInvite) },
            enabled = inviteLink != null,
            modifier = Modifier.weight(1f),
        ) {
            SettingsGlyph(SettingsGlyphKind.Share, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_share))
        }
    }
}

@Composable
private fun AppearanceCard(
    preferences: AppPreferences,
    onAction: (SettingsUiAction) -> Unit,
) {
    SettingsCard {
        SectionTitle(SettingsGlyphKind.Palette, stringResource(R.string.settings_appearance_title))
        DynamicColorSetting(preferences, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AccentColorSetting(preferences, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ThemeSelector(preferences.themeMode, onAction)
    }
}

@Composable
private fun DynamicColorSetting(
    preferences: AppPreferences,
    onAction: (SettingsUiAction) -> Unit,
) {
    val subtitle =
        stringResource(
            if (preferences.dynamicColor) {
                R.string.settings_dynamic_color_on
            } else {
                R.string.settings_dynamic_color_off
            },
        )
    SettingRow(
        title = stringResource(R.string.settings_dynamic_color),
        subtitle = subtitle,
    ) {
        Switch(
            checked = preferences.dynamicColor,
            onCheckedChange = { onAction(SettingsUiAction.SetDynamicColor(it)) },
        )
    }
}

@Composable
private fun AccentColorSetting(
    preferences: AppPreferences,
    onAction: (SettingsUiAction) -> Unit,
) {
    val hint =
        stringResource(
            if (preferences.dynamicColor) {
                R.string.settings_accent_dynamic_hint
            } else {
                R.string.settings_accent_applied_hint
            },
        )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(stringResource(R.string.settings_accent_color), style = MaterialTheme.typography.titleSmall)
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentKey.entries.forEach { accent ->
                AccentSwatch(
                    accent = accent,
                    selected = accent == preferences.accentKey,
                    onClick = { onAction(SettingsUiAction.SelectAccent(accent)) },
                )
            }
        }
    }
}

@Composable
private fun ThemeSelector(
    themeMode: ThemeMode,
    onAction: (SettingsUiAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThemeMode.entries.forEach { mode -> ThemeOption(mode, mode == themeMode, onAction, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ThemeOption(
    mode: ThemeMode,
    selected: Boolean,
    onAction: (SettingsUiAction) -> Unit,
    modifier: Modifier,
) {
    val label =
        when (mode) {
            ThemeMode.System -> stringResource(R.string.settings_theme_system)
            ThemeMode.Dark -> stringResource(R.string.settings_theme_dark)
            ThemeMode.Light -> stringResource(R.string.settings_theme_light)
        }
    Surface(
        modifier =
            modifier
                .clip(CircleShape)
                .clickable { onAction(SettingsUiAction.SelectTheme(mode)) }
                .semantics {
                    this.selected = selected
                    role = Role.RadioButton
                },
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        shape = CircleShape,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(vertical = 10.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AccentSwatch(
    accent: AccentKey,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = accent.displayName()
    val color = Color(AndroidColor.parseColor(accent.seedHex()))
    Box(
        modifier =
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = label
                    role = Role.RadioButton
                    this.selected = selected
                }.background(color)
                .padding(if (selected) 3.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.82f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SettingsGlyph(SettingsGlyphKind.Check, Modifier.size(17.dp), Color.White)
            }
        }
    }
}

@Composable
private fun AccentKey.displayName(): String =
    when (this) {
        AccentKey.ElectricIndigo -> stringResource(R.string.settings_accent_electric_indigo)
        AccentKey.RoyalBlue -> stringResource(R.string.settings_accent_royal_blue)
        AccentKey.Violet -> stringResource(R.string.settings_accent_violet)
        AccentKey.Teal -> stringResource(R.string.settings_accent_teal)
        AccentKey.Emerald -> stringResource(R.string.settings_accent_emerald)
        AccentKey.Rose -> stringResource(R.string.settings_accent_rose)
        AccentKey.Amber -> stringResource(R.string.settings_accent_amber)
    }

private fun AccentKey.seedHex(): String =
    when (this) {
        AccentKey.ElectricIndigo -> ValenceAccent.ElectricIndigo.seedHex
        AccentKey.RoyalBlue -> ValenceAccent.RoyalBlue.seedHex
        AccentKey.Violet -> ValenceAccent.Violet.seedHex
        AccentKey.Teal -> ValenceAccent.Teal.seedHex
        AccentKey.Emerald -> ValenceAccent.Emerald.seedHex
        AccentKey.Rose -> ValenceAccent.Rose.seedHex
        AccentKey.Amber -> ValenceAccent.Amber.seedHex
    }

@Composable
private fun SecurityCard(
    state: SettingsUiState,
    onAction: (SettingsUiAction) -> Unit,
) {
    SettingsCard {
        SectionTitle(SettingsGlyphKind.Security, stringResource(R.string.settings_security_title))
        AppLockSettings(state.preferences, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DeliveryKeySettings(state.isRotating, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        EncryptionStatus()
    }
}

@Composable
private fun AppLockSettings(
    preferences: AppPreferences,
    onAction: (SettingsUiAction) -> Unit,
) {
    SettingRow(
        title = stringResource(R.string.settings_app_lock),
        subtitle = stringResource(R.string.settings_app_lock_description),
        leading = { SettingsGlyph(SettingsGlyphKind.Fingerprint, Modifier.size(22.dp)) },
    ) {
        Switch(
            checked = preferences.appLockEnabled,
            onCheckedChange = { onAction(SettingsUiAction.SetAppLock(it)) },
        )
    }
    TimeoutSelector(
        selected = preferences.appLockTimeoutMinutes,
        enabled = preferences.appLockEnabled,
        onSelect = { onAction(SettingsUiAction.SetAppLockTimeout(it)) },
    )
}

@Composable
private fun DeliveryKeySettings(
    isRotating: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    SettingRow(
        title = stringResource(R.string.settings_rotate_title),
        leading = { SettingsGlyph(SettingsGlyphKind.Key, Modifier.size(22.dp)) },
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            SettingsGlyph(SettingsGlyphKind.Info, Modifier.size(20.dp))
            Text(
                text = stringResource(R.string.settings_rotate_explainer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    DeliveryKeyButton(isRotating, onAction)
}

@Composable
private fun DeliveryKeyButton(
    isRotating: Boolean,
    onAction: (SettingsUiAction) -> Unit,
) {
    Button(
        onClick = { onAction(SettingsUiAction.ShowRotateConfirmation) },
        enabled = !isRotating,
    ) {
        if (isRotating) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_rotating))
        } else {
            SettingsGlyph(SettingsGlyphKind.Refresh, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.settings_rotate_button))
        }
    }
}

@Composable
private fun EncryptionStatus() {
    SettingRow(
        title = stringResource(R.string.settings_encryption_status),
        leading = { SettingsGlyph(SettingsGlyphKind.Encryption, Modifier.size(22.dp)) },
    ) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = CircleShape,
        ) {
            Text(
                stringResource(R.string.settings_encryption_active),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TimeoutSelector(
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    val labels =
        listOf(
            0 to stringResource(R.string.settings_timeout_immediately),
            1 to stringResource(R.string.settings_timeout_one_minute),
            5 to stringResource(R.string.settings_timeout_five_minutes),
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEach { (minutes, label) ->
            Surface(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable(enabled = enabled) { onSelect(minutes) }
                        .semantics {
                            this.selected = minutes == selected
                            role = Role.RadioButton
                        },
                color =
                    if (minutes == selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                shape = CircleShape,
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(vertical = 9.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color =
                        if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        },
                )
            }
        }
    }
}

@Composable
private fun AboutCard(onClick: () -> Unit) {
    SettingsCard(
        modifier = Modifier.clickable(onClick = onClick),
        contentPadding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsGlyph(SettingsGlyphKind.License, Modifier.size(23.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.settings_about_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.settings_about_summary),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SettingsGlyph(SettingsGlyphKind.Forward, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LicensesSheet() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.settings_licenses_sheet_title), style = MaterialTheme.typography.headlineSmall)
        LicenseEntry(R.string.settings_license_valence_title, R.string.settings_license_valence_body)
        LicenseEntry(R.string.settings_license_libsignal_title, R.string.settings_license_libsignal_body)
        LicenseEntry(R.string.settings_license_sqlcipher_title, R.string.settings_license_sqlcipher_body)
        LicenseEntry(R.string.settings_license_camerax_title, R.string.settings_license_camerax_body)
        LicenseEntry(R.string.settings_license_libyuv_title, R.string.settings_license_libyuv_body)
        LicenseEntry(R.string.settings_license_third_party_title, R.string.settings_license_third_party_body)
    }
}

@Composable
private fun LicenseEntry(
    title: Int,
    body: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(stringResource(body), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.ui.unit.Dp = 18.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(15.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionTitle(
    glyph: SettingsGlyphKind,
    title: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingsGlyph(glyph, Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            subtitle?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        trailing()
    }
}

@Composable
private fun SettingsGlyph(
    kind: SettingsGlyphKind,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    androidx.compose.foundation.Canvas(modifier) {
        drawSettingsGlyph(kind, color)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSettingsGlyph(
    kind: SettingsGlyphKind,
    color: Color,
) {
    val strokeWidth = size.minDimension * 0.095f
    when (kind) {
        SettingsGlyphKind.Back -> drawArrow(color, strokeWidth, forward = false)

        SettingsGlyphKind.Forward -> drawArrow(color, strokeWidth, forward = true)

        SettingsGlyphKind.Copy -> drawCopyGlyph(color, strokeWidth)

        SettingsGlyphKind.Share -> drawShareGlyph(color, strokeWidth)

        SettingsGlyphKind.Identity -> drawIdentityGlyph(color, strokeWidth)

        SettingsGlyphKind.Palette -> drawPaletteGlyph(color, strokeWidth)

        SettingsGlyphKind.Security,
        SettingsGlyphKind.Encryption,
        -> drawLockGlyph(color, strokeWidth)

        SettingsGlyphKind.Fingerprint -> drawFingerprintGlyph(color, strokeWidth)

        SettingsGlyphKind.Key -> drawKeyGlyph(color, strokeWidth)

        SettingsGlyphKind.Info -> drawInfoGlyph(color, strokeWidth)

        SettingsGlyphKind.Refresh -> drawRefreshGlyph(color, strokeWidth)

        SettingsGlyphKind.License -> drawLicenseGlyph(color, strokeWidth)

        SettingsGlyphKind.Check -> drawCheckGlyph(color, strokeWidth)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArrow(
    color: Color,
    strokeWidth: Float,
    forward: Boolean,
) {
    val middle = Offset(size.width / 2, size.height / 2)
    val edgeX = if (forward) size.width * 0.8f else size.width * 0.2f
    val headX = if (forward) size.width * 0.52f else size.width * 0.48f
    val tailX = if (forward) size.width * 0.2f else size.width * 0.8f
    drawLine(color, Offset(tailX, middle.y), Offset(edgeX, middle.y), strokeWidth, cap = StrokeCap.Round)
    drawLine(color, Offset(edgeX, middle.y), Offset(headX, size.height * 0.2f), strokeWidth, cap = StrokeCap.Round)
    drawLine(color, Offset(edgeX, middle.y), Offset(headX, size.height * 0.8f), strokeWidth, cap = StrokeCap.Round)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCopyGlyph(
    color: Color,
    strokeWidth: Float,
) {
    val glyphSize =
        androidx.compose.ui.geometry
            .Size(size.width * 0.47f, size.height * 0.53f)
    val corner =
        androidx.compose.ui.geometry
            .CornerRadius(strokeWidth * 2)
    drawRoundRect(color, Offset(size.width * 0.33f, size.height * 0.2f), glyphSize, corner, style = Stroke(strokeWidth))
    drawRoundRect(color, Offset(size.width * 0.2f, size.height * 0.33f), glyphSize, corner, style = Stroke(strokeWidth))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawShareGlyph(
    color: Color,
    strokeWidth: Float,
) {
    val center = Offset(size.width * 0.32f, size.height * 0.5f)
    val radius = strokeWidth * 2.2f
    drawLine(color, center, Offset(size.width * 0.68f, size.height * 0.2f), strokeWidth)
    drawLine(color, center, Offset(size.width * 0.68f, size.height * 0.8f), strokeWidth)
    drawCircle(color, radius, Offset(size.width * 0.25f, size.height * 0.5f))
    drawCircle(color, radius, Offset(size.width * 0.74f, size.height * 0.2f))
    drawCircle(color, radius, Offset(size.width * 0.74f, size.height * 0.8f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIdentityGlyph(
    color: Color,
    strokeWidth: Float,
) {
    val left = size.width * 0.2f
    val top = size.height * 0.2f
    drawRoundRect(
        color,
        Offset(left, top),
        androidx.compose.ui.geometry
            .Size(size.width * 0.6f, size.height * 0.6f),
        androidx.compose.ui.geometry
            .CornerRadius(strokeWidth * 2),
        style = Stroke(strokeWidth),
    )
    drawCircle(color, size.minDimension * 0.12f, Offset(size.width / 2, size.height * 0.42f))
    drawArc(
        color,
        205f,
        130f,
        false,
        Offset(size.width * 0.32f, size.height * 0.48f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.36f, size.height * 0.28f),
        style = Stroke(strokeWidth),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPaletteGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawCircle(
        color,
        size.minDimension * 0.34f,
        Offset(size.width * 0.48f, size.height * 0.52f),
        style = Stroke(strokeWidth),
    )
    drawCircle(color, strokeWidth * 1.6f, Offset(size.width * 0.33f, size.height * 0.43f))
    drawCircle(color, strokeWidth * 1.6f, Offset(size.width * 0.48f, size.height * 0.32f))
    drawCircle(color, strokeWidth * 1.6f, Offset(size.width * 0.65f, size.height * 0.43f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLockGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawRoundRect(
        color,
        Offset(size.width * 0.25f, size.height * 0.4f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.5f, size.height * 0.42f),
        androidx.compose.ui.geometry
            .CornerRadius(strokeWidth * 2),
        style = Stroke(strokeWidth),
    )
    drawArc(
        color,
        180f,
        180f,
        false,
        Offset(size.width * 0.34f, size.height * 0.2f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.32f, size.height * 0.5f),
        style = Stroke(strokeWidth),
    )
    drawCircle(color, strokeWidth, Offset(size.width * 0.5f, size.height * 0.58f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFingerprintGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawArc(
        color,
        180f,
        180f,
        false,
        Offset(size.width * 0.2f, size.height * 0.2f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.6f, size.height * 0.6f),
        style = Stroke(strokeWidth),
    )
    drawArc(
        color,
        190f,
        160f,
        false,
        Offset(size.width * 0.3f, size.height * 0.33f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.4f, size.height * 0.5f),
        style = Stroke(strokeWidth),
    )
    drawArc(
        color,
        200f,
        140f,
        false,
        Offset(size.width * 0.4f, size.height * 0.4f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.2f, size.height * 0.4f),
        style = Stroke(strokeWidth),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKeyGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawCircle(
        color,
        size.minDimension * 0.18f,
        Offset(size.width * 0.3f, size.height * 0.5f),
        style = Stroke(strokeWidth),
    )
    drawLine(
        color,
        Offset(size.width * 0.48f, size.height * 0.5f),
        Offset(size.width * 0.8f, size.height * 0.5f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * 0.67f, size.height * 0.5f),
        Offset(size.width * 0.67f, size.height * 0.65f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * 0.77f, size.height * 0.5f),
        Offset(size.width * 0.77f, size.height * 0.62f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawInfoGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawCircle(color, size.minDimension * 0.38f, Offset(size.width / 2, size.height / 2), style = Stroke(strokeWidth))
    drawCircle(color, strokeWidth, Offset(size.width / 2, size.height * 0.35f))
    drawLine(
        color,
        Offset(size.width / 2, size.height * 0.47f),
        Offset(size.width / 2, size.height * 0.69f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRefreshGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawArc(
        color,
        35f,
        285f,
        false,
        Offset(size.width * 0.2f, size.height * 0.2f),
        androidx.compose.ui.geometry
            .Size(size.width * 0.6f, size.height * 0.6f),
        style = Stroke(strokeWidth, cap = StrokeCap.Round),
    )
    drawLine(
        color,
        Offset(size.width * 0.72f, size.height * 0.2f),
        Offset(size.width * 0.8f, size.height * 0.35f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLicenseGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawLine(
        color,
        Offset(size.width * 0.25f, size.height * 0.75f),
        Offset(size.width * 0.75f, size.height * 0.25f),
        strokeWidth * 1.4f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * 0.23f, size.height * 0.78f),
        Offset(size.width * 0.42f, size.height * 0.78f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * 0.58f, size.height * 0.22f),
        Offset(size.width * 0.78f, size.height * 0.42f),
        strokeWidth,
        cap = StrokeCap.Round,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCheckGlyph(
    color: Color,
    strokeWidth: Float,
) {
    drawLine(
        color,
        Offset(size.width * 0.22f, size.height * 0.53f),
        Offset(size.width * 0.43f, size.height * 0.73f),
        strokeWidth * 1.4f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color,
        Offset(size.width * 0.43f, size.height * 0.73f),
        Offset(size.width * 0.8f, size.height * 0.28f),
        strokeWidth * 1.4f,
        cap = StrokeCap.Round,
    )
}

private enum class SettingsGlyphKind {
    Back,
    Forward,
    Copy,
    Share,
    Identity,
    Palette,
    Security,
    Encryption,
    Fingerprint,
    Key,
    Info,
    Refresh,
    License,
    Check,
}

private fun String.abbreviatedMailboxId(): String = if (length > 13) "${take(8)}…${takeLast(4)}" else this
