package com.lnight.valence.navigation

import android.view.Window
import android.view.WindowManager

internal fun applyAppLockWindowSecurity(
    window: Window,
    enabled: Boolean,
) {
    if (enabled) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
