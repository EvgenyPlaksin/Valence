package com.lnight.valence.core.uitheme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

val LocalValenceThemeColors =
    staticCompositionLocalOf {
        themeColors(ValenceAccent.ElectricIndigo.seedHex, darkTheme = false)
    }

@Composable
fun ValenceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    accent: ValenceAccent? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val seedHex = accent?.seedHex ?: ValenceAccent.ElectricIndigo.seedHex
    val colorScheme =
        remember(context, darkTheme, dynamicColor, accent) {
            if (dynamicColor && accent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                schemeFromSeed(seedHex, darkTheme)
            }
        }
    val semanticColors =
        remember(colorScheme.primary, darkTheme, dynamicColor, accent) {
            if (dynamicColor && accent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                themeColors(colorScheme.primary, darkTheme)
            } else {
                themeColors(seedHex, darkTheme)
            }
        }
    CompositionLocalProvider(LocalValenceThemeColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ValenceTypography,
            content = content,
        )
    }
}
