package com.xirfadnet.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.xirfadnet.app.R

/** IBM Plex Sans Arabic for Arabic, as on the website; the system font for Latin languages. */
val PlexArabic = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

fun typography(arabic: Boolean): Typography {
    val base = Typography()
    if (!arabic) return base.withBoldTitles()
    fun TextStyle.plex() = copy(fontFamily = PlexArabic, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
    return Typography(
        displayLarge = base.displayLarge.plex(),
        displayMedium = base.displayMedium.plex(),
        displaySmall = base.displaySmall.plex(),
        headlineLarge = base.headlineLarge.plex(),
        headlineMedium = base.headlineMedium.plex(),
        headlineSmall = base.headlineSmall.plex(),
        titleLarge = base.titleLarge.plex(),
        titleMedium = base.titleMedium.plex(),
        titleSmall = base.titleSmall.plex(),
        bodyLarge = base.bodyLarge.plex(),
        bodyMedium = base.bodyMedium.plex(),
        bodySmall = base.bodySmall.plex(),
        labelLarge = base.labelLarge.plex(),
        labelMedium = base.labelMedium.plex(),
        labelSmall = base.labelSmall.plex(),
    ).withBoldTitles()
}

private fun Typography.withBoldTitles() = copy(
    headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
)
