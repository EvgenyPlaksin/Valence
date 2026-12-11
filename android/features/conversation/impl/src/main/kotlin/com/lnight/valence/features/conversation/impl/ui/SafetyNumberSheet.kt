@file:Suppress("MagicNumber")

package com.lnight.valence.features.conversation.impl.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.ValenceScallop6Shape
import com.lnight.valence.core.uitheme.components.ValenceAvatar
import com.lnight.valence.core.uitheme.components.ValenceAvatarShape
import com.lnight.valence.core.uitheme.components.ValenceContactEmblem
import com.lnight.valence.core.uitheme.components.ValenceDigitTile
import com.lnight.valence.core.uitheme.components.ValencePastel
import com.lnight.valence.core.uitheme.components.valenceAvatarStyle
import com.lnight.valence.features.conversation.impl.R
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiAction
import com.lnight.valence.features.conversation.impl.presentation.ConversationUiState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberCameraPermission
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberScanState
import com.lnight.valence.features.conversation.impl.presentation.SafetyNumberTab

@Composable
@Suppress("LongMethod")
fun SafetyNumberSheet(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val trustState = state.safetyNumber.trustState ?: state.contact?.trustState
    val closeDescription = stringResource(R.string.conversation_close_safety_number)
    val context = LocalContext.current
    var permissionRequested by remember { mutableStateOf(false) }
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            permissionRequested = true
            onAction(ConversationUiAction.CameraPermissionChanged(granted))
        }
    LaunchedEffect(context) {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        onAction(ConversationUiAction.CameraPermissionChanged(granted))
    }
    val hapticFeedback = LocalHapticFeedback.current
    LaunchedEffect(state.safetyNumber.scanState) {
        if (state.safetyNumber.scanState is SafetyNumberScanState.Match) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .heightIn(max = 760.dp)
                .navigationBarsPadding(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = scheme.surfaceContainerLow,
        shadowElevation = 16.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(scheme.outlineVariant),
            )
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onAction(ConversationUiAction.CloseSafetyNumber) },
                    modifier =
                        Modifier.semantics {
                            contentDescription =
                                closeDescription
                        },
                ) {
                    ConversationIcon(
                        icon = ConversationIcon.Close,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.conversation_safety_title),
                    modifier = Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            SafetyTabSwitcher(
                selectedTab = state.safetyNumber.selectedTab,
                onAction = onAction,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AvatarBond(state, trustState)
                SafetyTrustPill(trustState)
                Text(
                    text =
                        stringResource(
                            R.string.conversation_safety_instructions,
                            state.contact?.displayName.orEmpty(),
                        ),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                AnimatedContent(
                    targetState = state.safetyNumber.selectedTab,
                    label = "safetyNumberMode",
                ) { selectedTab ->
                    when (selectedTab) {
                        SafetyNumberTab.ShowCode -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SafetyQrCard(state)
                                SafetyDigits(state)
                            }
                        }

                        SafetyNumberTab.ScanCode -> {
                            SafetyScanPane(
                                state = state,
                                onAction = onAction,
                                onRequestCamera = {
                                    permissionRequested = true
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                onOpenSettings = {
                                    val intent =
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                    context.startActivity(intent)
                                },
                                permissionRequested = permissionRequested,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            if (state.safetyNumber.selectedTab == SafetyNumberTab.ShowCode) {
                SafetyFooter(state, trustState, onAction)
            }
        }
    }
}

@Composable
private fun AvatarBond(
    state: ConversationUiState,
    trustState: ContactTrustState?,
) {
    val scheme = MaterialTheme.colorScheme
    val themeColors = LocalValenceThemeColors.current
    val avatarStyle = valenceAvatarStyle(state.contact?.mailboxId?.value)
    val scale = remember { Animatable(1f) }
    LaunchedEffect(trustState) {
        if (trustState == ContactTrustState.VERIFIED) {
            scale.animateTo(
                targetValue = 1.08f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            )
        }
    }
    Row(
        modifier =
            Modifier
                .padding(vertical = 8.dp)
                .scale(scale.value),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ValenceAvatar(
            initials = stringResource(R.string.conversation_bond_me),
            shape = ValenceAvatarShape.Cookie,
            pastel = ValencePastel.Periwinkle,
            size = 60.dp,
        )
        BondLink(trustState)
        ValenceContactEmblem(
            displayName = state.contact?.displayName,
            avatarStyle = avatarStyle,
            size = 60.dp,
        )
    }
}

@Composable
private fun BondLink(trustState: ContactTrustState?) {
    val scheme = MaterialTheme.colorScheme
    val themeColors = LocalValenceThemeColors.current
    val verified = trustState == ContactTrustState.VERIFIED
    val iconColor = if (verified) themeColors.onSuccess else scheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.45f)))
        Surface(
            modifier = Modifier.size(40.dp),
            shape = ValenceScallop6Shape,
            color = if (verified) themeColors.success else scheme.surfaceContainerHighest,
            contentColor = iconColor,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ConversationIcon(
                    icon = ConversationIcon.Extension,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.45f)))
    }
}

