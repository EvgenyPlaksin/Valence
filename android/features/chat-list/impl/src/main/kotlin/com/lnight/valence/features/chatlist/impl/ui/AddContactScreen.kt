@file:Suppress("MagicNumber")

package com.lnight.valence.features.chatlist.impl.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.ContactInvitePreview
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.components.ValenceContactEmblem
import com.lnight.valence.core.uitheme.components.valenceAvatarStyle
import com.lnight.valence.features.chatlist.api.AddContactDestination
import com.lnight.valence.features.chatlist.api.AddContactNavigator
import com.lnight.valence.features.chatlist.api.AddContactTab
import com.lnight.valence.features.chatlist.impl.R
import com.lnight.valence.features.chatlist.impl.presentation.AddContactError
import com.lnight.valence.features.chatlist.impl.presentation.AddContactUiAction
import com.lnight.valence.features.chatlist.impl.presentation.AddContactUiState
import com.lnight.valence.features.chatlist.impl.presentation.CameraFailure
import com.lnight.valence.features.chatlist.impl.presentation.CameraPermissionState
import com.lnight.valence.features.chatlist.impl.presentation.InviteValidation
import com.lnight.valence.features.conversation.api.ConversationDestination
import com.lnight.valence.features.conversation.api.ConversationNavigator
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

