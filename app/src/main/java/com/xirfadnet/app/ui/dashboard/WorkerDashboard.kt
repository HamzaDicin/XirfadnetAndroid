package com.xirfadnet.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.DividedRows
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.components.Part
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.RowList
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.Stat
import com.xirfadnet.app.ui.components.StatPanel
import com.xirfadnet.app.ui.components.SwitchRow
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.JobsRoute
import com.xirfadnet.app.ui.navigation.MessagesRoute
import com.xirfadnet.app.ui.navigation.MyApplicationsRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.ProfileEditRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.navigation.VerificationRoute
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

private const val RECENT = 5
private const val WHOLE = 100f

@Composable
internal fun WorkerDashboard(profile: Profile, nav: Navigator, viewModel: WorkerDashboardViewModel = hiltViewModel()) {
    val worker by viewModel.worker.collectAsStateWithLifecycle()
    val applications by viewModel.applications.collectAsStateWithLifecycle()
    val suggested by viewModel.suggested.collectAsStateWithLifecycle()
    val unread by viewModel.unread.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    DashboardPage(profile, listOfNotNull(worker, applications, suggested), viewModel::refresh) {
        Column(Modifier.gutter(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Part(worker, viewModel::refresh, { SkeletonBox(Modifier.fillMaxWidth().height(82.dp)) }) {
                AvailabilityCard(it.availability, viewModel::setAvailable)
            }
            val all = applications.value
            val accepted = all?.count { it.status == ApplicationStatus.Accepted }
            StatPanel(
                listOf(
                    Stat(stringResource(R.string.dashboard_applicationsSent), figure(all?.size, applications.loading)) { nav.open(MyApplicationsRoute) },
                    Stat(stringResource(R.string.appStatus_accepted), figure(accepted, applications.loading)) { nav.open(MyApplicationsRoute) },
                    Stat(stringResource(R.string.dashboard_unreadMessages), figure(unread.messages, applications.loading)) { nav.openTab(MessagesRoute) },
                    Stat(stringResource(R.string.dashboard_reviews), figure(worker.value?.reviewCount, worker.loading)) {
                        nav.open(WorkerDetailRoute(profile.id))
                    },
                ),
                compact = true,
            )
            TitledCard(stringResource(R.string.dashboard_recentApplications), action = { ViewAll { nav.open(MyApplicationsRoute) } }) {
                Part(applications, viewModel::refresh, { SkeletonBox(Modifier.fillMaxWidth().height(96.dp)) }) { RecentApplications(it, nav) }
            }
        }
        worker.value?.let { Suggestions(it, suggested, viewModel, nav, Modifier.padding(top = 16.dp)) }
        worker.value?.let {
            Column(Modifier.gutter().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                StrengthCard(profile, it, nav)
                if (it.reviewCount > 0) {
                    XnCard {
                        Text(
                            stringResource(R.string.dashboard_yourRating), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        RatingStars(it.avgRating, currentLanguage(), count = it.reviewCount, starSize = 20.dp)
                    }
                }
            }
        }
    }
}

/** Whether employers see the worker as free; a tap changes it at once. */
@Composable
private fun AvailabilityCard(availability: Availability, onChange: (Boolean) -> Unit) {
    val available = availability == Availability.Available
    XnCard(padding = 16.dp) {
        SwitchRow(
            stringResource(R.string.dashboard_availability), available, onChange, strong = true,
            description = stringResource(if (available) R.string.dashboard_availableText else R.string.dashboard_busyText),
        )
    }
}

@Composable
private fun RecentApplications(all: List<MyApplication>, nav: Navigator) {
    val lang = currentLanguage()
    if (all.isEmpty()) {
        EmptyState(stringResource(R.string.myApps_empty), compact = true) {
            XnButton(stringResource(R.string.myApps_browse), { nav.openTab(JobsRoute()) }, size = ButtonSize.Small, icon = Lucide.Search)
        }
        return
    }
    DividedRows(all.take(RECENT)) { application ->
        val job = application.job
        Row(
            (if (job != null) Modifier.clickable { nav.open(JobDetailRoute(job.id)) } else Modifier).fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    job?.title ?: stringResource(R.string.myApps_jobRemoved), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (job != null) FontWeight.Medium else FontWeight.Normal),
                    color = if (job != null) siteColors.foreground else siteColors.mutedText,
                )
                TimeText(Formatters.timeAgo(application.updatedAt, lang))
            }
            ApplicationStatusBadge(application.status)
        }
    }
}

