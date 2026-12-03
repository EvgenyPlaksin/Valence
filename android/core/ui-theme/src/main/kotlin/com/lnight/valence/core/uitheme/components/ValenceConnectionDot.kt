package com.lnight.valence.core.uitheme.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.R

private const val CONNECTING_PULSE_MIN_SCALE = 0.6f
private const val OFFLINE_DOT_COLOR_VALUE = 0xFF777782

@Composable
fun ValenceConnectionDot(
    state: ValenceConnectionState,
    modifier: Modifier = Modifier,
) {
    val themeColors = LocalValenceThemeColors.current
    val offlineError = MaterialTheme.colorScheme.error
    val pulse = rememberConnectionPulse()
    val dotColor = connectionColor(state, themeColors.success, themeColors.warning)
    val description =
        stringResource(
            when (state) {
                ValenceConnectionState.Connected -> R.string.valence_connection_connected
                ValenceConnectionState.Connecting -> R.string.valence_connection_connecting
                ValenceConnectionState.Offline -> R.string.valence_connection_offline
            },
        )
    Canvas(
        modifier =
            modifier
                .size(16.dp)
                .semantics { contentDescription = description },
    ) {
        drawConnectionDot(state, dotColor, offlineError, pulse)
    }
}

@Composable
private fun rememberConnectionPulse(): Float {
    val transition = rememberInfiniteTransition(label = "connection-dot")
    val pulse by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = CONNECTING_PULSE_MIN_SCALE,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 600),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "connection-pulse",
        )
    return pulse
}

private fun connectionColor(
    state: ValenceConnectionState,
    success: Color,
    warning: Color,
) = when (state) {
    ValenceConnectionState.Connected -> success
    ValenceConnectionState.Connecting -> warning
    ValenceConnectionState.Offline -> Color(OFFLINE_DOT_COLOR_VALUE)
}

private fun DrawScope.drawConnectionDot(
    state: ValenceConnectionState,
    dotColor: Color,
    offlineError: Color,
    pulse: Float,
) {
    val center = this.center
    val radius = 4.dp.toPx()
    val offline = state == ValenceConnectionState.Offline
    val connecting = state == ValenceConnectionState.Connecting
    val ringColor = if (offline) offlineError else dotColor
    drawCircle(
        color = ringColor.copy(alpha = if (offline) 0.3f else 0.22f),
        radius = 7.dp.toPx(),
        center = center,
    )
    if (offline) {
        drawCircle(
            color = offlineError,
            radius = radius,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )
        drawCircle(color = dotColor, radius = radius * 0.45f, center = center)
    } else {
        scale(if (connecting) pulse else 1f, pivot = center) {
            drawCircle(
                color = dotColor.copy(alpha = if (connecting) pulse else 1f),
                radius = radius,
                center = center,
            )
        }
    }
}
