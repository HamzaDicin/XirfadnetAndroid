package com.xirfadnet.app.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.DividedRows
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.Part
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.Stat
import com.xirfadnet.app.ui.components.StatPanel
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.ApplicantsRoute
import com.xirfadnet.app.ui.navigation.FavouritesRoute
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.MessagesRoute
import com.xirfadnet.app.ui.navigation.MyJobsRoute
import com.xirfadnet.app.ui.navigation.MyTendersRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.VerificationRoute
import com.xirfadnet.app.ui.navigation.WorkersRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import com.xirfadnet.app.ui.work.PostJobButton

private const val SHOWN = 6

@Composable
internal fun EmployerDashboard(profile: Profile, nav: Navigator, viewModel: EmployerDashboardViewModel = hiltViewModel()) {
    val employer by viewModel.employer.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val unread by viewModel.unread.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    DashboardPage(profile, listOf(jobs, employer, favourites), viewModel::refresh) {
        Column(Modifier.gutter(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Shortcuts(employer.value?.isVerified, nav)
            val all = jobs.value
            val open = all?.count { it.status == JobStatus.Open }
            StatPanel(
                listOf(
                    Stat(stringResource(R.string.dashboard_openJobs), figure(open, jobs.loading)) { nav.open(MyJobsRoute) },
                    Stat(stringResource(R.string.dashboard_newApplicants), figure(all?.sumOf { it.newApplicants }, jobs.loading)) { nav.open(MyJobsRoute) },
                    Stat(stringResource(R.string.dashboard_unreadMessages), figure(unread.messages, jobs.loading)) { nav.openTab(MessagesRoute) },
                    Stat(stringResource(R.string.favourites_title), figure(favourites.value, favourites.loading)) { nav.open(FavouritesRoute) },
                ),
                compact = true,
            )
            val total = all?.sumOf { it.applications.size }
            TitledCard(
                stringResource(R.string.myJobs_title), note = total?.let { "· " + pluralStringResource(R.plurals.dashboard_totalApplications, it, it) },
                action = { ViewAll { nav.open(MyJobsRoute) } },
            ) {
                Part(jobs, viewModel::refresh, { SkeletonBox(Modifier.fillMaxWidth().height(96.dp)) }) { Jobs(it, ref, nav) }
            }
        }
    }
}

/** What an employer comes for. [verified] is null as long as it is not known. */
@Composable
private fun Shortcuts(verified: Boolean?, nav: Navigator) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        PostJobButton(nav)
        XnButton(stringResource(R.string.dashboard_findWorkers), { nav.openTab(WorkersRoute()) }, kind = ButtonKind.Outline, icon = Lucide.Search)
        XnButton(stringResource(R.string.tenders_myTendersTitle), { nav.open(MyTendersRoute) }, kind = ButtonKind.Outline, icon = Lucide.FileText)
        when (verified) {
            false -> XnButton(
                stringResource(R.string.dashboard_getVerified), { nav.open(VerificationRoute) }, kind = ButtonKind.Outline, icon = Lucide.ShieldCheck,
            )
            true -> Row(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(Lucide.BadgeCheck, contentDescription = null, tint = siteColors.primary, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.common_verified), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
            null -> Unit
        }
    }
}

@Composable
private fun Jobs(all: List<MyJob>, ref: ReferenceData, nav: Navigator) {
    val lang = currentLanguage()
    if (all.isEmpty()) {
        EmptyState(stringResource(R.string.myJobs_empty), icon = Lucide.Briefcase, description = stringResource(R.string.myJobs_emptyText), compact = true) {
            PostJobButton(nav, ButtonSize.Small)
        }
        return
    }
    DividedRows(all.take(SHOWN)) { job ->
        Column(Modifier.fillMaxWidth().clickable { nav.open(JobDetailRoute(job.id)) }.padding(vertical = 12.dp)) {
            Text(
                job.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TimeText(dotted(ref.tradeName(job.tradeId, lang), Formatters.timeAgo(job.createdAt, lang)))
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                val count = job.applications.size
                JobStatusBadge(job.status)
                XnButton(
                    pluralStringResource(R.plurals.myJobs_applicants, count, count), { nav.open(ApplicantsRoute(job.id)) },
                    kind = ButtonKind.Outline, size = ButtonSize.Small,
                )
            }
        }
    }
}
