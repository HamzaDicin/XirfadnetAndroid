package com.xirfadnet.app.ui.theme

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat

// What Android itself puts under the buttons at the bottom
private val LightScrim = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
private val DarkScrim = Color.argb(0x80, 0x1B, 0x1B, 0x1B)

/** Makes the clock and the other symbols of the phone fit the app, which can be dark on a phone that is light. */
@Composable
fun SystemBars() {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val dark = siteColors.isDark
    DisposableEffect(activity, dark) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LightScrim, DarkScrim) { dark },
        )
        onDispose { }
    }
}

/** Light symbols at the top, as long as something dark lies there over a light page. */
@Composable
fun LightStatusBar() {
    val window = LocalActivity.current?.window ?: return
    val dark = siteColors.isDark
    DisposableEffect(window, dark) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = !dark }
    }
}
