package com.xirfadnet.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.siteColors
import kotlin.math.roundToInt

/** Icon names stored in trades.icon; unknown names fall back to the hammer, as on the website. */
val TRADE_ICONS: Map<String, ImageVector> by lazy {
    mapOf(
        "brick-wall" to Lucide.BrickWall,
        "hammer" to Lucide.Hammer,
        "zap" to Lucide.Zap,
        "droplets" to Lucide.Droplets,
        "paint-roller" to Lucide.PaintRoller,
        "flame" to Lucide.Flame,
        "grid-3x3" to Lucide.Grid,
        "construction" to Lucide.Construction,
        "tractor" to Lucide.Tractor,
        "hard-hat" to Lucide.HardHat,
        "clipboard-check" to Lucide.ClipboardCheck,
        "paintbrush" to Lucide.Paintbrush,
        "fan" to Lucide.Fan,
        "wrench" to Lucide.Wrench,
    )
}

fun tradeIcon(name: String?): ImageVector = name?.let { TRADE_ICONS[it] } ?: Lucide.Hammer

/** "12 000 FDJ" (+ " / jour"), the website's <Money>. */
@Composable
fun money(amount: Long, lang: AppLanguage, perDay: Boolean = false): String {
    val base = stringResource(R.string.common_djf, Formatters.number(amount, lang))
    return if (perDay) base + stringResource(R.string.common_perDay) else base
}

/** Keeps numbers, phones and amounts left-to-right inside Arabic text (the website's dir="ltr"). */
@Composable
fun Ltr(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { content() }
}

@Composable
fun VerifiedIcon(modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Icon(
        Lucide.BadgeCheck,
        contentDescription = stringResource(R.string.common_verified),
        tint = siteColors.primary,
        modifier = modifier.size(size),
    )
}

/** Colour of the dot in a [Pill]; [None] has no dot. */
enum class Tone { None, Success, Accent, Muted, Primary, Danger }

