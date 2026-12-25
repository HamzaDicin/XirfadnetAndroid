package com.xirfadnet.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.os.ConfigurationCompat
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.siteColors

/** The app language of the current configuration (follows per-app locale changes). */
@Composable
fun currentLanguage(): AppLanguage = AppLanguage.fromTag(ConfigurationCompat.getLocales(LocalConfiguration.current)[0]?.language)

/** An icon with a short text next to it, in quiet grey. */
@Composable
fun MetaItem(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = siteColors.mutedText)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
    }
}

/** When something happened, in small grey letters. */
@Composable
fun TimeText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, siteColors.mutedText, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal))

/** Joins the parts that are there with the website's middle dot. */
fun dotted(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")

/** The same with a [payInLine] among the parts. */
fun dotted(vararg parts: CharSequence?): AnnotatedString = buildAnnotatedString {
    parts.filterNotNull().filter { it.isNotBlank() }.forEachIndexed { i, part ->
        if (i > 0) append(" · ")
        append(part)
    }
}

/** The pay inside a line of text, its unit a little smaller (the website's <Money>). */
@Composable
fun payInLine(amount: Long, type: PayType, lang: AppLanguage): AnnotatedString {
    val unit = SpanStyle(fontSize = UNIT.em, fontWeight = FontWeight.Normal)
    return buildAnnotatedString {
        append(money(amount, lang))
        if (type == PayType.Daily) withStyle(unit) { append(stringResource(R.string.common_perDay)) }
    }
}

private const val UNIT = 0.85f

/** "7 000 FDJ / jour" or "65 000 FDJ · Prix forfaitaire": the unit grey, in the size of [unitStyle]. */
@Composable
fun payText(job: Job, lang: AppLanguage, unitStyle: TextStyle = MaterialTheme.typography.bodyMedium): AnnotatedString {
    val unit = if (job.payType == PayType.Daily) stringResource(R.string.common_perDay) else " · " + stringResource(R.string.jobs_payFixed)
    return amountText(money(job.payAmount, lang), unit, unitStyle)
}

@Composable
fun amountText(amount: String, unit: String, unitStyle: TextStyle = MaterialTheme.typography.bodyMedium): AnnotatedString {
    val quiet = SpanStyle(
        color = siteColors.mutedText, fontSize = unitStyle.fontSize, fontWeight = FontWeight.Normal, letterSpacing = unitStyle.letterSpacing,
    )
    return buildAnnotatedString {
        append(amount)
        withStyle(quiet) { append(unit) }
    }
}

@Composable
private fun figures(style: TextStyle = MaterialTheme.typography.titleMedium): TextStyle = style.merge(TabularFigures)

/** Company or person behind a job, with the tick when verified; a little softer in lists than on the [page] of the job. */
@Composable
fun EmployerLine(job: Job, modifier: Modifier = Modifier, page: Boolean = false) {
    val employer = job.employer ?: return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            employer.displayName,
            style = if (page) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            color = if (page) siteColors.foreground else siteColors.foreground.copy(alpha = SOFT),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (employer.employerProfile?.isVerified == true) VerifiedIcon(size = if (page) 16.dp else 14.dp)
    }
}

private const val SOFT = 0.8f

