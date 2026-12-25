package com.xirfadnet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.xirfadnet.app.data.prefs.ThemeMode

/** Material's slots filled with the website's colours, for the Material pieces the app uses (menus, sheets, date picker). */
private fun SiteColors.toMaterial(): ColorScheme = (if (isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = secondary,
    onPrimaryContainer = onSecondary,
    inversePrimary = accent,
    secondary = accent,
    onSecondary = onAccent,
    secondaryContainer = secondary,
    onSecondaryContainer = onSecondary,
    tertiary = success,
    onTertiary = onPrimary,
    tertiaryContainer = secondary,
    onTertiaryContainer = onSecondary,
    background = background,
    onBackground = foreground,
    surface = card,
    onSurface = foreground,
    surfaceVariant = muted,
    onSurfaceVariant = mutedText,
    surfaceTint = card,
    inverseSurface = if (isDark) foreground else deep,
    inverseOnSurface = background,
    error = danger,
    onError = onDanger,
    errorContainer = muted,
    onErrorContainer = danger,
    outline = input,
    outlineVariant = border,
    surfaceBright = card,
    surfaceDim = muted,
    surfaceContainerLowest = card,
    surfaceContainerLow = card,
    surfaceContainer = popover,
    surfaceContainerHigh = popover,
    surfaceContainerHighest = muted,
)

private val LightScheme = LightSite.toMaterial()
private val DarkScheme = DarkSite.toMaterial()

/** Corner sizes of the website: badges 4, buttons and fields 6, cards 8, sheets 10. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp),
)

private const val SELECTION_ALPHA = 0.25f

@Composable
fun XirfadNetTheme(themeMode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val arabic = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]?.language == "ar"
    val typography = remember(arabic) { typography(arabic) }
    val colors = if (dark) DarkSite else LightSite
    CompositionLocalProvider(
        LocalSiteColors provides colors,
        LocalTextSelectionColors provides TextSelectionColors(colors.ring, colors.ring.copy(alpha = SELECTION_ALPHA)),
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = typography,
            shapes = AppShapes,
            content = content,
        )
    }
}
