@file:Suppress("MagicNumber")

package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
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
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .heightIn(max = 760.dp),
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
                SafetyQrCard(state)
                SafetyDigits(state)
            }
            SafetyFooter(state, trustState, onAction)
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
