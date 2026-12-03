package com.lnight.valence.core.uitheme.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.R

@Composable
fun ValenceTrustPill(
    state: ValenceTrustState,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalValenceThemeColors.current
    val (label, background, foreground) =
        when (state) {
            ValenceTrustState.Verified -> {
                Triple(
                    stringResource(R.string.valence_trust_verified),
                    semanticColors.success.copy(alpha = 0.18f),
                    semanticColors.success,
                )
            }

            ValenceTrustState.Unverified -> {
                Triple(
                    stringResource(R.string.valence_trust_unverified),
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ValenceTrustState.Changed -> {
                Triple(
                    stringResource(R.string.valence_trust_changed),
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(background)
                .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrustIcon(state, foreground)
        Text(
            text = label,
            color = foreground,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TrustIcon(
    state: ValenceTrustState,
    foreground: androidx.compose.ui.graphics.Color,
) {
    if (state == ValenceTrustState.Verified) {
        Canvas(Modifier.size(14.dp)) {
            val check =
                Path().apply {
                    moveTo(size.width * 0.2f, size.height * 0.5f)
                    lineTo(size.width * 0.42f, size.height * 0.72f)
                    lineTo(size.width * 0.82f, size.height * 0.25f)
                }
            drawPath(check, foreground, style = Stroke(width = size.minDimension * 0.18f))
        }
    } else {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(foreground),
        )
    }
}
