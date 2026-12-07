package com.lnight.valence.core.uitheme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

internal fun brandLogoPalette(darkTheme: Boolean): ValenceLogoPalette {
    val seed = ValenceAccent.ElectricIndigo.seedHex
    val scheme = schemeFromSeed(seed, darkTheme)
    return ValenceLogoPalette(scheme.primary, scheme.primaryContainer, scheme.tertiary)
}

internal val LocalValenceLogoPalette =
    staticCompositionLocalOf {
        brandLogoPalette(darkTheme = false)
    }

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
    val usesSystemDynamicColors = dynamicColor && accent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val targetColorScheme =
        remember(context, darkTheme, dynamicColor, accent) {
            if (usesSystemDynamicColors) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                schemeFromSeed(seedHex, darkTheme)
            }
        }
    val primary by animateColorAsState(targetColorScheme.primary, tween(420), label = "valence-primary")
    val primaryContainer by
        animateColorAsState(targetColorScheme.primaryContainer, tween(420), label = "valence-primary-container")
    val background by animateColorAsState(targetColorScheme.background, tween(420), label = "valence-background")
    val surface by animateColorAsState(targetColorScheme.surface, tween(420), label = "valence-surface")
    val surfaceContainerLow by
        animateColorAsState(targetColorScheme.surfaceContainerLow, tween(420), label = "valence-surface-low")
    val surfaceContainerHigh by
        animateColorAsState(targetColorScheme.surfaceContainerHigh, tween(420), label = "valence-surface-high")
    val colorScheme =
        targetColorScheme.copy(
            primary = primary,
            primaryContainer = primaryContainer,
            background = background,
            surface = surface,
            surfaceTint = primary,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainerHigh = surfaceContainerHigh,
        )
    val logoPalette = rememberLogoPalette(colorScheme)
    val semanticColors =
        remember(colorScheme.primary, darkTheme, dynamicColor, accent) {
            if (usesSystemDynamicColors) {
                themeColors(colorScheme.primary, darkTheme)
            } else {
                themeColors(seedHex, darkTheme)
            }
        }

    CompositionLocalProvider(
        LocalValenceThemeColors provides semanticColors,
        LocalValenceLogoPalette provides logoPalette,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ValenceTypography,
            content = content,
        )
    }
}

@Composable
private fun rememberLogoPalette(colorScheme: ColorScheme): ValenceLogoPalette =
    remember(colorScheme.primary, colorScheme.primaryContainer, colorScheme.tertiary) {
        ValenceLogoPalette(colorScheme.primary, colorScheme.primaryContainer, colorScheme.tertiary)
    }