/** Open jobs in the worker's own trade. */
@Composable
private fun Suggestions(worker: WorkerProfile, suggested: Loaded<List<Job>>?, viewModel: WorkerDashboardViewModel, nav: Navigator, modifier: Modifier) {
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(stringResource(R.string.dashboard_suggestedJobs), Modifier.gutter())
        when {
            worker.mainTradeId == null -> EmptyState(stringResource(R.string.dashboard_setTrade), Modifier.gutter(), Lucide.Briefcase) {
                XnButton(stringResource(R.string.nav_editProfile), { nav.open(ProfileEditRoute) }, size = ButtonSize.Small)
            }
            suggested == null -> JobsSkeleton()
            suggested.value == null && suggested.error != null && !suggested.loading ->
                RefreshFailed(suggested.error, viewModel::refresh, Modifier.gutter())
            suggested.value == null -> JobsSkeleton()
            suggested.value.isEmpty() -> EmptyState(stringResource(R.string.dashboard_noSuggested), Modifier.gutter(), Lucide.Briefcase) {
                XnButton(stringResource(R.string.myApps_browse), { nav.openTab(JobsRoute()) }, kind = ButtonKind.Outline, size = ButtonSize.Small)
            }
            else -> RowList(suggested.value) { JobCard(it, ref, { nav.open(JobDetailRoute(it.id)) }) }
        }
    }
}

@Composable
private fun JobsSkeleton() = SkeletonBox(Modifier.gutter().fillMaxWidth().height(160.dp))

/** How complete the profile is, and what is missing. */
@Composable
private fun StrengthCard(profile: Profile, worker: WorkerProfile, nav: Navigator) {
    val c = siteColors
    val small = MaterialTheme.typography.bodyMedium
    val checks = profileChecks(profile, worker)
    val percent = profileStrength(checks)
    TitledCard(stringResource(R.string.dashboard_profileStrength)) {
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Text(stringResource(R.string.dashboard_complete), style = small, color = c.mutedText, modifier = Modifier.weight(1f))
                Text(Formatters.number(percent, currentLanguage()) + "%", style = small.copy(fontWeight = FontWeight.Bold))
            }
            Box(Modifier.fillMaxWidth().height(6.dp).background(c.muted, CircleShape)) {
                Box(Modifier.fillMaxWidth(percent / WHOLE).fillMaxHeight().background(c.primary, CircleShape))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            checks.forEach { check ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (check.done) Lucide.CheckCircle else Lucide.Circle, tint = if (check.done) c.success else c.mutedText,
                        contentDescription = stringResource(if (check.done) R.string.common_yes else R.string.common_no), modifier = Modifier.size(16.dp),
                    )
                    Text(stringResource(check.label), style = small, color = if (check.done) c.mutedText else c.foreground)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val wide = Modifier.fillMaxWidth()
            XnButton(stringResource(R.string.nav_editProfile), { nav.open(ProfileEditRoute) }, wide, size = ButtonSize.Small)
            if (!worker.isVerified) {
                XnButton(
                    stringResource(R.string.dashboard_getVerified), { nav.open(VerificationRoute) }, wide,
                    kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.ShieldCheck,
                )
            }
            XnButton(
                stringResource(R.string.tenders_browse), { nav.openTab(TendersRoute) }, wide,
                kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.FileText,
            )
        }
    }
}