@Composable
fun AddContactScreen(
    state: AddContactUiState,
    onAction: (AddContactUiAction) -> Unit,
    onRequestCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccessibleIconButton(
                icon = FeatureIcon.Back,
                description = stringResource(R.string.add_contact_back),
                onClick = { onAction(AddContactUiAction.Done) },
            )
            Text(
                text = stringResource(R.string.add_contact_title),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.22).sp,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (state.importedContactId != null) {
            ImportConfirmation(state, onAction)
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AddContactTabs(state.selectedTab, onAction)
                when (state.selectedTab) {
                    AddContactTab.Scan -> {
                        CameraPane(state, onAction, onRequestCamera)
                    }

                    AddContactTab.Paste -> {
                        PastePane(state, onAction)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddContactTabs(
    selectedTab: AddContactTab,
    onAction: (AddContactUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tabs =
        listOf(
            AddContactTab.Scan to stringResource(R.string.add_contact_scan_tab),
            AddContactTab.Paste to stringResource(R.string.add_contact_paste_tab),
        )
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(colors.surfaceContainerHighest)
                .padding(4.dp),
    ) {
        val tabWidth = (maxWidth - 2.dp) / 2
        val indicatorOffset by animateDpAsState(
            targetValue = if (selectedTab == AddContactTab.Paste) tabWidth + 2.dp else 0.dp,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
            label = "add-contact-tab-indicator",
        )
        Box(
            modifier =
                Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            tabs.forEach { (tab, label) ->
                val selected = selectedTab == tab
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable { onAction(AddContactUiAction.SelectTab(tab)) }
                            .semantics {
                                role = Role.Tab
                                this.selected = selected
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPane(
    state: AddContactUiState,
    onAction: (AddContactUiAction) -> Unit,
    onRequestCamera: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (state.cameraPermission == CameraPermissionState.Granted && state.cameraFailure == null) {
        val viewfinderDescription = stringResource(R.string.add_contact_camera_viewfinder)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .semantics { contentDescription = viewfinderDescription },
        ) {
            CameraScanner(
                torchEnabled = state.torchEnabled && state.torchAvailable,
                onTorchAvailabilityChanged = {
                    onAction(AddContactUiAction.TorchAvailabilityChanged(it))
                },
                onQrCodeDetected = { onAction(AddContactUiAction.QrCodeDetected(it)) },
                onUnavailable = { onAction(AddContactUiAction.CameraUnavailable) },
                modifier = Modifier.fillMaxSize(),
            )
            CameraViewfinderOverlay(
                torchAvailable = state.torchAvailable,
                torchEnabled = state.torchEnabled && state.torchAvailable,
                onTorchClick = { onAction(AddContactUiAction.ToggleTorch) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        CameraPermissionPanel(
            permissionState = state.cameraPermission,
            cameraFailure = state.cameraFailure,
            onRequestCamera = onRequestCamera,
        )
    }
    Text(
        text = stringResource(R.string.add_contact_scan_instructions),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp),
    )
}

@Composable
private fun CameraPermissionPanel(
    permissionState: CameraPermissionState,
    cameraFailure: CameraFailure?,
    onRequestCamera: () -> Unit,
) {
    val text =
        when {
            cameraFailure == CameraFailure.Unavailable -> stringResource(R.string.add_contact_camera_unavailable)
            permissionState == CameraPermissionState.Denied -> stringResource(R.string.add_contact_camera_denied)
            else -> stringResource(R.string.add_contact_camera_permission_rationale)
        }
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(440.dp)
                .clip(RoundedCornerShape(28.dp)),
    ) {
        CameraPreviewBackground(Modifier.fillMaxSize())
        ViewfinderCorners(Modifier.align(Alignment.Center).size(210.dp))
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.88f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 16.dp),
        )
        Button(
            onClick = onRequestCamera,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
        ) {
            Text(
                text =
                    stringResource(
                        if (permissionState == CameraPermissionState.Denied) {
                            R.string.add_contact_camera_retry
                        } else {
                            R.string.add_contact_enable_camera
                        },
                    ),
            )
        }
    }
}

@Composable
internal fun CameraPreviewBackground(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            brush =
                Brush.linearGradient(
                    colors = listOf(Color(0xFF2A2622), Color(0xFF141316), Color(0xFF1C1B20)),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
        )
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(Color(0x38FFC88C), Color.Transparent),
                    center = Offset(size.width * 0.7f, size.height * 0.2f),
                    radius = size.width * 0.7f,
                ),
        )
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(Color(0x3F5A6EB4), Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.9f),
                    radius = size.width * 0.9f,
                ),
        )
    }
}

@Composable
internal fun CameraViewfinderOverlay(
    torchAvailable: Boolean,
    torchEnabled: Boolean,
    onTorchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        ScanningBeam(Modifier.align(Alignment.Center).size(210.dp))
        ViewfinderCorners(Modifier.align(Alignment.Center).size(210.dp))
        TorchButton(
            enabled = torchAvailable,
            torchEnabled = torchEnabled,
            onClick = onTorchClick,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun ViewfinderCorners(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "viewfinder")
    val alpha by transition.animateFloat(
        initialValue = 0.62f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing)),
        label = "viewfinder-alpha",
    )
    Canvas(modifier) {
        val length = 44.dp.toPx().coerceAtMost(size.minDimension * 0.25f)
        val radius = 22.dp.toPx().coerceAtMost(length / 2)
        val width = 5.dp.toPx()
        val path =
            Path().apply {
                moveTo(0f, length)
                lineTo(0f, radius)
                quadraticTo(0f, 0f, radius, 0f)
                lineTo(length, 0f)
                moveTo(size.width - length, 0f)
                lineTo(size.width - radius, 0f)
                quadraticTo(size.width, 0f, size.width, radius)
                lineTo(size.width, length)
                moveTo(0f, size.height - length)
                lineTo(0f, size.height - radius)
                quadraticTo(0f, size.height, radius, size.height)
                lineTo(length, size.height)
                moveTo(size.width - length, size.height)
                lineTo(size.width - radius, size.height)
                quadraticTo(size.width, size.height, size.width, size.height - radius)
                lineTo(size.width, size.height - length)
            }
        drawPath(path, color.copy(alpha = alpha), style = Stroke(width))
    }
}

@Composable
private fun ScanningBeam(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "scanner-beam")
    val position by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "scanner-beam-position",
    )
    Canvas(modifier) {
        val inset = 10.dp.toPx()
        val y = size.height * position
        val start = Offset(inset, y)
        val end = Offset(size.width - inset, y)
        drawLine(color.copy(alpha = 0.24f), start, end, strokeWidth = 12.dp.toPx())
        drawLine(color, start, end, strokeWidth = 3.dp.toPx())
    }
}

