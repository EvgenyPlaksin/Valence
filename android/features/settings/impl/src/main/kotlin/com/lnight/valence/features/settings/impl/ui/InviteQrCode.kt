package com.lnight.valence.features.settings.impl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.ValenceLogo
import com.lnight.valence.features.settings.impl.R

@Composable
fun InviteQrCode(
    invite: String,
    modifier: Modifier = Modifier,
) {
    val matrix = remember(invite) { encodeInvite(invite).getOrNull() }
    val accent = LocalValenceThemeColors.current.qrEye
    val centerTile = MaterialTheme.colorScheme.surfaceContainerHighest
    val description = stringResource(R.string.settings_invite_qr_description)
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(26.dp))
                .background(QrBackground)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (matrix != null) {
            InviteQrMatrix(matrix, accent, centerTile)
            InviteQrLogo(centerTile)
        } else {
            androidx.compose.material3.Text(
                text = stringResource(R.string.settings_qr_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp),
            )
        }
    }
}

@Composable
private fun InviteQrMatrix(
    matrix: BitMatrix,
    accent: Color,
    centerTile: Color,
) {
    Canvas(Modifier.fillMaxSize().padding(QR_CANVAS_PADDING_DP.dp)) {
        drawRect(QrBackground)
        val cell = size.width / matrix.width
        val dotSize = cell * QR_DOT_SIZE_RATIO
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (!matrix[x, y] || isFinderZone(x, y, matrix.width)) continue
                val inset = (cell - dotSize) / 2f
                drawRoundRect(
                    color = QrInk,
                    topLeft = Offset(x * cell + inset, y * cell + inset),
                    size = Size(dotSize, dotSize),
                    cornerRadius = CornerRadius(dotSize / 2f),
                )
            }
        }
        drawFinder(0, 0, cell, accent)
        drawFinder(matrix.width - FINDER_MODULE_COUNT, 0, cell, accent)
        drawFinder(0, matrix.height - FINDER_MODULE_COUNT, cell, accent)
        drawRoundRect(
            color = centerTile,
            topLeft =
                Offset(
                    size.width * QR_LOGO_CANVAS_OFFSET_RATIO,
                    size.height * QR_LOGO_CANVAS_OFFSET_RATIO,
                ),
            size =
                Size(
                    size.width * QR_LOGO_CANVAS_SIZE_RATIO,
                    size.height * QR_LOGO_CANVAS_SIZE_RATIO,
                ),
            cornerRadius = CornerRadius(size.minDimension * QR_LOGO_CORNER_RADIUS_RATIO),
        )
    }
}

@Composable
private fun InviteQrLogo(centerTile: Color) {
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize(QR_LOGO_SIZE_RATIO)
                .clip(RoundedCornerShape(QR_LOGO_CORNER_RADIUS_PERCENT))
                .background(centerTile),
        contentAlignment = Alignment.Center,
    ) {
        ValenceLogo(Modifier.fillMaxSize().padding(maxWidth * QR_LOGO_PADDING_RATIO))
    }
}

private fun encodeInvite(invite: String): Result<BitMatrix> =
    try {
        Result.success(
            QRCodeWriter().encode(
                invite,
                BarcodeFormat.QR_CODE,
                QR_SIZE,
                QR_SIZE,
                mapOf(
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H,
                    EncodeHintType.MARGIN to QR_MARGIN_MODULES,
                ),
            ),
        )
    } catch (failure: WriterException) {
        Result.failure(failure)
    }

private fun isFinderZone(
    x: Int,
    y: Int,
    width: Int,
): Boolean =
    (x < FINDER_ZONE_SIZE && y < FINDER_ZONE_SIZE) ||
        (x >= width - FINDER_ZONE_SIZE && y < FINDER_ZONE_SIZE) ||
        (x < FINDER_ZONE_SIZE && y >= width - FINDER_ZONE_SIZE)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFinder(
    x: Int,
    y: Int,
    cell: Float,
    accent: Color,
) {
    val outer = FINDER_MODULE_COUNT * cell
    val origin = Offset(x * cell, y * cell)
    drawRoundRect(
        color = accent,
        topLeft = origin,
        size = Size(outer, outer),
        cornerRadius = CornerRadius(cell * FINDER_OUTER_CORNER_RADIUS_CELLS),
    )
    drawRoundRect(
        color = QrBackground,
        topLeft =
            Offset(
                origin.x + FINDER_INNER_OFFSET_CELLS * cell,
                origin.y + FINDER_INNER_OFFSET_CELLS * cell,
            ),
        size = Size(FINDER_INNER_SIZE_CELLS * cell, FINDER_INNER_SIZE_CELLS * cell),
        cornerRadius = CornerRadius(cell * FINDER_INNER_CORNER_RADIUS_CELLS),
    )
    drawRoundRect(
        color = accent,
        topLeft =
            Offset(
                origin.x + FINDER_CENTER_OFFSET_CELLS * cell,
                origin.y + FINDER_CENTER_OFFSET_CELLS * cell,
            ),
        size = Size(FINDER_CENTER_SIZE_CELLS * cell, FINDER_CENTER_SIZE_CELLS * cell),
        cornerRadius = CornerRadius(cell * FINDER_CENTER_CORNER_RADIUS_CELLS),
    )
}

private const val QR_SIZE = 1
private const val QR_MARGIN_MODULES = 0
private const val QR_CANVAS_PADDING_DP = 13
private const val QR_DOT_SIZE_RATIO = 0.84f
private const val QR_LOGO_SIZE_RATIO = 0.245f
private const val QR_LOGO_CANVAS_OFFSET_RATIO = 0.3775f
private const val QR_LOGO_CANVAS_SIZE_RATIO = 0.245f
private const val QR_LOGO_CORNER_RADIUS_RATIO = 0.0784f
private const val QR_LOGO_PADDING_RATIO = 0.1f
private const val QR_LOGO_CORNER_RADIUS_PERCENT = 32
private const val FINDER_MODULE_COUNT = 7
private const val FINDER_ZONE_SIZE = 8
private const val FINDER_OUTER_CORNER_RADIUS_CELLS = 1.8f
private const val FINDER_INNER_OFFSET_CELLS = 1
private const val FINDER_INNER_SIZE_CELLS = 5
private const val FINDER_INNER_CORNER_RADIUS_CELLS = 1.2f
private const val FINDER_CENTER_OFFSET_CELLS = 2
private const val FINDER_CENTER_SIZE_CELLS = 3
private const val FINDER_CENTER_CORNER_RADIUS_CELLS = 1f
private val QrBackground = Color(0xFFF7F5FF)
private val QrInk = Color(0xFF211B4A)
