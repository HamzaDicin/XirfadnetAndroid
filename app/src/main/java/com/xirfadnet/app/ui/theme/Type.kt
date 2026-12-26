package com.xirfadnet.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xirfadnet.app.R

/**
 * The website's two families in one file per weight: Libre Franklin for Latin letters and
 * IBM Plex Sans Arabic for Arabic, so names and titles look the same in every language.
 */
val XirfadNetSans = FontFamily(
    Font(R.font.xirfadnet_sans_regular, FontWeight.Normal),
    Font(R.font.xirfadnet_sans_medium, FontWeight.Medium),
    Font(R.font.xirfadnet_sans_semibold, FontWeight.SemiBold),
    Font(R.font.xirfadnet_sans_bold, FontWeight.Bold),
)

/** Extra line height is shared above and below the text, as in CSS. */
private val CssLineHeight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Figures of equal width, for amounts and counts that sit under each other (tabular-nums). */
val TabularFigures = TextStyle(fontFeatureSettings = "tnum")

/** The website's text sizes on phones. Headings are slightly tightened, except in Arabic, and their lines are about equally long. */
fun typography(arabic: Boolean): Typography {
    val tight = if (arabic) 0.em else (-0.024).em
    fun heading(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
        fontFamily = XirfadNetSans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tight, lineHeightStyle = CssLineHeight,
        lineBreak = LineBreak.Heading,
    )
    fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = XirfadNetSans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.em, lineHeightStyle = CssLineHeight,
    )
    return Typography(
        displayLarge = heading(36, 42),
        displayMedium = heading(34, 40),
        displaySmall = heading(32, 36), // home page title
        headlineLarge = heading(30, 36), // page and section titles
        headlineMedium = heading(24, 32), // amounts on detail pages
        headlineSmall = heading(20, 28), // sections inside a page
        titleLarge = heading(18, 28), // dialogs, smaller sections
        titleMedium = heading(17, 23), // list rows, cards
        titleSmall = text(16, 24, FontWeight.SemiBold),
        bodyLarge = text(16, 24),
        bodyMedium = text(14, 20),
        bodySmall = text(13, 18),
        labelLarge = text(14, 20, FontWeight.SemiBold), // buttons
        labelMedium = text(12, 16, FontWeight.Medium), // badges
        labelSmall = text(11, 16, FontWeight.Medium), // bottom bar
    )
}

/** The website's larger text under section titles, its wide lines for longer texts, and the slightly smaller text for figures and links. */
val Typography.lead: TextStyle get() = bodyLarge.copy(fontSize = 18.sp, lineHeight = 29.sp)
val Typography.reading: TextStyle get() = bodyLarge.copy(lineHeight = 26.sp)
/** Hints, times and other small print. */
val Typography.note: TextStyle get() = labelMedium.copy(fontWeight = FontWeight.Normal)
val Typography.compact: TextStyle get() = bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp)
