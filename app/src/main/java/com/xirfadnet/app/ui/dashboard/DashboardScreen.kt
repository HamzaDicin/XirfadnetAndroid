package com.xirfadnet.app.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.SectionHeader
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.theme.LocalExtraColors

fun roleLabel(role: Role): Int = when (role) {
    Role.Worker -> R.string.roles_worker
    Role.Employer -> R.string.roles_employer
    Role.Admin -> R.string.roles_admin
}

data class DashboardActions(
    val editProfile: () -> Unit,
    val account: () -> Unit,
    val about: () -> Unit,
    val contact: () -> Unit,
    val publicProfile: (String) -> Unit,
    val job: (String) -> Unit,
    val jobs: () -> Unit,
    val workers: () -> Unit,
    val tenders: () -> Unit,
    val myTenders: () -> Unit,
    val myApplications: () -> Unit,
    val myJobs: () -> Unit,
    val postJob: () -> Unit,
    val applicants: (String) -> Unit,
    val favourites: () -> Unit,
    val verification: () -> Unit,
    val messages: () -> Unit,
    val message: (String) -> Unit,
)

@Composable
private fun LinkRow(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, contentDescription = null)
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** Signed-in home: worker or employer dashboard (Dashboard.tsx), then account links. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(signedIn: AuthState.SignedIn, actions: DashboardActions, viewModel: DashboardViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val profile = signedIn.profile
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    PullToRefreshBox(state.refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (profile?.isSuspended == true) ErrorBanner(stringResource(R.string.account_suspendedBanner))
            Column {
                Text(
                    stringResource(R.string.dashboard_welcomeBack),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    profile?.fullName?.ifBlank { null } ?: stringResource(R.string.common_myAccount),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (profile != null) Text(stringResource(roleLabel(profile.role)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (profile?.role) {
                Role.Worker -> WorkerDashboardContent(signedIn, state, ref, actions, viewModel::setAvailable)
                Role.Employer -> EmployerDashboardContent(state, ref, actions)
                else -> Unit
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (profile?.role != Role.Admin) LinkRow(Icons.Outlined.Edit, R.string.nav_editProfile, actions.editProfile)
                LinkRow(Icons.Outlined.ManageAccounts, R.string.nav_accountSettings, actions.account)
                LinkRow(Icons.Outlined.Info, R.string.nav_about, actions.about)
                LinkRow(Icons.Outlined.MailOutline, R.string.nav_contact, actions.contact)
            }
        }
    }
}

/** A number card (Stat in Dashboard.tsx); [onClick] null while the destination does not exist yet. */
@Composable
private fun Stat(icon: ImageVector, label: String, value: Long?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val lang = currentLanguage()
    XnCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, accent = false, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                if (value == null) SkeletonBox(Modifier.size(width = 40.dp, height = 24.dp))
                else Text(Formatters.number(value, lang), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
        }
    }
}

@Composable
private fun StatGrid(vararg stats: @Composable (Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        stats.toList().chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WorkerDashboardContent(
    signedIn: AuthState.SignedIn,
    state: DashboardState,
    ref: ReferenceData,
    actions: DashboardActions,
    onAvailable: (Boolean) -> Unit,
) {
    val lang = currentLanguage()
    val d = state.worker
    val worker = (d.worker as? Loadable.Ready)?.value
    val apps = (d.applications as? Loadable.Ready)?.value
    val available = worker?.availability == Availability.Available
    XnCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.dashboard_availability), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(if (available) R.string.dashboard_availableText else R.string.dashboard_busyText),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val label = stringResource(R.string.dashboard_availability)
            Switch(checked = available, onCheckedChange = onAvailable, enabled = worker != null, modifier = Modifier.semantics { contentDescription = label })
        }
    }
    StatGrid(
        { m ->
            Stat(Icons.AutoMirrored.Outlined.Assignment, stringResource(R.string.dashboard_applicationsSent), apps?.size?.toLong(), m, actions.myApplications)
        },
        { m ->
            Stat(Icons.Outlined.CheckCircle, stringResource(R.string.appStatus_accepted),
                apps?.count { it.status == ApplicationStatus.Accepted }?.toLong(), m, actions.myApplications)
        },
        { m -> Stat(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.dashboard_unreadMessages), state.unread, m, actions.messages) },
        { m ->
            Stat(Icons.Outlined.StarOutline, stringResource(R.string.dashboard_reviews), worker?.reviewCount?.toLong(), m) {
                actions.publicProfile(signedIn.userId)
            }
        },
    )
    XnCard(padding = 20.dp) {
        SectionHeader(stringResource(R.string.dashboard_recentApplications), action = {
            TextButton(onClick = actions.myApplications) { Text(stringResource(R.string.common_viewAll)) }
        })
        when (val a = d.applications) {
            Loadable.Loading -> SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
            is Loadable.Failed -> ErrorState({ actions.myApplications() }, error = a.error)
            is Loadable.Ready -> if (a.value.isEmpty()) {
                EmptyState(stringResource(R.string.myApps_empty), icon = Icons.Outlined.Inbox, action = {
                    Button(onClick = actions.jobs) { Text(stringResource(R.string.myApps_browse)) }
                })
            } else {
                a.value.take(RECENT_APPLICATIONS).forEachIndexed { i, app ->
                    if (i > 0) HorizontalDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = app.job != null) { app.job?.let { actions.job(it.id) } }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(app.job?.title ?: stringResource(R.string.myApps_jobRemoved), fontWeight = FontWeight.Medium, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = if (app.job == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            Text(
                                Formatters.timeAgo(app.updatedAt, lang),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ApplicationStatusBadge(app.status)
                    }
                }
            }
        }
    }
    SuggestedJobs(worker, d.suggested, ref, actions)
    ProfileStrengthCard(signedIn, worker, actions)
    if (worker != null && worker.reviewCount > 0) {
        XnCard(padding = 20.dp) {
            Text(stringResource(R.string.dashboard_yourRating), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            RatingStars(worker.avgRating, lang, count = worker.reviewCount, starSize = 20.dp)
        }
    }
}

/** Open jobs in the worker's trade, or a prompt to choose a trade first. */
@Composable
private fun SuggestedJobs(worker: WorkerProfile?, suggested: Loadable<List<Job>>, ref: ReferenceData, actions: DashboardActions) {
    SectionHeader(stringResource(R.string.dashboard_suggestedJobs))
    when {
        worker != null && worker.mainTradeId == null -> EmptyState(stringResource(R.string.dashboard_setTrade), icon = Icons.Outlined.WorkOutline, action = {
            Button(onClick = actions.editProfile) { Text(stringResource(R.string.nav_editProfile)) }
        })
        suggested is Loadable.Loading || worker == null -> CardSkeletons(count = 2)
        suggested is Loadable.Failed -> ErrorState(null, error = suggested.error)
        suggested is Loadable.Ready && suggested.value.isEmpty() ->
            EmptyState(stringResource(R.string.dashboard_noSuggested), icon = Icons.Outlined.WorkOutline, action = {
                OutlinedButton(onClick = actions.jobs) { Text(stringResource(R.string.myApps_browse)) }
            })
        suggested is Loadable.Ready -> suggested.value.forEach { JobCard(it, ref, onClick = { actions.job(it.id) }) }
    }
}

@Composable
private fun ProfileStrengthCard(signedIn: AuthState.SignedIn, worker: WorkerProfile?, actions: DashboardActions) {
    val extra = LocalExtraColors.current
    val checks = profileChecks(signedIn.profile, worker)
    val pct = profileStrength(checks)
    XnCard(padding = 20.dp) {
        Text(stringResource(R.string.dashboard_profileStrength), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(12.dp))
        Row {
            Text(stringResource(R.string.dashboard_complete), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("${Formatters.number(pct, currentLanguage())}%", fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { pct / PERCENT_F },
            color = extra.accent,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).clip(CircleShape),
        )
        checks.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Icon(
                    if (c.done) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (c.done) extra.success else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    stringResource(c.label),
                    style = MaterialTheme.typography.bodyMedium.copy(textDecoration = if (c.done) TextDecoration.LineThrough else null),
                    color = if (c.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        LoadingButton(stringResource(R.string.nav_editProfile), onClick = actions.editProfile, accent = true)
        if (worker != null && !worker.isVerified) {
            OutlinedButton(onClick = actions.verification, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.dashboard_getVerified), modifier = Modifier.padding(start = 6.dp))
            }
        }
        OutlinedButton(onClick = actions.tenders, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.tenders_browse), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmployerDashboardContent(state: DashboardState, ref: ReferenceData, actions: DashboardActions) {
    val lang = currentLanguage()
    val extra = LocalExtraColors.current
    val d = state.employer
    val jobs = (d.jobs as? Loadable.Ready)?.value
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = actions.postJob, colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent)) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.jobs_post), modifier = Modifier.padding(start = 6.dp))
        }
        OutlinedButton(onClick = actions.workers) {
            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.dashboard_findWorkers), modifier = Modifier.padding(start = 6.dp))
        }
        OutlinedButton(onClick = actions.myTenders) {
            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.tenders_myTendersTitle), modifier = Modifier.padding(start = 6.dp))
        }
        if (d.employer != null && !d.employer.isVerified) {
            OutlinedButton(onClick = actions.verification) {
                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.dashboard_getVerified), modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (d.employer?.isVerified == true) Pill(stringResource(R.string.common_verified), Tone.Success)
    }
    StatGrid(
        { m ->
            val open = jobs?.count { it.status == JobStatus.Open }?.toLong()
            Stat(Icons.Outlined.WorkOutline, stringResource(R.string.dashboard_openJobs), open, m, actions.myJobs)
        },
        { m -> Stat(Icons.Outlined.Groups, stringResource(R.string.dashboard_newApplicants), jobs?.sumOf { it.newApplicants }?.toLong(), m, actions.myJobs) },
        { m -> Stat(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.dashboard_unreadMessages), state.unread, m, actions.messages) },
        { m -> Stat(Icons.Outlined.FavoriteBorder, stringResource(R.string.favourites_title), d.favourites, m, actions.favourites) },
    )
    XnCard(padding = 20.dp) {
        val total = jobs?.sumOf { it.applications.size } ?: 0
        SectionHeader(
            stringResource(R.string.myJobs_title),
            subtitle = pluralStringResource(R.plurals.dashboard_totalApplications, total, total),
            action = { TextButton(onClick = actions.myJobs) { Text(stringResource(R.string.common_viewAll)) } },
        )
        when (val j = d.jobs) {
            Loadable.Loading -> SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
            is Loadable.Failed -> ErrorState(null, error = j.error)
            is Loadable.Ready -> if (j.value.isEmpty()) {
                EmptyState(stringResource(R.string.myJobs_empty), icon = Icons.Outlined.WorkOutline, description = stringResource(R.string.myJobs_emptyText))
            } else {
                j.value.take(RECENT_JOBS).forEachIndexed { i, job ->
                    if (i > 0) HorizontalDivider()
                    Column(Modifier.fillMaxWidth().clickable { actions.job(job.id) }.padding(vertical = 8.dp)) {
                        Text(job.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(ref.tradeName(job.tradeId, lang), Formatters.timeAgo(job.createdAt, lang)).filter(String::isNotBlank).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            JobStatusBadge(job.status)
                            OutlinedButton(onClick = { actions.applicants(job.id) }) {
                                Text(pluralStringResource(R.plurals.myJobs_applicants, job.applications.size, job.applications.size))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val RECENT_APPLICATIONS = 5
private const val RECENT_JOBS = 6
private const val PERCENT_F = 100f