/** A neutral bordered label; the state is carried by its text and a small dot, never by colour alone. */
@Composable
fun Pill(text: String, tone: Tone = Tone.None, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = siteColors
    val shape = MaterialTheme.shapes.extraSmall
    Row(
        modifier.border(1.dp, c.border, shape).background(c.card, shape).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (tone != Tone.None) Dot(tone)
        if (icon != null) Icon(icon, contentDescription = null, tint = c.foreground, modifier = Modifier.size(12.dp))
        Text(text, color = if (tone == Tone.Muted) c.mutedText else c.foreground, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Dot(tone: Tone, size: Dp = 6.dp) {
    val c = siteColors
    val color = when (tone) {
        Tone.Success -> c.success
        Tone.Accent -> c.accent
        Tone.Primary -> c.primary
        Tone.Danger -> c.danger
        Tone.Muted, Tone.None -> null
    }
    if (color == null) {
        Box(Modifier.size(size).border(1.dp, c.mutedText, CircleShape))
    } else {
        Box(Modifier.size(size).background(color, CircleShape))
    }
}

@Composable
fun VerifiedPill() {
    val c = siteColors
    Row(
        Modifier.background(c.secondary, MaterialTheme.shapes.extraSmall).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Lucide.BadgeCheck, contentDescription = null, tint = c.primary, modifier = Modifier.size(12.dp))
        Text(stringResource(R.string.common_verified), color = c.onSecondary, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun AvailabilityBadge(value: Availability, modifier: Modifier = Modifier) {
    val available = value == Availability.Available
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Dot(if (available) Tone.Success else Tone.Muted, size = 8.dp)
        Text(
            stringResource(if (available) R.string.availability_available else R.string.availability_busy),
            color = if (available) siteColors.foreground else siteColors.mutedText,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun JobStatusBadge(value: JobStatus) {
    val (label, tone) = when (value) {
        JobStatus.Open -> R.string.jobStatus_open to Tone.Success
        JobStatus.Filled -> R.string.jobStatus_filled to Tone.Accent
        JobStatus.Closed -> R.string.jobStatus_closed to Tone.Muted
        JobStatus.Completed -> R.string.jobStatus_completed to Tone.Primary
    }
    Pill(stringResource(label), tone)
}

@Composable
fun TenderStatusBadge(value: TenderStatus) {
    val (label, tone) = when (value) {
        TenderStatus.Open -> R.string.tenderStatus_open to Tone.Success
        TenderStatus.Awarded -> R.string.tenderStatus_awarded to Tone.Primary
        TenderStatus.Closed -> R.string.tenderStatus_closed to Tone.Muted
    }
    Pill(stringResource(label), tone)
}

@Composable
fun ApplicationStatusBadge(value: ApplicationStatus) {
    val (label, tone) = when (value) {
        ApplicationStatus.Sent -> R.string.appStatus_sent to Tone.Muted
        ApplicationStatus.Viewed -> R.string.appStatus_viewed to Tone.Primary
        ApplicationStatus.Accepted -> R.string.appStatus_accepted to Tone.Success
        ApplicationStatus.Rejected -> R.string.appStatus_rejected to Tone.Danger
    }
    Pill(stringResource(label), tone)
}

@Composable
fun DocStatusBadge(value: DocStatus) {
    val (label, tone) = when (value) {
        DocStatus.Pending -> R.string.docStatus_pending to Tone.Accent
        DocStatus.Approved -> R.string.docStatus_approved to Tone.Success
        DocStatus.Rejected -> R.string.docStatus_rejected to Tone.Danger
    }
    Pill(stringResource(label), tone)
}

/** Compact rating for lists: "★ 4.9 (12 avis)"; nothing before the first review. */
@Composable
fun RatingScore(value: Double, count: Int, lang: AppLanguage, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val c = siteColors
    val score = Formatters.decimal1(value, lang)
    val reviews = pluralStringResource(R.plurals.common_reviewsCount, count, count)
    val aria = stringResource(R.string.common_ratingAria, score)
    Row(
        modifier.clearAndSetSemantics { contentDescription = "$aria, $reviews" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Lucide.StarFilled, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
        Text(
            buildAnnotatedString {
                withStyle(MaterialTheme.typography.labelLarge.toSpanStyle()) { append(score) }
                withStyle(MaterialTheme.typography.bodyMedium.toSpanStyle().copy(color = c.mutedText)) { append(" ($reviews)") }
            },
            style = MaterialTheme.typography.bodyMedium.merge(TabularFigures),
        )
    }
}

/** Five stars and, when [count] is given, "4.5 · 12 avis" or "Pas encore d'avis" (one TalkBack label). */
@Composable
fun RatingStars(value: Double, lang: AppLanguage, modifier: Modifier = Modifier, count: Int? = null, starSize: Dp = 14.dp) {
    val c = siteColors
    val aria = stringResource(R.string.common_ratingAria, Formatters.decimal1(value, lang))
    val countText = count?.let {
        if (it > 0) {
            Formatters.decimal1(value, lang) + " · " + pluralStringResource(R.plurals.common_reviewsCount, it, it)
        } else {
            stringResource(R.string.common_noReviews)
        }
    }
    Row(
        modifier.clearAndSetSemantics { contentDescription = listOfNotNull(aria, countText).joinToString(", ") },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Ltr {
            Row {
                val filled = value.roundToInt()
                for (i in 1..MAX_STARS) {
                    Icon(
                        if (i <= filled) Lucide.StarFilled else Lucide.Star,
                        contentDescription = null,
                        tint = if (i <= filled) c.accent else c.mutedText.copy(alpha = EMPTY_STAR_ALPHA),
                        modifier = Modifier.size(starSize),
                    )
                }
            }
        }
        countText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.mutedText) }
    }
}

/** Up to two initials, the website's initials(). */
fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** Profile photo in a small-cornered square over the person's initials, which show until (or unless) a photo arrives. */
@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val c = siteColors
    Box(
        modifier.size(size).clip(MaterialTheme.shapes.extraSmall).background(c.secondary).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials(name),
            color = c.onSecondary,
            style = when {
                size >= 80.dp -> MaterialTheme.typography.headlineLarge
                size >= 52.dp -> MaterialTheme.typography.titleLarge
                size >= 40.dp -> MaterialTheme.typography.titleSmall
                else -> MaterialTheme.typography.labelLarge
            },
            maxLines = 1,
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** A square tile with an icon (menus and admin lists). */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(modifier.size(size).background(siteColors.secondary, MaterialTheme.shapes.extraSmall), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = siteColors.primary, modifier = Modifier.size(size / 2))
    }
}

/** 1–5 stars, one 48 dp radio button each (StarInput on the website). Always left-to-right. */
@Composable
fun StarInput(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = siteColors
    val label = stringResource(R.string.reviews_rating)
    Ltr {
        Row(modifier.semantics { contentDescription = label }.selectableGroup()) {
            for (i in 1..MAX_STARS) {
                Box(
                    Modifier
                        .size(48.dp)
                        .selectable(selected = value == i, role = Role.RadioButton, onClick = { onChange(i) })
                        .semantics { contentDescription = i.toString() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (i <= value) Lucide.StarFilled else Lucide.Star,
                        contentDescription = null,
                        tint = if (i <= value) c.accent else c.mutedText.copy(alpha = EMPTY_STAR_ALPHA),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

/** A number in a filled orange circle (unread messages, new applicants). */
@Composable
fun CountBadge(text: String, modifier: Modifier = Modifier, background: Color = siteColors.accent, color: Color = siteColors.onAccent) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        maxLines = 1,
        modifier = modifier.background(background, CircleShape).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

private const val MAX_STARS = 5
private const val EMPTY_STAR_ALPHA = 0.4f
