@file:Suppress("MagicNumber")

package com.lnight.valence.core.uitheme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ValenceAccent(
    val seedHex: String,
) {
    ElectricIndigo("#5B50FF"),
    RoyalBlue("#3F51B5"),
    Violet("#8E44D6"),
    Teal("#006A66"),
    Emerald("#1B7F4B"),
    Rose("#A4384F"),
    Amber("#B07400"),
}

data class ValenceThemeColors(
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val logoLink: Color,
    val qrEye: Color,
)

internal data class Hsl(
    val hue: Double,
    val saturation: Double,
    val lightness: Double,
)

internal fun hexToHsl(hex: String): Hsl {
    val value = hex.removePrefix("#")
    require(value.length == 6 && value.all { it.digitToIntOrNull(16) != null })
    val red = value.substring(0, 2).toInt(16) / 255.0
    val green = value.substring(2, 4).toInt(16) / 255.0
    val blue = value.substring(4, 6).toInt(16) / 255.0
    val maximum = max(red, max(green, blue))
    val minimum = min(red, min(green, blue))
    val delta = maximum - minimum
    val lightness = (maximum + minimum) / 2.0
    var hue = 0.0
    if (delta != 0.0) {
        hue =
            when (maximum) {
                red -> (green - blue) / delta % 6.0
                green -> (blue - red) / delta + 2.0
                else -> (red - green) / delta + 4.0
            } * 60.0
        if (hue < 0.0) hue += 360.0
    }
    val saturation =
        if (delta == 0.0) {
            0.0
        } else {
            delta / (1.0 - kotlin.math.abs(2.0 * lightness - 1.0)) * 100.0
        }
    return Hsl(hue, saturation, lightness * 100.0)
}

internal fun hslColor(
    hue: Double,
    saturation: Double,
    lightness: Double,
): Color {
    val normalizedSaturation = saturation.coerceIn(0.0, 100.0) / 100.0
    val normalizedLightness = lightness.coerceIn(0.0, 100.0) / 100.0
    val chroma = normalizedSaturation * min(normalizedLightness, 1.0 - normalizedLightness)

    fun channel(index: Double): Float {
        val k = (index + hue / 30.0) % 12.0
        val value =
            normalizedLightness -
                chroma * max(-1.0, min(min(k - 3.0, 9.0 - k), 1.0))
        return (value * 255.0).roundToInt().coerceIn(0, 255) / 255.0f
    }
    return Color(channel(0.0), channel(8.0), channel(4.0))
}

internal fun colorFromHex(hex: String): Color {
    val value = hex.removePrefix("#")
    require(value.length == 6 && value.all { it.digitToIntOrNull(16) != null })
    return Color(
        red = value.substring(0, 2).toInt(16) / 255.0f,
        green = value.substring(2, 4).toInt(16) / 255.0f,
        blue = value.substring(4, 6).toInt(16) / 255.0f,
    )
}

internal fun schemeFromSeed(
    seedHex: String,
    darkTheme: Boolean,
): ColorScheme {
    val (hue, rawSaturation) = hexToHsl(seedHex)
    val saturation = rawSaturation.coerceIn(55.0, 92.0)
    val neutral = min(saturation * 0.2, 16.0)
    val neutralVariant = min(saturation * 0.28, 22.0)
    return if (darkTheme) {
        darkSeedColorScheme(hue, saturation, neutral, neutralVariant)
    } else {
        lightSeedColorScheme(hue, saturation, neutral, neutralVariant)
    }
}

@Suppress("LongMethod")
private fun darkSeedColorScheme(
    hue: Double,
    saturation: Double,
    neutral: Double,
    neutralVariant: Double,
) = darkColorScheme(
    primary = hslColor(hue, saturation, 79.0),
    onPrimary = hslColor(hue, saturation, 18.0),
    primaryContainer = hslColor(hue, saturation * 0.62, 31.0),
    onPrimaryContainer = hslColor(hue, saturation, 91.0),
    inversePrimary = hslColor(hue, saturation, 42.0),
    secondary = hslColor(hue, saturation * 0.55, 75.0),
    onSecondary = hslColor(hue, saturation * 0.55, 18.0),
    secondaryContainer = hslColor(hue, saturation * 0.32, 25.0),
    onSecondaryContainer = hslColor(hue, saturation * 0.55, 90.0),
    tertiary = hslColor(hue, saturation * 0.7, 76.0),
    onTertiary = hslColor(hue, saturation * 0.7, 18.0),
    tertiaryContainer = hslColor(hue, saturation * 0.42, 33.0),
    onTertiaryContainer = hslColor(hue, saturation * 0.55, 90.0),
    background = hslColor(hue, neutral * 1.25, 7.0),
    onBackground = hslColor(hue, neutralVariant, 91.0),
    surface = hslColor(hue, neutral * 1.25, 7.0),
    onSurface = hslColor(hue, neutralVariant, 91.0),
    surfaceVariant = hslColor(hue, neutral * 1.1, 17.0),
    onSurfaceVariant = hslColor(hue, neutralVariant * 0.85, 79.0),
    inverseSurface = hslColor(hue, neutralVariant, 91.0),
    inverseOnSurface = hslColor(hue, neutral, 19.0),
    error = colorFromHex("#ffb4ab"),
    onError = colorFromHex("#690005"),
    errorContainer = colorFromHex("#93000a"),
    onErrorContainer = colorFromHex("#ffdad6"),
    outline = hslColor(hue, neutral * 0.8, 59.0),
    outlineVariant = hslColor(hue, neutral * 0.9, 29.0),
    scrim = Color.Black,
    surfaceTint = hslColor(hue, saturation, 79.0),
    surfaceBright = hslColor(hue, neutral, 24.0),
    surfaceDim = hslColor(hue, neutral * 1.25, 7.0),
    surfaceContainer = hslColor(hue, neutral * 1.15, 13.0),
    surfaceContainerHigh = hslColor(hue, neutral * 1.1, 17.0),
    surfaceContainerHighest = hslColor(hue, neutral, 21.0),
    surfaceContainerLow = hslColor(hue, neutral * 1.2, 10.0),
    surfaceContainerLowest = hslColor(hue, neutral * 1.35, 4.0),
)

