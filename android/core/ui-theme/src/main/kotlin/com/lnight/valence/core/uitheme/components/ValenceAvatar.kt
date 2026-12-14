@file:Suppress("MagicNumber")

package com.lnight.valence.core.uitheme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnight.valence.core.uitheme.LocalValenceThemeColors
import com.lnight.valence.core.uitheme.R
import com.lnight.valence.core.uitheme.ValenceCloverShape
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.ValenceSquircleShape

enum class ValenceAvatarShape {
    Cookie,
    Clover,
    Squircle,
    Pill,
    Diamond,
}

enum class ValencePastel(
    val background: Color,
    val foreground: Color,
) {
    Periwinkle(Color(0xFFC9C4FF), Color(0xFF231B7A)),
    Mint(Color(0xFF9FEBD4), Color(0xFF00382C)),
    Coral(Color(0xFFFFB8A6), Color(0xFF5C1A0B)),
    Amber(Color(0xFFFFD58C), Color(0xFF4A2C00)),
    Lavender(Color(0xFFEBCBFF), Color(0xFF3F1667)),
}

enum class ValenceAvatarBadge {
    Verified,
    Changed,
}

@Composable
fun ValenceAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    shape: ValenceAvatarShape = ValenceAvatarShape.Cookie,
    pastel: ValencePastel = ValencePastel.Lavender,
    staticColor: Color? = null,
    badge: ValenceAvatarBadge? = null,
    size: Dp = 48.dp,
) {
    val backgroundColor = staticColor ?: pastel.background
    val foregroundColor =
        if (staticColor == null) {
            pastel.foreground
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        AvatarShape(shape, backgroundColor, Modifier.fillMaxSize())
        Text(
            text = initials,
            color = foregroundColor,
            fontSize = (size.value * 0.35f).sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            maxLines = 1,
        )
        when (badge) {
            ValenceAvatarBadge.Verified -> VerifiedBadge()
            ValenceAvatarBadge.Changed -> ChangedBadge()
            null -> Unit
        }
    }
}

@Composable
fun ValenceContactEmblem(
    displayName: String?,
    avatarStyle: ValenceAvatarStyle,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    badge: ValenceAvatarBadge? = null,
) {
    ValenceAvatar(
        initials = contactEmblemInitials(displayName),
        modifier = modifier,
        shape = avatarStyle.shape,
        pastel = avatarStyle.pastel,
        badge = badge,
        size = size,
    )
}

@Composable
private fun BoxScope.AvatarShape(
    shape: ValenceAvatarShape,
    color: Color,
    modifier: Modifier,
) {
    val shapeModifier =
        when (shape) {
            ValenceAvatarShape.Cookie -> {
                modifier.clip(ValenceCookieShape)
            }

            ValenceAvatarShape.Clover -> {
                modifier.clip(ValenceCloverShape)
            }

            ValenceAvatarShape.Squircle -> {
                modifier.clip(ValenceSquircleShape)
            }

            ValenceAvatarShape.Pill -> {
                modifier
                    .padding(horizontal = 4.dp)
                    .rotate(-28f)
                    .clip(CircleShape)
            }

            ValenceAvatarShape.Diamond -> {
                modifier
                    .padding(6.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(percent = 32))
            }
        }
    Box(
        modifier =
            shapeModifier
                .align(Alignment.Center)
                .background(color),
    )
}

@Composable
private fun BoxScope.VerifiedBadge() {
    val themeColors = LocalValenceThemeColors.current
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .size(18.dp)
                .clip(CircleShape)
                .background(themeColors.success)
                .then(Modifier.padding(2.5.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_symbol_verified_user),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            tint = themeColors.onSuccess,
        )
    }
}

@Composable
private fun BoxScope.ChangedBadge() {
    val themeColors = LocalValenceThemeColors.current
    Box(
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .padding(1.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_symbol_gpp_bad),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(1.dp),
            tint = themeColors.warning,
        )
    }
}
