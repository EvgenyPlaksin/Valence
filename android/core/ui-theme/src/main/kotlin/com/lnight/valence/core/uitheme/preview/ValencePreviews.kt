package com.lnight.valence.core.uitheme.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lnight.valence.core.uitheme.ValenceAccent
import com.lnight.valence.core.uitheme.ValenceCloverShape
import com.lnight.valence.core.uitheme.ValenceCookieShape
import com.lnight.valence.core.uitheme.ValenceLogo
import com.lnight.valence.core.uitheme.ValenceScallop6Shape
import com.lnight.valence.core.uitheme.ValenceSquircleShape
import com.lnight.valence.core.uitheme.ValenceTheme
import com.lnight.valence.core.uitheme.components.ValenceAvatar
import com.lnight.valence.core.uitheme.components.ValenceAvatarBadge
import com.lnight.valence.core.uitheme.components.ValenceAvatarShape
import com.lnight.valence.core.uitheme.components.ValenceConnectionDot
import com.lnight.valence.core.uitheme.components.ValenceConnectionState
import com.lnight.valence.core.uitheme.components.ValenceDigitTile
import com.lnight.valence.core.uitheme.components.ValencePastel
import com.lnight.valence.core.uitheme.components.ValenceTrustPill
import com.lnight.valence.core.uitheme.components.ValenceTrustState

@Preview(name = "Valence light theme", showBackground = true)
@Composable
private fun ValenceLightThemePreview() {
    ValenceTheme(darkTheme = false, dynamicColor = false) {
        PreviewSurface()
    }
}

@Preview(name = "Valence dark theme", showBackground = true)
@Composable
private fun ValenceDarkThemePreview() {
    ValenceTheme(darkTheme = true, dynamicColor = false) {
        PreviewSurface()
    }
}

@Preview(name = "Manual accent", showBackground = true)
@Composable
private fun ValenceAccentPreview() {
    ValenceTheme(darkTheme = true, dynamicColor = false, accent = ValenceAccent.Teal) {
        PreviewSurface()
    }
}

@Composable
private fun PreviewSurface() {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ValenceLogo(Modifier.size(88.dp))
        ValenceAtomsPreview()
        ValenceShapesPreview()
    }
}

@Preview(name = "Avatar states", showBackground = true)
@Composable
private fun ValenceAvatarPreview() {
    ValenceTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(12.dp)) {
            ValenceAvatar("AL", shape = ValenceAvatarShape.Cookie, pastel = ValencePastel.Periwinkle)
            ValenceAvatar(
                "MK",
                shape = ValenceAvatarShape.Clover,
                pastel = ValencePastel.Mint,
                badge = ValenceAvatarBadge.Verified,
            )
            ValenceAvatar(
                "JT",
                shape = ValenceAvatarShape.Diamond,
                pastel = ValencePastel.Coral,
                badge = ValenceAvatarBadge.Changed,
            )
        }
    }
}

@Preview(name = "Connection states", showBackground = true)
@Composable
private fun ValenceConnectionDotPreview() {
    ValenceTheme {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ValenceConnectionDot(ValenceConnectionState.Connected)
            ValenceConnectionDot(ValenceConnectionState.Connecting)
            ValenceConnectionDot(ValenceConnectionState.Offline)
        }
    }
}

@Preview(name = "Trust states", showBackground = true)
@Composable
private fun ValenceTrustPillPreview() {
    ValenceTheme {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ValenceTrustPill(ValenceTrustState.Verified)
            ValenceTrustPill(ValenceTrustState.Unverified)
            ValenceTrustPill(ValenceTrustState.Changed)
        }
    }
}

@Preview(name = "Safety digit tiles", showBackground = true)
@Composable
private fun ValenceDigitTilePreview() {
    ValenceTheme {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ValenceDigitTile("12345")
            ValenceDigitTile("67890", highlighted = true)
        }
    }
}

@Preview(name = "Expressive shapes", showBackground = true)
@Composable
private fun ValenceShapesPreview() {
    ValenceTheme {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary, ValenceCookieShape))
            Spacer(Modifier.size(56.dp).background(MaterialTheme.colorScheme.primaryContainer, ValenceCloverShape))
            Spacer(Modifier.size(56.dp).background(MaterialTheme.colorScheme.secondaryContainer, ValenceScallop6Shape))
            Spacer(Modifier.size(56.dp).background(MaterialTheme.colorScheme.tertiaryContainer, ValenceSquircleShape))
        }
    }
}

@Composable
private fun ValenceAtomsPreview() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValenceAvatar("VA")
            ValenceAvatar("VB", shape = ValenceAvatarShape.Squircle, pastel = ValencePastel.Amber)
            ValenceAvatar("VC", shape = ValenceAvatarShape.Pill, pastel = ValencePastel.Lavender)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValenceTrustPill(ValenceTrustState.Verified)
            ValenceTrustPill(ValenceTrustState.Unverified)
            ValenceTrustPill(ValenceTrustState.Changed)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValenceDigitTile("04217")
            ValenceDigitTile("93608", highlighted = true)
        }
    }
}