@Suppress("LongMethod")
private fun lightSeedColorScheme(
    hue: Double,
    saturation: Double,
    neutral: Double,
    neutralVariant: Double,
) = lightColorScheme(
    primary = hslColor(hue, saturation, 40.0),
    onPrimary = Color.White,
    primaryContainer = hslColor(hue, saturation, 90.0),
    onPrimaryContainer = hslColor(hue, saturation, 15.0),
    inversePrimary = hslColor(hue, saturation, 79.0),
    secondary = hslColor(hue, saturation * 0.5, 40.0),
    onSecondary = Color.White,
    secondaryContainer = hslColor(hue, saturation * 0.5, 90.0),
    onSecondaryContainer = hslColor(hue, saturation * 0.5, 14.0),
    tertiary = hslColor(hue, saturation * 0.7, 42.0),
    onTertiary = Color.White,
    tertiaryContainer = hslColor(hue, saturation * 0.35, 90.0),
    onTertiaryContainer = hslColor(hue, saturation * 0.6, 14.0),
    background = hslColor(hue, neutral * 3.2, 98.5),
    onBackground = hslColor(hue, neutralVariant, 12.0),
    surface = hslColor(hue, neutral * 3.2, 98.5),
    onSurface = hslColor(hue, neutralVariant, 12.0),
    surfaceVariant = hslColor(hue, neutral * 1.9, 92.0),
    onSurfaceVariant = hslColor(hue, neutral, 31.0),
    inverseSurface = hslColor(hue, neutral, 19.0),
    inverseOnSurface = hslColor(hue, saturation * 0.5, 96.0),
    error = colorFromHex("#ba1a1a"),
    onError = Color.White,
    errorContainer = colorFromHex("#ffdad6"),
    onErrorContainer = colorFromHex("#410002"),
    outline = hslColor(hue, neutral * 0.7, 49.0),
    outlineVariant = hslColor(hue, neutral * 1.1, 80.0),
    scrim = Color.Black,
    surfaceTint = hslColor(hue, saturation, 40.0),
    surfaceBright = hslColor(hue, neutral * 1.7, 99.0),
    surfaceDim = hslColor(hue, neutral * 3.2, 87.0),
    surfaceContainer = hslColor(hue, neutral * 2.2, 94.5),
    surfaceContainerHigh = hslColor(hue, neutral * 1.9, 92.0),
    surfaceContainerHighest = hslColor(hue, neutral * 1.7, 89.5),
    surfaceContainerLow = hslColor(hue, neutral * 2.6, 96.5),
    surfaceContainerLowest = hslColor(hue, neutral * 3.5, 100.0),
)

internal fun themeColors(
    seedHex: String,
    darkTheme: Boolean,
): ValenceThemeColors =
    ValenceThemeColors(
        success = colorFromHex(if (darkTheme) "#6fdba0" else "#1b7f4b"),
        onSuccess = colorFromHex(if (darkTheme) "#00391f" else "#ffffff"),
        warning = colorFromHex(if (darkTheme) "#ffb95c" else "#8a5a00"),
        logoLink =
            hexToHsl(seedHex).let { seed ->
                hslColor(seed.hue, seed.saturation.coerceIn(55.0, 92.0), if (darkTheme) 93.0 else 24.0)
            },
        qrEye =
            hexToHsl(seedHex).let { seed ->
                hslColor(seed.hue, seed.saturation.coerceIn(55.0, 92.0), 46.0)
            },
    )

internal fun themeColors(
    primary: Color,
    darkTheme: Boolean,
): ValenceThemeColors {
    val channels =
        listOf(primary.red, primary.green, primary.blue)
            .joinToString("") { channel -> "%02x".format((channel * 255.0f).roundToInt()) }
    val seedHsl = hexToHsl(channels)
    return ValenceThemeColors(
        success = colorFromHex(if (darkTheme) "#6fdba0" else "#1b7f4b"),
        onSuccess = colorFromHex(if (darkTheme) "#00391f" else "#ffffff"),
        warning = colorFromHex(if (darkTheme) "#ffb95c" else "#8a5a00"),
        logoLink = hslColor(seedHsl.hue, seedHsl.saturation.coerceIn(55.0, 92.0), if (darkTheme) 93.0 else 24.0),
        qrEye = hslColor(seedHsl.hue, seedHsl.saturation.coerceIn(55.0, 92.0), 46.0),
    )
}
