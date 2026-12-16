@file:Suppress("MagicNumber")

package com.lnight.valence.features.settings.impl.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.AccentKey
import com.lnight.valence.core.model.AppPreferences
import com.lnight.valence.core.model.MailboxId
import com.lnight.valence.core.model.NotificationContentMode
import com.lnight.valence.core.model.ThemeMode
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.components.ValenceSnackbarHost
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
    notificationsEnabled: Boolean = true,
    onOpenNotificationSettings: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { ValenceSnackbarHost(snackbarHostState) },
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
            notificationsEnabled = notificationsEnabled,
            onOpenNotificationSettings = onOpenNotificationSettings,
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
    notificationsEnabled: Boolean,
    onOpenNotificationSettings: () -> Unit,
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
            SecurityCard(state, onAction, notificationsEnabled, onOpenNotificationSettings)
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
            sheetState =
                rememberBottomSheetState(
                    initialValue = SheetValue.Hidden,
                    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
                ),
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
            ShareGlyph(Modifier.size(18.dp), MaterialTheme.colorScheme.onPrimary)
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
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val subtitle =
        stringResource(
            when {
                !supportsDynamicColor -> R.string.settings_dynamic_color_requires_android_12
                preferences.dynamicColor -> R.string.settings_dynamic_color_on
                else -> R.string.settings_dynamic_color_off
            },
        )
    SettingRow(
        title = stringResource(R.string.settings_dynamic_color),
        subtitle = subtitle,
    ) {
        Switch(
            checked = preferences.dynamicColor,
            onCheckedChange = { onAction(SettingsUiAction.SetDynamicColor(it)) },
            enabled = supportsDynamicColor,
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
    notificationsEnabled: Boolean,
    onOpenNotificationSettings: () -> Unit,
) {
    SettingsCard {
        SectionTitle(SettingsGlyphKind.Security, stringResource(R.string.settings_security_title))
        AppLockSettings(state.preferences, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        NotificationContentSettings(
            mode = state.preferences.notificationContentMode,
            notificationsEnabled = notificationsEnabled,
            onSelect = { onAction(SettingsUiAction.SelectNotificationContentMode(it)) },
            onOpenNotificationSettings = onOpenNotificationSettings,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        InstantBackgroundDeliverySettings(
            enabled = state.preferences.instantBackgroundDelivery,
            notificationsEnabled = notificationsEnabled,
            onChange = { onAction(SettingsUiAction.SetInstantBackgroundDelivery(it)) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DeliveryKeySettings(state.isRotating, onAction)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        EncryptionStatus()
    }
}

@Composable
private fun InstantBackgroundDeliverySettings(
    enabled: Boolean,
    notificationsEnabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val title = stringResource(R.string.settings_instant_background_delivery_title)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SettingRow(
            title = title,
            subtitle = stringResource(R.string.settings_instant_background_delivery_description),
            leading = { SettingsGlyph(SettingsGlyphKind.Security, Modifier.size(22.dp)) },
        ) {
            Switch(
                checked = enabled,
                onCheckedChange = onChange,
                modifier = Modifier.semantics { contentDescription = title },
            )
        }
        if (!notificationsEnabled) {
            Text(
                stringResource(R.string.settings_background_delivery_notifications_hint),
                modifier = Modifier.padding(start = 32.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun NotificationContentSettings(
    mode: NotificationContentMode,
    notificationsEnabled: Boolean,
    onSelect: (NotificationContentMode) -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.settings_notification_content_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.settings_notification_content_description),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        NotificationContentModeSelector(mode, onSelect)
        if (!notificationsEnabled) {
            NotificationSettingsDisabledHint(onOpenNotificationSettings)
        }
    }
}

@Composable
private fun NotificationContentModeSelector(
    mode: NotificationContentMode,
    onSelect: (NotificationContentMode) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NotificationContentMode.entries.forEach { option ->
            val label =
                stringResource(
                    if (option == NotificationContentMode.HIDDEN_CONTENT) {
                        R.string.settings_notification_hide_details
                    } else {
                        R.string.settings_notification_show_content
                    },
                )
            Surface(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable { onSelect(option) }
                        .semantics {
                            contentDescription = label
                            this.selected = option == mode
                            role = Role.RadioButton
                        },
                color =
                    if (option == mode) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                shape = CircleShape,
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun NotificationSettingsDisabledHint(onOpenNotificationSettings: () -> Unit) {
    Text(
        stringResource(R.string.settings_notifications_disabled_hint),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    TextButton(onClick = onOpenNotificationSettings) {
        Text(stringResource(R.string.settings_open_notification_settings))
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
            SettingsGlyph(
                SettingsGlyphKind.Refresh,
                Modifier.size(18.dp),
                MaterialTheme.colorScheme.onPrimary,
            )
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
                        if (!enabled) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        } else if (minutes == selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
            }
        }
    }
}

@Composable
private fun AboutCard(onClick: () -> Unit) {
    SettingsCard(
        modifier = Modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.settings_licenses_sheet_title), style = MaterialTheme.typography.headlineSmall)
        licenseEntries.forEach { entry ->
            LicenseCard(entry.title, entry.license, entry.body)
        }
    }
}

private data class LicenseEntry(
    val title: Int,
    val license: Int,
    val body: Int,
)

private val licenseEntries =
    listOf(
        LicenseEntry(
            R.string.settings_license_valence_title,
            R.string.settings_license_agpl_badge,
            R.string.settings_license_valence_body,
        ),
        LicenseEntry(
            R.string.settings_license_libsignal_title,
            R.string.settings_license_agpl_badge,
            R.string.settings_license_libsignal_body,
        ),
        LicenseEntry(
            R.string.settings_license_sqlcipher_title,
            R.string.settings_license_bsd_badge,
            R.string.settings_license_sqlcipher_body,
        ),
        LicenseEntry(
            R.string.settings_license_desugar_title,
            R.string.settings_license_gpl_classpath_badge,
            R.string.settings_license_desugar_body,
        ),
        LicenseEntry(
            R.string.settings_license_camerax_title,
            R.string.settings_license_apache_badge,
            R.string.settings_license_camerax_body,
        ),
        LicenseEntry(
            R.string.settings_license_libyuv_title,
            R.string.settings_license_bsd_badge,
            R.string.settings_license_libyuv_body,
        ),
        LicenseEntry(
            R.string.settings_license_workmanager_title,
            R.string.settings_license_apache_badge,
            R.string.settings_license_workmanager_body,
        ),
        LicenseEntry(
            R.string.settings_license_biometric_title,
            R.string.settings_license_apache_badge,
            R.string.settings_license_biometric_body,
        ),
        LicenseEntry(
            R.string.settings_license_material3_title,
            R.string.settings_license_apache_badge,
            R.string.settings_license_material3_body,
        ),
        LicenseEntry(
            R.string.settings_license_material_symbols_title,
            R.string.settings_license_apache_badge,
            R.string.settings_license_material_symbols_body,
        ),
        LicenseEntry(
            R.string.settings_license_third_party_title,
            R.string.settings_license_apache_badge,
            R.string.settings_license_third_party_body,
        ),
    )

@Composable
private fun LicenseCard(
    title: Int,
    license: Int,
    body: Int,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(title),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = stringResource(license),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(stringResource(body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
    BoxWithConstraints(
        modifier = modifier.clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val iconSize = with(LocalDensity.current) { maxWidth.toSp() }
        Text(
            text = kind.ligature,
            color = color,
            fontFamily = MaterialSymbolsRounded,
            fontSize = iconSize,
            lineHeight = iconSize,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun ShareGlyph(
    modifier: Modifier,
    color: Color,
) {
    Canvas(modifier) {
        val strokeWidth = size.minDimension * 0.1f
        val left = Offset(size.width * 0.3f, size.height * 0.5f)
        val upper = Offset(size.width * 0.72f, size.height * 0.26f)
        val lower = Offset(size.width * 0.72f, size.height * 0.74f)
        drawLine(color, left, upper, strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(color, left, lower, strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(color, strokeWidth * 1.5f, left)
        drawCircle(color, strokeWidth * 1.5f, upper)
        drawCircle(color, strokeWidth * 1.5f, lower)
    }
}

private val MaterialSymbolsRounded = FontFamily(Font(R.font.material_symbols_rounded))

private enum class SettingsGlyphKind(
    val ligature: String,
) {
    Back("arrow_back"),
    Forward("chevron_right"),
    Copy("content_copy"),
    Identity("badge"),
    Palette("palette"),
    Security("shield_lock"),
    Encryption("enhanced_encryption"),
    Fingerprint("fingerprint"),
    Key("key"),
    Info("info"),
    Refresh("autorenew"),
    License("gavel"),
    Check("check"),
}

private fun String.abbreviatedMailboxId(): String = if (length > 13) "${take(8)}…${takeLast(4)}" else this
