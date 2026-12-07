@file:Suppress("MagicNumber")

package com.lnight.valence.core.uitheme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private const val LOGO_L = "M36 10A18 18 0 0 1 54 28V68A18 18 0 0 1 36 86H22A4 4 0 0 1 18 82V28A18 18 0 0 1 36 10Z"
private const val LOGO_R = "M64 10A18 18 0 0 1 82 28V82A4 4 0 0 1 78 86H64A18 18 0 0 1 46 68V28A18 18 0 0 1 64 10Z"

@Composable
fun ValenceLogo(modifier: Modifier = Modifier) {
    val palette = LocalValenceLogoPalette.current
    val left = remember { logoPath(LOGO_L) }
    val right = remember { logoPath(LOGO_R) }
    Canvas(modifier = modifier.aspectRatio(1f).padding(8.dp)) {
        val scaleX = size.width / 100f
        val scaleY = size.height / 100f
        val leftGradient =
            Brush.verticalGradient(
                colors = listOf(lerp(palette.primary, palette.primaryContainer, 0.55f), palette.primaryContainer),
                startY = size.height * 0.1f,
                endY = size.height * 0.86f,
            )
        val rightGradient =
            Brush.verticalGradient(
                colors = listOf(palette.primary, lerp(palette.primary, palette.primaryContainer, 0.18f)),
                startY = size.height * 0.1f,
                endY = size.height * 0.86f,
            )
        drawLeftLogo(left, leftGradient, scaleX, scaleY)
        drawRightLogo(right, rightGradient, scaleX, scaleY)
        drawLogoLink(left, right, palette.link, scaleX, scaleY)
    }
}

private fun DrawScope.drawLeftLogo(
    path: Path,
    brush: Brush,
    scaleX: Float,
    scaleY: Float,
) {
    withTransform({ scale(scaleX, scaleY, pivot = Offset.Zero) }) {
        withTransform({ translate(top = 2f) }) {
            withTransform({ rotate(-20f, pivot = Offset(36f, 48f)) }) {
                drawPath(path, brush)
            }
        }
    }
}

private fun DrawScope.drawRightLogo(
    path: Path,
    brush: Brush,
    scaleX: Float,
    scaleY: Float,
) {
    withTransform({ scale(scaleX, scaleY, pivot = Offset.Zero) }) {
        withTransform({ translate(top = 2f) }) {
            withTransform({ rotate(20f, pivot = Offset(64f, 48f)) }) {
                drawPath(path, brush)
            }
        }
    }
}

private fun DrawScope.drawLogoLink(
    left: Path,
    right: Path,
    color: androidx.compose.ui.graphics.Color,
    scaleX: Float,
    scaleY: Float,
) {
    withTransform({ scale(scaleX, scaleY, pivot = Offset.Zero) }) {
        withTransform({ translate(top = 2f) }) {
            withTransform({ rotate(-20f, pivot = Offset(36f, 48f)) }) {
                clipPath(left) {
                    withTransform({ rotate(20f, pivot = Offset(36f, 48f)) }) {
                        withTransform({ rotate(20f, pivot = Offset(64f, 48f)) }) {
                            drawPath(right, SolidColor(color))
                        }
                    }
                }
            }
        }
    }
}

private fun logoPath(pathData: String): Path =
    PathParser()
        .parsePathString(pathData)
        .toPath()
