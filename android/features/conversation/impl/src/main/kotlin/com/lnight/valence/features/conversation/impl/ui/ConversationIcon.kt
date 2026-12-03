@file:Suppress("MagicNumber")

package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale

internal enum class ConversationIcon {
    Add,
    ArrowBack,
    Camera,
    Close,
    Done,
    DoneAll,
    Error,
    Extension,
    File,
    Gallery,
    GppBad,
    GppMaybe,
    More,
    Refresh,
    Send,
    Schedule,
    Shield,
    TrustVerified,
    VerifiedCheck,
}

@Composable
internal fun ConversationIcon(
    icon: ConversationIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    background: Color? = null,
) {
    Canvas(modifier) {
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        scale(scaleX, scaleY, pivot = Offset.Zero) {
            when (icon) {
                ConversationIcon.Add,
                ConversationIcon.ArrowBack,
                ConversationIcon.Close,
                ConversationIcon.Extension,
                ConversationIcon.GppBad,
                ConversationIcon.GppMaybe,
                ConversationIcon.More,
                ConversationIcon.Send,
                ConversationIcon.Shield,
                ConversationIcon.TrustVerified,
                ConversationIcon.VerifiedCheck,
                -> drawActionIcon(icon, tint, background)

                ConversationIcon.Camera,
                ConversationIcon.File,
                ConversationIcon.Gallery,
                -> drawAttachmentIcon(icon, tint)

                ConversationIcon.Done,
                ConversationIcon.DoneAll,
                ConversationIcon.Error,
                ConversationIcon.Refresh,
                ConversationIcon.Schedule,
                -> drawMessageIcon(icon, tint)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawActionIcon(
    icon: ConversationIcon,
    tint: Color,
    background: Color?,
) {
    when (icon) {
        ConversationIcon.Add -> {
            drawLine(tint, Offset(12f, 5f), Offset(12f, 19f), strokeWidth = 2f)
            drawLine(tint, Offset(5f, 12f), Offset(19f, 12f), strokeWidth = 2f)
        }

        ConversationIcon.ArrowBack -> {
            drawLine(tint, Offset(19f, 12f), Offset(5f, 12f), strokeWidth = 2f)
            drawLine(tint, Offset(5f, 12f), Offset(12f, 5f), strokeWidth = 2f)
            drawLine(tint, Offset(5f, 12f), Offset(12f, 19f), strokeWidth = 2f)
        }

        ConversationIcon.Close -> {
            drawLine(tint, Offset(6f, 6f), Offset(18f, 18f), strokeWidth = 2f)
            drawLine(tint, Offset(18f, 6f), Offset(6f, 18f), strokeWidth = 2f)
        }

        ConversationIcon.More -> {
            for (centerY in listOf(5f, 12f, 19f)) {
                drawCircle(tint, radius = 1.6f, center = Offset(12f, centerY))
            }
        }

        ConversationIcon.Send -> {
            drawSend(tint)
        }

        ConversationIcon.VerifiedCheck -> {
            drawLine(tint, Offset(4.5f, 12.5f), Offset(9.5f, 17.5f), strokeWidth = 2.4f)
            drawLine(tint, Offset(9.5f, 17.5f), Offset(19.5f, 6.5f), strokeWidth = 2.4f)
        }

        ConversationIcon.Extension -> {
            drawExtension(tint)
        }

        ConversationIcon.GppBad -> {
            drawShieldMark(tint, background, false)
        }

        ConversationIcon.GppMaybe -> {
            drawShieldMark(tint, background, true)
        }

        ConversationIcon.Shield -> {
            drawShield(tint)
        }

        ConversationIcon.TrustVerified -> {
            drawShieldCheck(tint, background)
        }

        else -> {}
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAttachmentIcon(
    icon: ConversationIcon,
    tint: Color,
) {
    when (icon) {
        ConversationIcon.Camera -> {
            drawCamera(tint)
        }

        ConversationIcon.File -> {
            drawFile(tint)
        }

        ConversationIcon.Gallery -> {
            drawGallery(tint)
        }

        else -> {}
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMessageIcon(
    icon: ConversationIcon,
    tint: Color,
) {
    when (icon) {
        ConversationIcon.Done -> {
            drawDone(tint)
        }

        ConversationIcon.DoneAll -> {
            drawDoneAll(tint)
        }

        ConversationIcon.Error -> {
            drawError(tint)
        }

        ConversationIcon.Refresh -> {
            drawRefresh(tint)
        }

        ConversationIcon.Schedule -> {
            drawSchedule(tint)
        }

        else -> {}
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDone(tint: Color) {
    val path =
        Path().apply {
            moveTo(9f, 16.17f)
            lineTo(4.83f, 12f)
            lineTo(3.41f, 13.41f)
            lineTo(9f, 19f)
            lineTo(21f, 7f)
            lineTo(19.59f, 5.59f)
            close()
        }
    drawPath(path, tint)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDoneAll(tint: Color) {
    val path =
        Path().apply {
            moveTo(18f, 7f)
            lineTo(16.59f, 5.59f)
            lineTo(10.25f, 11.93f)
            lineTo(11.66f, 13.34f)
            close()
            moveTo(22.24f, 5.59f)
            lineTo(11.66f, 16.17f)
            lineTo(7.42f, 11.93f)
            lineTo(6f, 13.34f)
            lineTo(11.66f, 19f)
            lineTo(23.66f, 6.66f)
            close()
            moveTo(0.41f, 13.41f)
            lineTo(6f, 19f)
            lineTo(7.41f, 17.59f)
            lineTo(1.83f, 12f)
            close()
        }
    drawPath(path, tint)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawError(tint: Color) {
    drawCircle(tint, radius = 9f, center = Offset(12f, 12f), style = Stroke(width = 1.8f))
    drawLine(tint, Offset(12f, 7f), Offset(12f, 13f), strokeWidth = 1.8f)
    drawCircle(tint, radius = 1f, center = Offset(12f, 16.5f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRefresh(tint: Color) {
    val path =
        Path().apply {
            moveTo(17.65f, 6.35f)
            cubicTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
            cubicTo(7.58f, 4f, 4f, 7.58f, 4f, 12f)
            cubicTo(4f, 16.42f, 7.58f, 20f, 12f, 20f)
            cubicTo(16.08f, 20f, 19.45f, 16.94f, 19.93f, 13f)
            lineTo(17.9f, 13f)
            cubicTo(17.43f, 15.83f, 14.99f, 18f, 12f, 18f)
            cubicTo(8.69f, 18f, 6f, 15.31f, 6f, 12f)
            cubicTo(6f, 8.69f, 8.69f, 6f, 12f, 6f)
            cubicTo(13.66f, 6f, 15.14f, 6.69f, 16.22f, 7.78f)
            lineTo(13f, 11f)
            lineTo(20f, 11f)
            lineTo(20f, 4f)
            close()
        }
    drawPath(path, tint)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawExtension(tint: Color) {
    val path =
        Path().apply {
            moveTo(20.5f, 11f)
            lineTo(19f, 11f)
            lineTo(19f, 7f)
            cubicTo(19f, 5.9f, 18.1f, 5f, 17f, 5f)
            lineTo(13f, 5f)
            lineTo(13f, 3.5f)
            cubicTo(13f, 2.12f, 11.88f, 1f, 10.5f, 1f)
            cubicTo(9.12f, 1f, 8f, 2.12f, 8f, 3.5f)
            lineTo(8f, 5f)
            lineTo(4f, 5f)
            cubicTo(2.9f, 5f, 2f, 5.9f, 2f, 7f)
            lineTo(2f, 10.8f)
            lineTo(3.5f, 10.8f)
            cubicTo(4.88f, 10.8f, 6f, 11.92f, 6f, 13.3f)
            cubicTo(6f, 14.68f, 4.88f, 15.8f, 3.5f, 15.8f)
            lineTo(2f, 15.8f)
            lineTo(2f, 19f)
            cubicTo(2f, 20.1f, 2.9f, 21f, 4f, 21f)
            lineTo(7f, 21f)
            lineTo(7f, 19.5f)
            cubicTo(7f, 18.12f, 8.12f, 17f, 9.5f, 17f)
            cubicTo(10.88f, 17f, 12f, 18.12f, 12f, 19.5f)
            lineTo(12f, 21f)
            lineTo(17f, 21f)
            cubicTo(18.1f, 21f, 19f, 20.1f, 19f, 19f)
            lineTo(19f, 16f)
            lineTo(20.5f, 16f)
            cubicTo(21.88f, 16f, 23f, 14.88f, 23f, 13.5f)
            cubicTo(23f, 12.12f, 21.88f, 11f, 20.5f, 11f)
            close()
        }
    drawPath(path, tint)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawShield(tint: Color) {
    val shield =
        Path().apply {
            moveTo(12f, 1f)
            lineTo(3f, 5f)
            lineTo(3f, 11f)
            cubicTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
            cubicTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
            lineTo(21f, 5f)
            close()
        }
    drawPath(shield, tint)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawShieldCheck(
    tint: Color,
    background: Color?,
) {
    drawShield(tint)
    val checkColor = background ?: Color.Transparent
    val check =
        Path().apply {
            moveTo(10f, 16f)
            lineTo(6f, 12f)
            lineTo(7.4f, 10.6f)
            lineTo(10f, 13.2f)
            lineTo(16.6f, 6.6f)
            lineTo(18f, 8f)
            close()
        }
    drawPath(check, checkColor)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawShieldMark(
    tint: Color,
    background: Color?,
    isWarning: Boolean,
) {
    drawShield(tint)
    val markColor = background ?: Color.Transparent
    if (isWarning) {
        drawLine(markColor, Offset(12f, 7f), Offset(12f, 13f), strokeWidth = 2.4f)
        drawCircle(markColor, radius = 1.2f, center = Offset(12f, 17f))
    } else {
        drawLine(markColor, Offset(8f, 9f), Offset(16f, 17f), strokeWidth = 2.2f)
        drawLine(markColor, Offset(16f, 9f), Offset(8f, 17f), strokeWidth = 2.2f)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSchedule(tint: Color) {
    drawCircle(tint, radius = 9f, center = Offset(12f, 12f), style = Stroke(width = 1.8f))
    drawLine(tint, Offset(12f, 6.5f), Offset(12f, 12f), strokeWidth = 1.8f)
    drawLine(tint, Offset(12f, 12f), Offset(16f, 14f), strokeWidth = 1.8f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCamera(tint: Color) {
    val stroke = Stroke(width = 1.8f)
    drawRoundRect(
        color = tint,
        topLeft = Offset(2.5f, 6.5f),
        size = Size(19f, 14f),
        cornerRadius = CornerRadius(2f),
        style = stroke,
    )
    val top =
        Path().apply {
            moveTo(7f, 6.5f)
            lineTo(8.5f, 3.5f)
            lineTo(14.5f, 3.5f)
            lineTo(16.5f, 6.5f)
            close()
        }
    drawPath(top, tint, style = stroke)
    drawCircle(tint, radius = 4f, center = Offset(12f, 13.5f), style = stroke)
    drawCircle(tint, radius = 1.4f, center = Offset(12f, 13.5f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFile(tint: Color) {
    val outline =
        Path().apply {
            moveTo(6f, 2.5f)
            lineTo(14f, 2.5f)
            lineTo(19f, 7.5f)
            lineTo(19f, 21.5f)
            lineTo(6f, 21.5f)
            close()
            moveTo(14f, 2.5f)
            lineTo(14f, 7.5f)
            lineTo(19f, 7.5f)
        }
    drawPath(outline, tint, style = Stroke(width = 1.8f))
    for (lineY in listOf(12f, 15.5f, 19f)) {
        drawLine(tint, Offset(9f, lineY), Offset(16f, lineY), strokeWidth = 1.6f)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGallery(tint: Color) {
    val stroke = Stroke(width = 1.7f)
    drawRoundRect(
        color = tint,
        topLeft = Offset(3f, 3f),
        size = Size(15f, 15f),
        cornerRadius = CornerRadius(1.5f),
        style = stroke,
    )
    drawRoundRect(
        color = tint,
        topLeft = Offset(7f, 7f),
        size = Size(14f, 14f),
        cornerRadius = CornerRadius(1.5f),
        style = stroke,
    )
    drawCircle(tint, radius = 1.4f, center = Offset(15.5f, 11.5f))
    val hills =
        Path().apply {
            moveTo(8.5f, 18.5f)
            lineTo(12f, 14.5f)
            lineTo(14f, 16.5f)
            lineTo(16f, 14.5f)
            lineTo(20f, 19.5f)
            lineTo(8.5f, 19.5f)
            close()
        }
    drawPath(hills, tint)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSend(tint: Color) {
    val path =
        Path().apply {
            moveTo(2.5f, 21.5f)
            lineTo(22f, 12f)
            lineTo(2.5f, 2.5f)
            lineTo(2.5f, 9.5f)
            lineTo(16f, 12f)
            lineTo(2.5f, 14.5f)
            close()
        }
    drawPath(path, tint)
}
