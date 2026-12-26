package com.xirfadnet.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** A CSS colour as written in the website's src/index.css ("219 83% 24%"), so a change there can be copied over. */
private fun hsl(h: Float, s: Float, l: Float) = Color.hsl(h, s / PERCENT, l / PERCENT)

private const val PERCENT = 100f

/**
 * The website's design tokens. Orange ([accent]) is kept for the one main action of a page;
 * navy ([primary]) is for every other button and for links. [deep] is the navy surface that
 * stays dark in both themes (trades, footer, admin menu).
 */
@Immutable
data class SiteColors(
    val isDark: Boolean,
    val background: Color,
    val foreground: Color,
    val card: Color,
    val popover: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val onSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    /** Orange that is readable as small text on the page background. */
    val accentText: Color,
    val muted: Color,
    val mutedText: Color,
    val danger: Color,
    val onDanger: Color,
    val success: Color,
    val border: Color,
    /** Border of inputs and outline buttons, darker than [border]. */
    val input: Color,
    val ring: Color,
    val deep: Color,
) {
    /** Longer texts are a little lighter than titles. */
    val bodyText: Color get() = foreground.copy(alpha = BODY)

    private companion object {
        const val BODY = 0.85f
    }
}

internal val LightSite = SiteColors(
    isDark = false,
    background = Color.White,
    foreground = hsl(219f, 48f, 13f),
    card = Color.White,
    popover = Color.White,
    primary = hsl(219f, 83f, 24f),
    onPrimary = Color.White,
    secondary = hsl(218f, 22f, 94f),
    onSecondary = hsl(219f, 60f, 20f),
    accent = hsl(31f, 98f, 50f),
    onAccent = hsl(219f, 60f, 11f),
    accentText = hsl(26f, 100f, 32f),
    muted = hsl(216f, 22f, 96.5f),
    mutedText = hsl(218f, 14f, 38f),
    danger = hsl(0f, 68f, 43f),
    onDanger = Color.White,
    success = hsl(157f, 70f, 26f),
    border = hsl(217f, 18f, 88f),
    input = hsl(217f, 14f, 72f),
    ring = hsl(219f, 83f, 40f),
    deep = hsl(220f, 62f, 12f),
)

internal val DarkSite = SiteColors(
    isDark = true,
    background = hsl(219f, 32f, 8f),
    foreground = hsl(216f, 24f, 93f),
    card = hsl(219f, 28f, 11.5f),
    popover = hsl(219f, 28f, 14f),
    primary = hsl(215f, 82f, 74f),
    onPrimary = hsl(219f, 60f, 10f),
    secondary = hsl(218f, 24f, 19f),
    onSecondary = hsl(216f, 24f, 93f),
    accent = hsl(31f, 98f, 54f),
    onAccent = hsl(219f, 60f, 9f),
    accentText = hsl(32f, 96f, 64f),
    muted = hsl(218f, 26f, 14f),
    mutedText = hsl(217f, 13f, 68f),
    danger = hsl(0f, 80f, 70f),
    onDanger = hsl(219f, 60f, 9f),
    success = hsl(154f, 48f, 58f),
    border = hsl(218f, 18f, 22f),
    input = hsl(218f, 16f, 36f),
    ring = hsl(215f, 82f, 74f),
    deep = hsl(219f, 40f, 5.5f),
)

/** Short messages in the website's "rich colours": green for what was done, red for what was refused. */
@Immutable
class ToastColors(val paper: Color, val border: Color, val ink: Color)

fun SiteColors.toast(done: Boolean): ToastColors = when {
    done && isDark -> ToastColors(hsl(150f, 100f, 6f), hsl(147f, 100f, 12f), hsl(150f, 86f, 65f))
    done -> ToastColors(hsl(143f, 85f, 96f), hsl(145f, 92f, 87f), hsl(140f, 100f, 27f))
    isDark -> ToastColors(hsl(358f, 76f, 10f), hsl(357f, 89f, 16f), hsl(358f, 100f, 81f))
    else -> ToastColors(hsl(359f, 100f, 97f), hsl(359f, 100f, 94f), hsl(360f, 100f, 45f))
}

internal val LocalSiteColors = staticCompositionLocalOf { LightSite }

/** The website's colours in the current theme. */
val siteColors: SiteColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSiteColors.current
