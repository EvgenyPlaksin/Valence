package com.lnight.valence.features.conversation.impl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.model.ContactTrustState
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.features.conversation.impl.R

@Composable
internal fun ConversationTrustPill(
    trustState: ContactTrustState?,
    style: ConversationTrustPillStyle,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val semanticColors = LocalValenceThemeColors.current
    val (background, foreground) =
        when (trustState) {
            ContactTrustState.VERIFIED -> semanticColors.success.copy(alpha = 0.18f) to semanticColors.success

            ContactTrustState.CHANGED -> scheme.errorContainer to scheme.onErrorContainer

            ContactTrustState.PENDING_TOFU,
            ContactTrustState.TOFU,
            null,
            -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        }
    val symbolBackground =
        background.compositeOver(
            if (style == ConversationTrustPillStyle.Header) {
                scheme.surfaceContainer
            } else {
                scheme.surfaceContainerLow
            },
        )
    val icon = trustIcon(trustState, style)
    val label = trustLabel(trustState, style)
    val height = if (style == ConversationTrustPillStyle.Header) 22.dp else 32.dp
    val iconSize = if (style == ConversationTrustPillStyle.Header) 14.dp else 18.dp
    val spacing = if (style == ConversationTrustPillStyle.Header) 4.dp else 6.dp
    val startPadding = if (style == ConversationTrustPillStyle.Header) 6.dp else 10.dp
    val endPadding = if (style == ConversationTrustPillStyle.Header) 9.dp else 14.dp
    val fontSize = if (style == ConversationTrustPillStyle.Header) 12.sp else 13.sp
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(background)
                .height(height)
                .padding(start = startPadding, end = endPadding),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConversationIcon(
            icon = icon,
            tint = foreground,
            modifier = Modifier.size(iconSize),
            background = symbolBackground,
        )
        Text(
            text = label,
            color = foreground,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun trustIcon(
    trustState: ContactTrustState?,
    style: ConversationTrustPillStyle,
): ConversationIcon =
    when {
        trustState == ContactTrustState.VERIFIED -> ConversationIcon.TrustVerified
        trustState == ContactTrustState.CHANGED -> ConversationIcon.GppBad
        style == ConversationTrustPillStyle.SafetyNumber -> ConversationIcon.GppMaybe
        else -> ConversationIcon.Shield
    }

@Composable
private fun trustLabel(
    trustState: ContactTrustState?,
    style: ConversationTrustPillStyle,
): String =
    when {
        trustState == ContactTrustState.VERIFIED -> {
            stringResource(R.string.conversation_safety_verified)
        }

        trustState == ContactTrustState.CHANGED && style == ConversationTrustPillStyle.Header -> {
            stringResource(R.string.conversation_header_trust_changed)
        }

        trustState == ContactTrustState.CHANGED -> {
            stringResource(R.string.conversation_safety_changed)
        }

        style == ConversationTrustPillStyle.Header -> {
            stringResource(R.string.conversation_header_trust_unverified)
        }

        else -> {
            stringResource(R.string.conversation_safety_tofu)
        }
    }
