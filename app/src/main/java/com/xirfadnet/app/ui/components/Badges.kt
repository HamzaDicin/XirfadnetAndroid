package com.xirfadnet.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.Role as UserRole
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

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

/**
 * The words of a user, read in the direction of their own language: French keeps its full stop at the end in the Arabic app.
 * They begin on the side where the page begins, like everything around them.
 */
@Composable
fun UserText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, maxLines: Int = Int.MAX_VALUE) {
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
    Text(
        text, modifier, color, style = style.copy(textDirection = TextDirection.Content, textAlign = side),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    )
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

/** Badges and a name next to each other, on as many lines as they need. */
@Composable
fun BadgeRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically, content = content,
)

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

@get:StringRes
val UserRole.label: Int
    get() = when (this) {
        UserRole.Worker -> R.string.roles_worker
        UserRole.Employer -> R.string.roles_employer
        UserRole.Admin -> R.string.roles_admin
    }

@get:StringRes
val JobStatus.label: Int
    get() = when (this) {
        JobStatus.Open -> R.string.jobStatus_open
        JobStatus.Filled -> R.string.jobStatus_filled
        JobStatus.Closed -> R.string.jobStatus_closed
        JobStatus.Completed -> R.string.jobStatus_completed
    }

@Composable
fun JobStatusBadge(value: JobStatus) = Pill(
    stringResource(value.label),
    when (value) {
        JobStatus.Open -> Tone.Success
        JobStatus.Filled -> Tone.Accent
        JobStatus.Closed -> Tone.Muted
        JobStatus.Completed -> Tone.Primary
    },
)

@Composable
fun TenderStatusBadge(value: TenderStatus) {
    val (label, tone) = when (value) {
        TenderStatus.Open -> R.string.tenderStatus_open to Tone.Success
        TenderStatus.Awarded -> R.string.tenderStatus_awarded to Tone.Primary
        TenderStatus.Closed -> R.string.tenderStatus_closed to Tone.Muted
    }
    Pill(stringResource(label), tone)
}

@get:StringRes
val ApplicationStatus.label: Int
    get() = when (this) {
        ApplicationStatus.Sent -> R.string.appStatus_sent
        ApplicationStatus.Viewed -> R.string.appStatus_viewed
        ApplicationStatus.Accepted -> R.string.appStatus_accepted
        ApplicationStatus.Rejected -> R.string.appStatus_rejected
    }

@Composable
fun ApplicationStatusBadge(value: ApplicationStatus) = Pill(
    stringResource(value.label),
    when (value) {
        ApplicationStatus.Sent -> Tone.Muted
        ApplicationStatus.Viewed -> Tone.Primary
        ApplicationStatus.Accepted -> Tone.Success
        ApplicationStatus.Rejected -> Tone.Danger
    },
)

@get:StringRes
val DocKind.label: Int
    get() = when (this) {
        DocKind.Id -> R.string.docKind_id
        DocKind.Certificate -> R.string.docKind_certificate
        DocKind.CompanyRegistration -> R.string.docKind_company_registration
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

/** A number in a filled orange circle (unread messages, new applicants). */
@Composable
fun CountBadge(text: String, modifier: Modifier = Modifier, background: Color = siteColors.accent, color: Color = siteColors.onAccent) {
    Text(
        text,
        color = color,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier.background(background, CircleShape).defaultMinSize(minWidth = 18.dp).padding(horizontal = 4.dp, vertical = 1.dp),
    )
}