@Composable
private fun TorchButton(
    enabled: Boolean,
    torchEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val contentDescription = stringResource(R.string.add_contact_toggle_torch)
    val foreground by animateColorAsState(
        targetValue = if (torchEnabled) colors.onPrimary else Color.White,
        animationSpec = tween(300),
        label = "add-contact-torch-foreground",
    )
    val background by animateColorAsState(
        targetValue =
            if (torchEnabled) {
                colors.primary
            } else {
                Color.Black.copy(alpha = if (enabled) 0.75f else 0.55f)
            },
        animationSpec = tween(300),
        label = "add-contact-torch-background",
    )
    Surface(
        modifier =
            modifier
                .clip(CircleShape)
                .clickable(enabled = enabled, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        shape = CircleShape,
        color = background,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeatureIconImage(
                if (torchEnabled) FeatureIcon.TorchOn else FeatureIcon.TorchOff,
                foreground,
                Modifier.size(20.dp),
            )
            Text(
                text =
                    stringResource(
                        if (torchEnabled) R.string.add_contact_torch_on else R.string.add_contact_torch_off,
                    ),
                color = foreground,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PastePane(
    state: AddContactUiState,
    onAction: (AddContactUiAction) -> Unit,
) {
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val pasteInvite: () -> Unit = {
        coroutineScope.launch {
            val clipEntry = clipboard.getClipEntry()
            val clipData = clipEntry?.clipData
            val text =
                clipData
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.text
                    ?.toString()
                    .orEmpty()
            onAction(AddContactUiAction.PasteInvite(text))
        }
    }
    Column {
        InviteLinkField(state, onAction, pasteInvite)
        ValidationMessage(state, Modifier.padding(start = 18.dp, top = 6.dp))
        AnimatedVisibility(
            visible = state.validation is InviteValidation.Ready,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 }) + scaleIn(),
            modifier = Modifier.padding(top = 14.dp),
        ) {
            val preview = (state.validation as? InviteValidation.Ready)?.preview
            if (preview != null) InvitePreviewCard(state, preview, onAction)
        }
        state.importFailure?.let {
            Text(
                text = stringResource(addContactErrorResource(it)),
                color = colors.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 18.dp, top = 6.dp),
            )
        }
    }
}

@Composable
private fun InviteLinkField(
    state: AddContactUiState,
    onAction: (AddContactUiAction) -> Unit,
    onPaste: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val inviteLinkLabel = stringResource(R.string.add_contact_invite_link)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val borderColor =
        when {
            state.validation == InviteValidation.InvalidInvite -> colors.error
            isFocused -> colors.primary
            else -> colors.outline
        }
    Column {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .border(
                        BorderStroke(if (isFocused) 2.dp else 1.5.dp, borderColor),
                        RoundedCornerShape(20.dp),
                    ).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InviteLinkTextInput(
                state,
                onAction,
                inviteLinkLabel,
                interactionSource,
                isFocused,
                colors,
                Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            PasteInviteButton(colors, onPaste)
        }
    }
}

@Composable
private fun InviteLinkTextInput(
    state: AddContactUiState,
    onAction: (AddContactUiAction) -> Unit,
    label: String,
    interactionSource: MutableInteractionSource,
    isFocused: Boolean,
    colors: androidx.compose.material3.ColorScheme,
    modifier: Modifier,
) {
    val textFieldState = rememberTextFieldState(initialText = state.inviteText)
    val currentInviteText by rememberUpdatedState(state.inviteText)
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(state.inviteText, textFieldState) {
        if (textFieldState.text.toString() != state.inviteText) {
            textFieldState.setTextAndPlaceCursorAtEnd(state.inviteText)
        }
    }
    LaunchedEffect(textFieldState) {
        snapshotFlow { textFieldState.text.toString() }.collect { value ->
            if (value != currentInviteText) {
                currentOnAction(AddContactUiAction.UpdateInviteText(value))
            }
        }
    }
    Column(modifier) {
        Text(
            text = label,
            color = if (isFocused) colors.primary else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
        )
        BasicTextField(
            state = textFieldState,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = 3.dp)
                    .semantics { contentDescription = label },
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle =
                MaterialTheme.typography.bodyMedium.copy(
                    color = colors.onSurface,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                ),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            interactionSource = interactionSource,
            decorator = { innerTextField ->
                Box {
                    if (textFieldState.text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.add_contact_invite_placeholder),
                            color = colors.onSurfaceVariant,
                            style =
                                MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                ),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun PasteInviteButton(
    colors: androidx.compose.material3.ColorScheme,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
            ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 18.dp),
        modifier = Modifier.height(40.dp),
    ) {
        FeatureIconImage(FeatureIcon.Paste, colors.onSecondaryContainer, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.add_contact_paste))
    }
}

@Composable
private fun ValidationMessage(
    state: AddContactUiState,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = stringResource(validationMessageResource(state)),
        color = validationMessageColor(state.validation, colors),
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier,
    )
}

