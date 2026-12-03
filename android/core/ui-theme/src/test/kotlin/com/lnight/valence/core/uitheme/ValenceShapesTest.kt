package com.lnight.valence.core.uitheme

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValenceShapesTest {
    @Test
    fun `cookie shape follows the 96 point prototype polygon`() {
        val points = shapePolyPoints(Size(100f, 100f), lobes = 8, amplitude = 0.075, radius = 45.5)

        assertEquals(96, points.size)
        assertEquals(50f, points.first().x, 0.01f)
        assertEquals(1.09f, points.first().y, 0.02f)
        assertTrue(points.all { it.x in 0f..100f && it.y in 0f..100f })
    }

    @Test
    fun `shape polygon scales percentage coordinates independently`() {
        val points = shapePolyPoints(Size(200f, 100f), lobes = 4, amplitude = 0.16, radius = 42.0)
        val first = points.first()

        assertEquals(100f, first.x, 0.01f)
        assertEquals(1.28f, first.y, 0.02f)
    }

    @Test
    fun `scallop geometry uses the requested lobe and radius parameters`() {
        val clover = shapePolyPoints(Size(100f, 100f), lobes = 4, amplitude = 0.16, radius = 42.0)
        val scallop6 = shapePolyPoints(Size(100f, 100f), lobes = 6, amplitude = 0.09, radius = 45.0)

        assertEquals(96, clover.size)
        assertEquals(96, scallop6.size)
        assertEquals(1.28f, clover.first().y, 0.02f)
        assertEquals(0.95f, scallop6.first().y, 0.02f)
    }

    @Test
    fun `onboarding scallop matches the nine lobe prototype geometry`() {
        val scallop9 = shapePolyPoints(Size(100f, 100f), lobes = 9, amplitude = 0.06, radius = 47.0)

        assertEquals(96, scallop9.size)
        assertEquals(50f, scallop9.first().x, 0.01f)
        assertEquals(0.18f, scallop9.first().y, 0.02f)
        assertTrue(scallop9.all { it.x in 0f..100f && it.y in 0f..100f })
    }
}