/** One line of a job list, set like a register: what, where, how much (JobCard.tsx). */
@Composable
fun JobCard(job: Job, ref: ReferenceData, onClick: () -> Unit, modifier: Modifier = Modifier, showStatus: Boolean = false, inset: Dp = PageGutter) {
    val lang = currentLanguage()
    val c = siteColors
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = inset, vertical = 20.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(job.title, style = MaterialTheme.typography.titleMedium)
            if (showStatus) JobStatusBadge(job.status)
        }
        EmployerLine(job, Modifier.padding(top = 4.dp))
        Text(
            dotted(
                ref.locationName(job.locationId, lang),
                pluralStringResource(R.plurals.jobs_workersNeeded, job.workersNeeded, job.workersNeeded),
                job.startDate?.let { Formatters.shortDate(it, lang) },
            ),
            style = MaterialTheme.typography.bodyMedium, color = c.mutedText, modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(payText(job, lang), style = figures(), modifier = Modifier.weight(1f).alignByBaseline())
            Text(
                Formatters.timeAgo(job.createdAt, lang),
                style = MaterialTheme.typography.bodyMedium,
                color = c.mutedText,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/** One entry of the workers directory (WorkerCard.tsx); [showBio] adds two lines of the presentation. */
@Composable
fun WorkerCard(
    worker: WorkerSummary,
    ref: ReferenceData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBio: Boolean = true,
    inset: Dp = PageGutter,
) {
    val lang = currentLanguage()
    val c = siteColors
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = inset, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Avatar(worker.avatarUrl, worker.fullName, 56.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(worker.fullName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                if (worker.isVerified) VerifiedIcon()
            }
            FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(ref.tradeName(worker.mainTradeId, lang).ifEmpty { stringResource(R.string.workers_noTrade) }, style = MaterialTheme.typography.bodyLarge)
                RatingScore(worker.avgRating, worker.reviewCount, lang)
            }
            Text(
                dotted(
                    ref.locationName(worker.locationId, lang),
                    pluralStringResource(R.plurals.workers_yearsExp, worker.yearsExperience, worker.yearsExperience),
                ),
                style = MaterialTheme.typography.bodyMedium, color = c.mutedText, modifier = Modifier.padding(top = 2.dp),
            )
            if (showBio && worker.bio.isNotBlank()) {
                Text(
                    worker.bio,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                    color = c.foreground.copy(alpha = SOFT),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                RateText(worker.dailyRate, lang)
                AvailabilityBadge(worker.availability)
            }
        }
    }
}

/** "5 000 FDJ / jour", or "on request". */
@Composable
fun RateText(rate: Long?, lang: AppLanguage, modifier: Modifier = Modifier) {
    if (rate != null) {
        Text(amountText(money(rate, lang), stringResource(R.string.common_perDay)), style = figures(), modifier = modifier)
    } else {
        Text(stringResource(R.string.workers_rateOnRequest), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, modifier = modifier)
    }
}

/** Budget text of a tender (TenderCard.tsx useBudgetText). */
@Composable
fun budgetText(min: Long?, max: Long?, lang: AppLanguage): String = when {
    min != null && max != null -> stringResource(R.string.tenders_budgetRange, Formatters.number(max, lang), Formatters.number(min, lang))
    max != null -> stringResource(R.string.tenders_budgetUpTo, Formatters.number(max, lang))
    min != null -> stringResource(R.string.tenders_budgetFrom, Formatters.number(min, lang))
    else -> stringResource(R.string.tenders_budgetOpen)
}

/** One call for tenders: project, place, budget, deadline (TenderCard.tsx). */
@Composable
fun TenderCard(tender: Tender, ref: ReferenceData, onClick: () -> Unit, modifier: Modifier = Modifier, inset: Dp = PageGutter) {
    val lang = currentLanguage()
    val c = siteColors
    val small = MaterialTheme.typography.bodyMedium
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = inset, vertical = 20.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tender.title, style = MaterialTheme.typography.titleMedium)
            if (tender.status != TenderStatus.Open) TenderStatusBadge(tender.status)
        }
        Text(tender.description, style = small, color = c.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(
            dotted(ref.tradeName(tender.tradeId, lang), tender.contactName, Formatters.timeAgo(tender.createdAt, lang)),
            style = small, color = c.mutedText, modifier = Modifier.padding(top = 4.dp),
        )
        Text(ref.locationName(tender.locationId, lang).ifEmpty { "—" }, style = small, modifier = Modifier.padding(top = 12.dp))
        Text(
            budgetText(tender.budgetMin, tender.budgetMax, lang), style = MaterialTheme.typography.titleSmall.merge(TabularFigures),
            modifier = Modifier.padding(top = 4.dp),
        )
        tender.deadline?.let {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = c.mutedText)) { append(stringResource(R.string.tenders_fDeadline) + " · ") }
                    append(Formatters.date(it, lang))
                },
                style = small, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
