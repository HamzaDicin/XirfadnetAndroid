package com.xirfadnet.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Agriculture
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.FormatPaint
import androidx.compose.material.icons.outlined.Foundation
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Hardware
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WaterDrop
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.ui.theme.LocalExtraColors
import kotlin.math.roundToInt

/** Lucide icon names stored in trades.icon → Material equivalents; unknown names fall back to the hammer, as on the website. */
val TRADE_ICONS: Map<String, ImageVector> = mapOf(
    "brick-wall" to Icons.Outlined.Foundation,
    "hammer" to Icons.Outlined.Hardware,
    "zap" to Icons.Outlined.ElectricBolt,
    "droplets" to Icons.Outlined.WaterDrop,
    "paint-roller" to Icons.Outlined.FormatPaint,
    "flame" to Icons.Outlined.LocalFireDepartment,
    "grid-3x3" to Icons.Outlined.GridOn,
    "construction" to Icons.Outlined.Construction,
    "tractor" to Icons.Outlined.Agriculture,
    "hard-hat" to Icons.Outlined.Engineering,
    "clipboard-check" to Icons.Outlined.AssignmentTurnedIn,
    "paintbrush" to Icons.Outlined.Brush,
    "fan" to Icons.Outlined.Air,
    "wrench" to Icons.Outlined.Build,
)

fun tradeIcon(name: String?): ImageVector = name?.let { TRADE_ICONS[it] } ?: Icons.Outlined.Hardware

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
        Icons.Outlined.Verified,
        contentDescription = stringResource(R.string.common_verified),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(size),
    )
}

enum class Tone { Success, Accent, Muted, Primary, Danger }

@Composable
private fun toneColors(tone: Tone): Pair<Color, Color> {
    val extra = LocalExtraColors.current
    val cs = MaterialTheme.colorScheme
    return when (tone) {
        Tone.Success -> extra.success.copy(alpha = 0.14f) to extra.success
        Tone.Accent -> extra.accent.copy(alpha = 0.16f) to if (extra.isDark) extra.accent else Color(0xFFB45309)
        Tone.Muted -> cs.surfaceVariant to cs.onSurfaceVariant
        Tone.Primary -> cs.primary.copy(alpha = 0.12f) to cs.primary
        Tone.Danger -> cs.errorContainer to cs.onErrorContainer
    }
}

@Composable
fun Pill(text: String, tone: Tone, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) {
    val (bg, fg) = toneColors(tone)
    Row(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun VerifiedPill() = Pill(stringResource(R.string.common_verified), Tone.Primary, leading = {
    Icon(Icons.Outlined.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
})

@Composable
fun AvailabilityBadge(value: Availability) {
    val available = value == Availability.Available
    val tone = if (available) Tone.Success else Tone.Muted
    val dot = toneColors(tone).second
    Pill(
        stringResource(if (available) R.string.availability_available else R.string.availability_busy),
        tone,
        leading = { Box(Modifier.size(6.dp).clip(CircleShape).background(dot)) },
    )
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

/** Five stars and, when [count] is given, "4.5 · 12 avis" or "Pas encore d'avis" (one TalkBack label). */
@Composable
fun RatingStars(value: Double, lang: AppLanguage, modifier: Modifier = Modifier, count: Int? = null, starSize: Dp = 14.dp) {
    val aria = stringResource(R.string.common_ratingAria, Formatters.decimal1(value, lang))
    val extra = LocalExtraColors.current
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
                for (i in 1..5) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = if (i <= filled) extra.accent else MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(starSize),
                    )
                }
            }
        }
        countText?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Up to two initials, the website's initials(). */
fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** Profile photo, or the initials on a tinted circle while loading or when there is none. */
@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val fallback: @Composable () -> Unit = {
        Box(
            Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initials(name),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = if (size >= 72.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Box(modifier.size(size).clip(CircleShape)) {
        if (url.isNullOrBlank()) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
                loading = { fallback() },
                error = { fallback() },
            )
        }
    }
}

/** The square icon tile used by job and tender cards. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, accent: Boolean = true, size: Dp = 44.dp) {
    val extra = LocalExtraColors.current
    val (bg, fg) = if (accent) {
        extra.accent.copy(alpha = 0.15f) to (if (extra.isDark) extra.accent else Color(0xFFC2410C))
    } else {
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
    }
    Box(modifier.size(size).clip(MaterialTheme.shapes.small).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(size / 2))
    }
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

/** 1–5 stars, one 48 dp radio button each (StarInput on the website). Always left-to-right. */
@Composable
fun StarInput(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val extra = LocalExtraColors.current
    val label = stringResource(R.string.reviews_rating)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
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
                        if (i <= value) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = if (i <= value) extra.accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

private const val MAX_STARS = 5
