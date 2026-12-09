package com.xirfadnet.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.WorkOutline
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.xirfadnet.app.ui.theme.LocalExtraColors

/** The app language of the current configuration (follows per-app locale changes). */
@Composable
fun currentLanguage(): AppLanguage = AppLanguage.fromTag(ConfigurationCompat.getLocales(LocalConfiguration.current)[0]?.language)

@Composable
fun MetaItem(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun accentText() = if (LocalExtraColors.current.isDark) LocalExtraColors.current.accent else androidx.compose.ui.graphics.Color(0xFFC2410C)

/** JobCard.tsx */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobCard(job: Job, ref: ReferenceData, onClick: () -> Unit, modifier: Modifier = Modifier, showStatus: Boolean = false) {
    val lang = currentLanguage()
    XnCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(tradeIcon(ref.trade(job.tradeId)?.icon))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(job.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                job.employer?.let { emp ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(emp.displayName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (emp.employerProfile?.isVerified == true) VerifiedIcon(size = 14.dp)
                    }
                }
            }
            if (showStatus) JobStatusBadge(job.status)
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (job.locationId != null) MetaItem(Icons.Outlined.Place, ref.locationName(job.locationId, lang))
            MetaItem(Icons.Outlined.Groups, pluralStringResource(R.plurals.jobs_workersNeeded, job.workersNeeded, job.workersNeeded))
            job.startDate?.let { MetaItem(Icons.Outlined.CalendarMonth, Formatters.date(it, lang)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(money(job.payAmount, lang, perDay = job.payType == PayType.Daily), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (job.payType == PayType.Fixed) {
                    Text(stringResource(R.string.jobs_payFixed), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(Formatters.timeAgo(job.createdAt, lang), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** WorkerCard.tsx */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkerCard(worker: WorkerSummary, ref: ReferenceData, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val lang = currentLanguage()
    XnCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            Avatar(worker.avatarUrl, worker.fullName, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(worker.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (worker.isVerified) VerifiedIcon()
                }
                Text(
                    ref.tradeName(worker.mainTradeId, lang).ifEmpty { stringResource(R.string.workers_noTrade) },
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = accentText(), maxLines = 1,
                )
                RatingStars(worker.avgRating, lang, count = worker.reviewCount)
            }
        }
        if (worker.bio.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(worker.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (worker.locationId != null) MetaItem(Icons.Outlined.Place, ref.locationName(worker.locationId, lang))
            MetaItem(Icons.Outlined.WorkOutline, pluralStringResource(R.plurals.workers_yearsExp, worker.yearsExperience, worker.yearsExperience))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AvailabilityBadge(worker.availability)
            Spacer(Modifier.weight(1f))
            worker.dailyRate?.let {
                Text(money(it, lang, perDay = true), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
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

/** TenderCard.tsx */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TenderCard(tender: Tender, ref: ReferenceData, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val lang = currentLanguage()
    XnCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(if (tender.tradeId != null) tradeIcon(ref.trade(tender.tradeId)?.icon) else Icons.Outlined.Description, accent = false)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tender.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                MetaItem(Icons.Outlined.Person, tender.contactName)
            }
            if (tender.status != TenderStatus.Open) TenderStatusBadge(tender.status)
        }
        Spacer(Modifier.height(10.dp))
        Text(tender.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (tender.locationId != null) MetaItem(Icons.Outlined.Place, ref.locationName(tender.locationId, lang))
            tender.deadline?.let { MetaItem(Icons.Outlined.Event, stringResource(R.string.tenders_deadlineShort, Formatters.date(it, lang))) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(budgetText(tender.budgetMin, tender.budgetMax, lang), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Text(Formatters.timeAgo(tender.createdAt, lang), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
