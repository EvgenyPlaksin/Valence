package com.lnight.valence.core.uitheme.components

data class ValenceAvatarStyle(
    val shape: ValenceAvatarShape,
    val pastel: ValencePastel,
)

fun valenceAvatarStyle(contactId: String?): ValenceAvatarStyle {
    if (contactId == null) {
        return ValenceAvatarStyle(ValenceAvatarShape.Cookie, ValencePastel.Lavender)
    }
    return valenceAvatarStyleFromHash(contactId.hashCode())
}

fun valenceAvatarStyleFromHash(styleKey: Int): ValenceAvatarStyle =
    ValenceAvatarStyle(
        shape = ValenceAvatarShape.entries[Math.floorMod(styleKey, ValenceAvatarShape.entries.size)],
        pastel = ValencePastel.entries[Math.floorMod(styleKey, ValencePastel.entries.size)],
    )

fun contactEmblemInitials(displayName: String?): String =
    displayName
        .orEmpty()
        .trim()
        .split(Regex("\\s+"))
        .take(2)
        .mapNotNull { it.firstOrNull() }
        .joinToString("")
        .uppercase()
