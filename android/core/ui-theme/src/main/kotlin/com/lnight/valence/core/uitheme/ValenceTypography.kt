package com.lnight.valence.core.uitheme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily

val ValenceTypography: Typography =
    Typography().let { typography ->
        typography.copy(
            displayLarge = typography.displayLarge.copy(fontFamily = FontFamily.Default),
            displayMedium = typography.displayMedium.copy(fontFamily = FontFamily.Default),
            displaySmall = typography.displaySmall.copy(fontFamily = FontFamily.Default),
            headlineLarge = typography.headlineLarge.copy(fontFamily = FontFamily.Default),
            headlineMedium = typography.headlineMedium.copy(fontFamily = FontFamily.Default),
            headlineSmall = typography.headlineSmall.copy(fontFamily = FontFamily.Default),
            titleLarge = typography.titleLarge.copy(fontFamily = FontFamily.Default),
            titleMedium = typography.titleMedium.copy(fontFamily = FontFamily.Default),
            titleSmall = typography.titleSmall.copy(fontFamily = FontFamily.Default),
            bodyLarge = typography.bodyLarge.copy(fontFamily = FontFamily.Default),
            bodyMedium = typography.bodyMedium.copy(fontFamily = FontFamily.Default),
            bodySmall = typography.bodySmall.copy(fontFamily = FontFamily.Default),
            labelLarge = typography.labelLarge.copy(fontFamily = FontFamily.Default),
            labelMedium = typography.labelMedium.copy(fontFamily = FontFamily.Default),
            labelSmall = typography.labelSmall.copy(fontFamily = FontFamily.Default),
        )
    }
