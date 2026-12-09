package com.xirfadnet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.xirfadnet.app.data.prefs.ThemeMode

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Color.White,
    primaryContainer = LightSecondary,
    onPrimaryContainer = Navy,
    secondary = Orange,
    onSecondary = OnAccent,
    secondaryContainer = Color(0xFFFFE6CC),
    onSecondaryContainer = Color(0xFF5A2E00),
    tertiary = LightSuccess,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightForeground,
    surface = Color.White,
    onSurface = LightForeground,
    surfaceVariant = LightMuted,
    onSurfaceVariant = LightMutedForeground,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = LightBackground,
    surfaceContainerHigh = LightMuted,
    surfaceContainerHighest = LightSecondary,
    outline = Color(0xFF8B93A5),
    outlineVariant = LightBorder,
    error = LightError,
    onError = Color.White,
    errorContainer = Color(0xFFFBE3E3),
    onErrorContainer = Color(0xFF7A1010),
)

private val DarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = OnAccent,
    primaryContainer = DarkSecondary,
    onPrimaryContainer = DarkForeground,
    secondary = DarkAccent,
    onSecondary = OnAccent,
    secondaryContainer = Color(0xFF4A2A06),
    onSecondaryContainer = Color(0xFFFFDDB8),
    tertiary = DarkSuccess,
    onTertiary = OnAccent,
    background = DarkBackground,
    onBackground = DarkForeground,
    surface = DarkCard,
    onSurface = DarkForeground,
    surfaceVariant = DarkMuted,
    onSurfaceVariant = DarkMutedForeground,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkCard,
    surfaceContainer = DarkCard,
    surfaceContainerHigh = DarkMuted,
    surfaceContainerHighest = DarkSecondary,
    outline = Color(0xFF5B6478),
    outlineVariant = DarkBorder,
    error = DarkError,
    onError = Color.White,
    errorContainer = Color(0xFF4A1414),
    onErrorContainer = Color(0xFFFFDADA),
)

/** Colours Material 3 has no slot for. */
@Immutable
data class ExtraColors(val success: Color, val accent: Color, val onAccent: Color, val isDark: Boolean)

val LocalExtraColors = staticCompositionLocalOf { ExtraColors(LightSuccess, Orange, OnAccent, false) }

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun XirfadNetTheme(themeMode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
    val arabic = locale?.language == "ar"
    val extra = if (dark) ExtraColors(DarkSuccess, DarkAccent, OnAccent, true) else ExtraColors(LightSuccess, Orange, OnAccent, false)
    androidx.compose.runtime.CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = typography(arabic),
            shapes = AppShapes,
            content = content,
        )
    }
}
