package com.lnight.valence.core.model

enum class AccentKey(
    val storageKey: String,
) {
    ElectricIndigo("electric"),
    RoyalBlue("royal"),
    Violet("violet"),
    Teal("teal"),
    Emerald("emerald"),
    Rose("rose"),
    Amber("amber"),
}

enum class ThemeMode(
    val storageKey: String,
) {
    System("system"),
    Dark("dark"),
    Light("light"),
}

data class AppPreferences(
    val nickname: String? = null,
    val dynamicColor: Boolean = true,
    val accentKey: AccentKey = AccentKey.ElectricIndigo,
    val themeMode: ThemeMode = ThemeMode.System,
    val appLockEnabled: Boolean = false,
    val appLockTimeoutMinutes: Int = 0,
    val notificationContentMode: NotificationContentMode = NotificationContentMode.HIDDEN_CONTENT,
    val instantBackgroundDelivery: Boolean = false,
)