private fun validationMessageResource(state: AddContactUiState): Int =
    if (state.clipboardEmpty) {
        R.string.add_contact_clipboard_empty
    } else {
        when (state.validation) {
            InviteValidation.Idle -> R.string.add_contact_paste_help
            InviteValidation.Validating -> R.string.add_contact_checking_invite
            is InviteValidation.Ready -> R.string.add_contact_valid_invite
            InviteValidation.InvalidInvite -> R.string.add_contact_invalid_invite
            InviteValidation.SelfContact -> R.string.add_contact_self_invite
            InviteValidation.AccountUnavailable -> R.string.add_contact_account_unavailable
            InviteValidation.PersistenceFailure -> R.string.add_contact_preview_unavailable
        }
    }

private fun validationMessageColor(
    validation: InviteValidation,
    colors: androidx.compose.material3.ColorScheme,
) = when (validation) {
    InviteValidation.InvalidInvite,
    InviteValidation.SelfContact,
    InviteValidation.AccountUnavailable,
    InviteValidation.PersistenceFailure,
    -> colors.error

    is InviteValidation.Ready -> colors.primary

    InviteValidation.Idle, InviteValidation.Validating -> colors.onSurfaceVariant
}

@Composable
private fun InvitePreviewCard(
    state: AddContactUiState,
    preview: ContactInvitePreview,
    onAction: (AddContactUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.surfaceContainerHigh,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            InvitePreviewHeader(state, preview)
            DisplayNameField(state.displayName, onAction)
            MailboxIdField(preview.mailboxId.value)
            DeliveryKeyBadge()
            AddContactButton(state, preview, onAction)
        }
    }
}

@Composable
private fun InvitePreviewHeader(
    state: AddContactUiState,
    preview: ContactInvitePreview,
) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        ValenceContactEmblem(
            displayName = state.displayName,
            avatarStyle = valenceAvatarStyle(preview.mailboxId.value),
            size = 48.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text =
                    stringResource(
                        if (preview.isExistingContact) {
                            R.string.add_contact_preview_existing
                        } else {
                            R.string.add_contact_preview_title
                        },
                    ),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FeatureIconImage(FeatureIcon.Check, LocalValenceThemeColors.current.success, Modifier.size(14.dp))
                Text(
                    text = stringResource(R.string.add_contact_invite_parsed),
                    color = LocalValenceThemeColors.current.success,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DisplayNameField(
    displayName: String,
    onAction: (AddContactUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = displayName,
        onValueChange = { onAction(AddContactUiAction.UpdateDisplayName(it)) },
        label = { Text(stringResource(R.string.add_contact_display_nickname)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(20.dp),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainerHighest,
                unfocusedContainerColor = colors.surfaceContainerHighest,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
    )
}

@Composable
private fun MailboxIdField(mailboxId: String) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(R.string.add_contact_mailbox_id),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfaceContainer,
        ) {
            Text(
                text = mailboxId,
                color = colors.onSurface,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                overflow = TextOverflow.Ellipsis,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun DeliveryKeyBadge() {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeatureIconImage(FeatureIcon.Key, colors.onSecondaryContainer, Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.add_contact_delivery_key_badge),
                color = colors.onSecondaryContainer,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun AddContactButton(
    state: AddContactUiState,
    preview: ContactInvitePreview,
    onAction: (AddContactUiAction) -> Unit,
) {
    Button(
        onClick = { onAction(AddContactUiAction.AddContact) },
        enabled = !state.isImporting && state.displayName.isNotBlank(),
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 24.dp),
    ) {
        FeatureIconImage(FeatureIcon.PersonAdd, MaterialTheme.colorScheme.onPrimary, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(addContactButtonResource(state, preview)))
    }
}

private fun addContactButtonResource(
    state: AddContactUiState,
    preview: ContactInvitePreview,
): Int =
    when {
        state.isImporting -> R.string.add_contact_adding
        preview.isExistingContact -> R.string.add_contact_update
        else -> R.string.add_contact_add
    }

@Composable
private fun ImportConfirmation(
    state: AddContactUiState,
    onAction: (AddContactUiAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ValenceContactEmblem(
            displayName = state.displayName,
            avatarStyle =
                valenceAvatarStyle(
                    (state.validation as? InviteValidation.Ready)?.preview?.mailboxId?.value,
                ),
            size = 88.dp,
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text =
                stringResource(
                    if (state.wasUpdated) {
                        R.string.add_contact_confirmation_updated
                    } else {
                        R.string.add_contact_confirmation_added
                    },
                ),
            color = colors.onSurface,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(24.dp))
        state.importFailure?.let { error ->
            Text(
                text =
                    stringResource(
                        if (error == AddContactError.ImportFailed) {
                            R.string.add_contact_request_accept_failed
                        } else {
                            addContactErrorResource(error)
                        },
                    ),
                color = colors.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        Button(
            onClick = { onAction(AddContactUiAction.StartChat) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.add_contact_start_chat))
        }
        TextButton(
            onClick = { onAction(AddContactUiAction.Done) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.add_contact_done))
        }
    }
}

@Composable
private fun AccessibleIconButton(
    icon: FeatureIcon,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics { contentDescription = description },
        color = Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            FeatureIconImage(icon, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(22.dp))
        }
    }
}

@Composable
fun AddContactRoute(
    viewModel: com.lnight.valence.features.chatlist.impl.presentation.AddContactViewModel,
    destination: AddContactDestination,
    addContactNavigator: AddContactNavigator,
    conversationNavigator: ConversationNavigator,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var rationaleVisible by remember { mutableStateOf(false) }
    var permissionRequested by remember { mutableStateOf(false) }
    var permissionRequestInProgress by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            permissionRequestInProgress = false
            permissionRequested = true
            viewModel.onAction(AddContactUiAction.CameraPermissionChanged(granted))
        }
    LaunchedEffect(viewModel, destination.initialTab) {
        viewModel.onAction(AddContactUiAction.SelectTab(destination.initialTab))
    }
    CollectAddContactNavigation(viewModel, addContactNavigator, conversationNavigator)
    ObserveCameraPermission(viewModel, context, lifecycleOwner, permissionRequested, permissionRequestInProgress)
    val requestCamera = {
        val activity = context.findActivity()
        if (
            activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        ) {
            rationaleVisible = true
        } else {
            permissionRequestInProgress = true
            permissionRequested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    AddContactScreen(
        state = state,
        onAction = viewModel::onAction,
        onRequestCamera = requestCamera,
    )
    CameraPermissionRationaleDialog(
        visible = rationaleVisible,
        onDismiss = { rationaleVisible = false },
        onContinue = {
            rationaleVisible = false
            permissionRequestInProgress = true
            permissionRequested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        },
    )
}

@Composable
private fun CameraPermissionRationaleDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
) {
    if (visible) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.add_contact_camera_permission_title)) },
            text = { Text(stringResource(R.string.add_contact_camera_permission_rationale)) },
            confirmButton = {
                TextButton(onClick = onContinue) {
                    Text(stringResource(R.string.add_contact_camera_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.add_contact_cancel))
                }
            },
        )
    }
}

