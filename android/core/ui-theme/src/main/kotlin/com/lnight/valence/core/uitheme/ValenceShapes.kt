package com.lnight.valence.core.uitheme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

object ValenceCookieShape : Shape by LobedShape(lobes = 8, amplitude = 0.075, radius = 45.5)

object ValenceCloverShape : Shape by LobedShape(lobes = 4, amplitude = 0.16, radius = 42.0)

object ValenceScallop6Shape : Shape by LobedShape(lobes = 6, amplitude = 0.09, radius = 45.0)

object ValenceScallop9Shape : Shape by LobedShape(lobes = 9, amplitude = 0.06, radius = 47.0)

object ValenceSquircleShape : Shape by RoundedCornerShape(percent = 36)

class ValenceMorphingCookieShape(
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val amount = progress.coerceIn(0f, 1f)
        val radius = 45.5 + (50.0 - 45.5) * amount
        val amplitude = 0.075 * (1.0 - amount)
        val points = shapePolyPoints(size, lobes = 8, amplitude = amplitude, radius = radius)
        val path = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) {
                path.moveTo(point.x, point.y)
            } else {
                path.lineTo(point.x, point.y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

internal data class ShapePoint(
    val x: Float,
    val y: Float,
)

internal fun shapePolyPoints(
    size: Size,
    lobes: Int,
    amplitude: Double,
    radius: Double,
    pointCount: Int = 96,
): List<ShapePoint> =
    List(pointCount) { index ->
        val angle = 2.0 * PI * index / pointCount - PI / 2.0
        val radialDistance = radius * (1.0 + amplitude * cos(lobes * (angle + PI / 2.0)))
        val xPercent = round((50.0 + radialDistance * cos(angle)) * 100.0) / 100.0
        val yPercent = round((50.0 + radialDistance * sin(angle)) * 100.0) / 100.0
        ShapePoint(
            x = (xPercent * size.width / 100.0).toFloat(),
            y = (yPercent * size.height / 100.0).toFloat(),
        )
    }

private class LobedShape(
    private val lobes: Int,
    private val amplitude: Double,
    private val radius: Double,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val points = shapePolyPoints(size, lobes, amplitude, radius)
        val path = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) {
                path.moveTo(point.x, point.y)
            } else {
                path.lineTo(point.x, point.y)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}
