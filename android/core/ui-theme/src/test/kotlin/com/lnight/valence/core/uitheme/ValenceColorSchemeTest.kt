package com.lnight.valence.core.uitheme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValenceColorSchemeTest {
    @Test
    fun `hex to hsl converts primary colors exactly`() {
        assertEquals(Hsl(0.0, 100.0, 50.0), hexToHsl("#ff0000"))
        assertEquals(Hsl(120.0, 100.0, 50.0), hexToHsl("#00ff00"))
        assertEquals(Hsl(240.0, 100.0, 50.0), hexToHsl("#0000ff"))
    }

    @Test
    fun `hsl conversion rounds channels like the prototype`() {
        assertEquals(Color.Red, hslColor(0.0, 100.0, 50.0))
        assertEquals(Color(0xFF00FF00), hslColor(120.0, 100.0, 50.0))
        assertEquals(Color(0xFF808080), hslColor(210.0, 0.0, 50.0))
    }

    @Test
    fun `dark and light surfaces retain the seed hue progression`() {
        val dark = schemeFromSeed("#ff0000", darkTheme = true)
        val light = schemeFromSeed("#ff0000", darkTheme = false)

        assertEquals(hslColor(0.0, 19.2, 10.0), dark.surfaceContainerLow)
        assertEquals(hslColor(0.0, 18.4, 13.0), dark.surfaceContainer)
        assertEquals(hslColor(0.0, 17.6, 17.0), dark.surfaceContainerHigh)
        assertEquals(hslColor(0.0, 16.0, 21.0), dark.surfaceContainerHighest)
        assertEquals(hslColor(0.0, 41.6, 96.5), light.surfaceContainerLow)
        assertEquals(hslColor(0.0, 35.2, 94.5), light.surfaceContainer)
    }

    @Test
    fun `achromatic seed uses the documented minimum saturation`() {
        val scheme = schemeFromSeed("#808080", darkTheme = true)

        assertEquals(hslColor(0.0, 55.0, 79.0), scheme.primary)
        assertTrue(ValenceAccent.entries.all { it.seedHex.startsWith("#") })
    }
}