@Composable
private fun SafetyTrustPill(trustState: ContactTrustState?) =
    ConversationTrustPill(trustState, ConversationTrustPillStyle.SafetyNumber)

@Composable
private fun SafetyTabSwitcher(
    selectedTab: SafetyNumberTab,
    onAction: (ConversationUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHighest)
                .padding(4.dp),
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {
            val tabWidth = maxWidth / 2
            val targetOffset =
                if (selectedTab == SafetyNumberTab.ScanCode) tabWidth else 0.dp
            val animatedOffset by animateDpAsState(
                targetValue = targetOffset,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                label = "safetyTabIndicator",
            )
            Box(
                Modifier
                    .offset(x = animatedOffset)
                    .width(tabWidth)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(scheme.primary),
            )
            Row(Modifier.fillMaxSize()) {
                SafetyTabButton(
                    text = stringResource(R.string.conversation_safety_show_code),
                    selected = selectedTab == SafetyNumberTab.ShowCode,
                    onClick = {
                        onAction(
                            ConversationUiAction.SelectSafetyNumberTab(SafetyNumberTab.ShowCode),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
                SafetyTabButton(
                    text = stringResource(R.string.conversation_safety_scan_code),
                    selected = selectedTab == SafetyNumberTab.ScanCode,
                    onClick = {
                        onAction(
                            ConversationUiAction.SelectSafetyNumberTab(SafetyNumberTab.ScanCode),
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SafetyTabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val textColor by
        animateColorAsState(
            targetValue = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "safetyTabTextColor",
        )
    Box(
        modifier =
            modifier
                .height(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
@Suppress("LongMethod")
private fun SafetyScanPane(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
    onRequestCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    permissionRequested: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val mismatch = state.safetyNumber.scanState is SafetyNumberScanState.Mismatch
    val viewfinderDescription = stringResource(R.string.conversation_safety_camera_viewfinder)
    Box(
        modifier =
            modifier
                .height(440.dp)
                .clip(RoundedCornerShape(28.dp))
                .semantics {
                    contentDescription = viewfinderDescription
                },
    ) {
        if (
            state.safetyNumber.cameraPermission == SafetyNumberCameraPermission.Granted &&
            state.safetyNumber.cameraFailure == null &&
            !mismatch
        ) {
            SafetyCameraScanner(
                torchEnabled =
                    state.safetyNumber.torchEnabled &&
                        state.safetyNumber.torchAvailable,
                onTorchAvailabilityChanged = {
                    onAction(ConversationUiAction.TorchAvailabilityChanged(it))
                },
                onQrCodeDetected = {
                    onAction(ConversationUiAction.ScannedSafetyPayload(it))
                },
                onUnavailable = {
                    onAction(ConversationUiAction.CameraUnavailable)
                },
                modifier = Modifier.fillMaxSize(),
            )
            SafetyScannerOverlay(
                state = state,
                onAction = onAction,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (mismatch) {
            SafetyMismatchCard(
                onScanAgain = { onAction(ConversationUiAction.ScanAgain) },
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .padding(20.dp),
            )
        } else {
            SafetyCameraPermissionCard(
                state = state,
                permissionRequested = permissionRequested,
                contactName = state.contact?.displayName.orEmpty(),
                onRequestCamera = onRequestCamera,
                onOpenSettings = onOpenSettings,
                onShowCode = {
                    onAction(
                        ConversationUiAction.SelectSafetyNumberTab(SafetyNumberTab.ShowCode),
                    )
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (
            state.safetyNumber.scanState is SafetyNumberScanState.InvalidFormat &&
            state.safetyNumber.cameraPermission == SafetyNumberCameraPermission.Granted
        ) {
            Surface(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 64.dp),
                shape = CircleShape,
                color = scheme.inverseSurface,
                contentColor = scheme.inverseOnSurface,
            ) {
                Text(
                    text = stringResource(R.string.conversation_safety_invalid_qr),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SafetyScannerOverlay(
    state: ConversationUiState,
    onAction: (ConversationUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val themeColors = LocalValenceThemeColors.current
    val match = state.safetyNumber.scanState is SafetyNumberScanState.Match
    val reticleColor = if (match) themeColors.success else scheme.primary
    Box(modifier) {
        Surface(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.42f),
            contentColor = Color.White,
        ) {
            Text(
                text =
                    stringResource(
                        R.string.conversation_safety_scanner_hint,
                        state.contact?.displayName.orEmpty(),
                    ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        SafetyReticle(
            color = reticleColor,
            match = match,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .size(210.dp),
        )
        if (!match) {
            SafetyScanBeam(
                color = scheme.primary,
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .size(210.dp),
            )
        }
        if (state.safetyNumber.torchAvailable) {
            SafetyTorchButton(
                enabled = state.safetyNumber.torchEnabled,
                onClick = { onAction(ConversationUiAction.ToggleSafetyNumberTorch) },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun SafetyReticle(
    color: Color,
    match: Boolean,
    modifier: Modifier = Modifier,
) {
    val scale by
        androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (match) 0.82f else 1f,
            label = "safetyReticleScale",
        )
    Canvas(modifier.scale(scale)) {
        val length = 44.dp.toPx().coerceAtMost(size.minDimension * 0.25f)
        val radius = 22.dp.toPx().coerceAtMost(length / 2)
        val width = 5.dp.toPx()
        val path =
            androidx.compose.ui.graphics.Path().apply {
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
        drawPath(path, color, style = Stroke(width))
    }
}

@Composable
private fun SafetyScanBeam(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "safetyScannerBeam")
    val position by
        transition.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.92f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(2400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "safetyScannerBeamPosition",
        )
    Canvas(modifier) {
        val y = size.height * position
        drawLine(
            color.copy(alpha = 0.24f),
            Offset(10.dp.toPx(), y),
            Offset(size.width - 10.dp.toPx(), y),
            strokeWidth = 12.dp.toPx(),
        )
        drawLine(
            color,
            Offset(10.dp.toPx(), y),
            Offset(size.width - 10.dp.toPx(), y),
            strokeWidth = 3.dp.toPx(),
        )
    }
}

@Composable
private fun SafetyTorchButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val foreground = if (enabled) scheme.onPrimary else Color.White
    val background = if (enabled) scheme.primary else Color.Black.copy(alpha = 0.75f)
    Surface(
        modifier =
            modifier
                .clip(CircleShape)
                .clickable(onClick = onClick),
        shape = CircleShape,
        color = background,
        contentColor = foreground,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConversationIcon(
                icon =
                    if (enabled) {
                        ConversationIcon.FlashlightOn
                    } else {
                        ConversationIcon.FlashlightOff
                    },
                tint = foreground,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text =
                    stringResource(
                        if (enabled) {
                            R.string.conversation_safety_torch_on
                        } else {
                            R.string.conversation_safety_torch
                        },
                    ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
@Suppress("LongMethod")
private fun SafetyCameraPermissionCard(
    state: ConversationUiState,
    permissionRequested: Boolean,
    contactName: String,
    onRequestCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val unavailable = state.safetyNumber.cameraFailure != null
    val denied = state.safetyNumber.cameraPermission == SafetyNumberCameraPermission.Denied
    Box(
        modifier =
            modifier
                .background(scheme.surfaceContainerHighest)
                .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(76.dp)
                        .clip(ValenceCookieShape)
                        .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                ConversationIcon(
                    icon = ConversationIcon.QrCode2,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }
            Text(
                text =
                    if (unavailable) {
                        stringResource(R.string.conversation_safety_camera_unavailable)
                    } else {
                        stringResource(R.string.conversation_safety_camera_permission_title)
                    },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (!unavailable) {
                Text(
                    text =
                        stringResource(
                            R.string.conversation_safety_camera_permission_body,
                            contactName,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Button(
                onClick =
                    if (denied && permissionRequested) {
                        onOpenSettings
                    } else {
                        onRequestCamera
                    },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        if (denied && permissionRequested) {
                            R.string.conversation_safety_open_settings
                        } else {
                            R.string.conversation_safety_allow_camera
                        },
                    ),
                )
            }
            TextButton(onClick = onShowCode) {
                Text(stringResource(R.string.conversation_safety_show_code_instead))
            }
        }
    }
}

@Composable
private fun SafetyMismatchCard(
    onScanAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConversationIcon(
                icon = ConversationIcon.GppBad,
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = stringResource(R.string.conversation_safety_mismatch_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.conversation_safety_mismatch_body),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onScanAgain) {
                Text(stringResource(R.string.conversation_safety_scan_again))
            }
        }
    }
}

@Composable
private fun SafetyQrCard(state: ConversationUiState) {
    val colorScheme = MaterialTheme.colorScheme
    val isDarkTheme = colorScheme.surface.luminance() <= 0.5f
    val qrColor = if (isDarkTheme) colorScheme.inversePrimary else colorScheme.primary
    val qrBackgroundColor =
        if (isDarkTheme) colorScheme.inverseSurface else colorScheme.surface
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.surfaceContainerHigh,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier =
                    Modifier
                        .size(224.dp)
                        .border(
                            width = 6.dp,
                            color = qrColor.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(36.dp),
                        ).padding(6.dp),
                shape = RoundedCornerShape(30.dp),
                color = qrBackgroundColor,
            ) {
                val payload = state.safetyNumber.qrPayloadBase64
                if (payload == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    SafetyQr(payload, qrColor)
                }
            }
        }
    }
}

@Composable
private fun SafetyQr(
    payloadBase64: String,
    qrColor: Color,
) {
    val description =
        stringResource(R.string.conversation_safety_qr_description, "")
    val matrix =
        remember(payloadBase64) {
            val hints =
                mapOf(
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN to 0,
                )
            QRCodeWriter().encode(
                "VALENCE-SN:v1:$payloadBase64",
                BarcodeFormat.QR_CODE,
                1,
                1,
                hints,
            )
        }
    Canvas(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(16.dp)
                .semantics {
                    contentDescription = description
                },
    ) {
        val moduleSize =
            Size(
                width = size.width / matrix.width,
                height = size.height / matrix.height,
            )
        drawSafetyMatrix(matrix, moduleSize, qrColor, qrColor)
    }
}

private fun DrawScope.drawSafetyMatrix(
    matrix: com.google.zxing.common.BitMatrix,
    moduleSize: Size,
    dotColor: Color,
    eyeColor: Color,
) {
    val matrixSize = matrix.width
    for (row in 0 until matrix.height) {
        for (column in 0 until matrix.width) {
            if (matrix.get(column, row) && !isFinderModule(row, column, matrixSize)) {
                drawCircle(
                    color = dotColor,
                    radius = moduleSize.minDimension * 0.42f,
                    center =
                        Offset(
                            (column + 0.5f) * moduleSize.width,
                            (row + 0.5f) * moduleSize.height,
                        ),
                )
            }
        }
    }
    drawFinderEye(0, 0, moduleSize, eyeColor)
    drawFinderEye(0, matrixSize - 7, moduleSize, eyeColor)
    drawFinderEye(matrixSize - 7, 0, moduleSize, eyeColor)
}

private fun isFinderModule(
    row: Int,
    column: Int,
    matrixSize: Int,
): Boolean =
    (row < 7 && column < 7) ||
        (row < 7 && column >= matrixSize - 7) ||
        (row >= matrixSize - 7 && column < 7)

private fun DrawScope.drawFinderEye(
    row: Int,
    column: Int,
    moduleSize: Size,
    color: Color,
) {
    val module = moduleSize.minDimension
    drawRoundRect(
        color = color,
        topLeft = Offset((column + 0.5f) * moduleSize.width, (row + 0.5f) * moduleSize.height),
        size = Size(moduleSize.width * 6f, moduleSize.height * 6f),
        cornerRadius = CornerRadius(module * 2.4f),
        style = Stroke(width = module),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset((column + 2f) * moduleSize.width, (row + 2f) * moduleSize.height),
        size = Size(moduleSize.width * 3f, moduleSize.height * 3f),
        cornerRadius = CornerRadius(module * 1.2f),
    )
}

@Composable
private fun SafetyDigits(state: ConversationUiState) {
    val description = stringResource(R.string.conversation_safety_digits_description)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.safetyNumber.digits.chunked(3).forEachIndexed { rowIndex, row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEachIndexed { columnIndex, digits ->
                    ValenceDigitTile(
                        digits = digits,
                        highlighted = (rowIndex * 3 + columnIndex) % 2 == 0,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - row.size) {
                    SpacerWeight()
                }
            }
        }
    }
}

@Composable
private fun RowScope.SpacerWeight() {
    Box(Modifier.weight(1f))
}

@Composable
@Suppress("LongMethod")
private fun SafetyFooter(
    state: ConversationUiState,
    trustState: ContactTrustState?,
    onAction: (ConversationUiAction) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val themeColors = LocalValenceThemeColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val verified = trustState == ContactTrustState.VERIFIED
        val verifying = state.safetyNumber.isVerifying
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val buttonWidthTarget =
                when {
                    verifying -> 56.dp
                    verified -> 168.dp
                    else -> maxWidth
                }
            val buttonWidth by
                animateDpAsState(
                    targetValue = buttonWidthTarget,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "safetyVerificationButtonWidth",
                )
            Button(
                onClick = { onAction(ConversationUiAction.VerifySafetyNumber) },
                enabled = !verifying && trustState != null,
                modifier = Modifier.width(buttonWidth).height(56.dp),
                contentPadding = if (verifying) PaddingValues(0.dp) else ButtonDefaults.ContentPadding,
                colors =
                    when {
                        verified -> {
                            ButtonDefaults.buttonColors(
                                containerColor = themeColors.success.copy(alpha = 0.20f),
                                contentColor = themeColors.success,
                            )
                        }

                        verifying -> {
                            ButtonDefaults.buttonColors(
                                containerColor = themeColors.success,
                                contentColor = themeColors.onSuccess,
                            )
                        }

                        else -> {
                            ButtonDefaults.buttonColors()
                        }
                    },
            ) {
                when {
                    verifying -> {
                        Box(
                            modifier =
                                Modifier
                                    .size(28.dp)
                                    .border(
                                        width = 2.dp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        shape = CircleShape,
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = 3.dp,
                            )
                        }
                    }

                    verified -> {
                        ConversationIcon(
                            icon = ConversationIcon.VerifiedCheck,
                            tint = themeColors.success,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.conversation_safety_verified), maxLines = 1)
                    }

                    else -> {
                        Text(stringResource(R.string.conversation_mark_verified), maxLines = 1)
                    }
                }
            }
        }
        if (trustState == ContactTrustState.CHANGED) {
            TextButton(onClick = { onAction(ConversationUiAction.AcceptChangedIdentity) }) {
                Text(stringResource(R.string.conversation_accept_without_verifying))
            }
        }
    }
}