@Composable
private fun CollectAddContactNavigation(
    viewModel: com.lnight.valence.features.chatlist.impl.presentation.AddContactViewModel,
    addContactNavigator: AddContactNavigator,
    conversationNavigator: ConversationNavigator,
) {
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is com.lnight.valence.features.chatlist.impl.presentation.AddContactUiEvent.OpenConversation -> {
                    conversationNavigator.navigateTo(ConversationDestination(event.contactId))
                }

                com.lnight.valence.features.chatlist.impl.presentation.AddContactUiEvent.NavigateBack -> {
                    addContactNavigator.navigateBack()
                }
            }
        }
    }
}

@Composable
private fun ObserveCameraPermission(
    viewModel: com.lnight.valence.features.chatlist.impl.presentation.AddContactViewModel,
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    permissionRequested: Boolean,
    permissionRequestInProgress: Boolean,
) {
    DisposableEffect(lifecycleOwner, context, permissionRequested, permissionRequestInProgress) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME && !permissionRequestInProgress) {
                    updateCameraPermissionFromSystem(viewModel, context, permissionRequested)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

private fun updateCameraPermissionFromSystem(
    viewModel: com.lnight.valence.features.chatlist.impl.presentation.AddContactViewModel,
    context: Context,
    permissionRequested: Boolean,
) {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    if (granted) {
        viewModel.onAction(AddContactUiAction.CameraPermissionChanged(true))
    } else if (permissionRequested) {
        viewModel.onAction(AddContactUiAction.CameraPermissionChanged(false))
    }
}

private fun Context.findActivity(): android.app.Activity? =
    when (this) {
        is android.app.Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

private fun addContactErrorResource(error: AddContactError): Int =
    when (error) {
        AddContactError.ImportFailed -> R.string.add_contact_import_failed
    }
