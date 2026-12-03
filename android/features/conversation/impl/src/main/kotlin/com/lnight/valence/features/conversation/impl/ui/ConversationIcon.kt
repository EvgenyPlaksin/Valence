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
    File,
    Gallery,
    More,
    Send,
    VerifiedCheck,
}

@Composable
internal fun ConversationIcon(
    icon: ConversationIcon,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val scaleX = size.width / 24f
        val scaleY = size.height / 24f
        scale(scaleX, scaleY, pivot = Offset.Zero) {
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

                ConversationIcon.Camera -> {
                    drawCamera(tint)
                }

                ConversationIcon.Close -> {
                    drawLine(tint, Offset(6f, 6f), Offset(18f, 18f), strokeWidth = 2f)
                    drawLine(tint, Offset(18f, 6f), Offset(6f, 18f), strokeWidth = 2f)
                }

                ConversationIcon.File -> {
                    drawFile(tint)
                }

                ConversationIcon.Gallery -> {
                    drawGallery(tint)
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
            }
        }
    }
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
