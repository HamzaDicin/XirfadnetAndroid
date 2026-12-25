package com.xirfadnet.app.ui.jobs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Application
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.DurationUnit
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.BackButton
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.EmployerLine
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FactList
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.payText
import com.xirfadnet.app.ui.messages.StartChat
import com.xirfadnet.app.ui.messages.rememberStartChat
import com.xirfadnet.app.ui.navigation.ApplicantsRoute
import com.xirfadnet.app.ui.navigation.JobFormRoute
import com.xirfadnet.app.ui.navigation.JobsRoute
import com.xirfadnet.app.ui.navigation.LoginRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.SignupRoute
import com.xirfadnet.app.ui.report.ShareAndReport
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors
import kotlinx.coroutines.launch

/** One job and everything needed to apply (JobView.tsx). */
@Composable
fun JobDetailScreen(nav: Navigator, viewModel: JobDetailViewModel = hiltViewModel()) {
    val job by viewModel.job.collectAsStateWithLifecycle()
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val application by viewModel.application.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    val applyBox = remember { BringIntoViewRequester() }
    ScrollPage(job.loading, viewModel::refresh) {
        BackButton(nav::back, Modifier.gutter().padding(bottom = 8.dp))
        val value = job.value
        Column(Modifier.gutter()) {
            when {
                value != null -> {
                    job.error?.let { RefreshFailed(it, viewModel::refresh, Modifier.padding(bottom = 16.dp)) }
                    JobHead(value, ref, currentLanguage(), canApply(value, auth, application), applyBox)
                    JobFacts(value, ref, currentLanguage())
                    Column(Modifier.padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ApplyBox(value, auth, application, viewModel, nav, Modifier.bringIntoViewRequester(applyBox))
                        EmployerBox(value)
                    }
                    ShareAndReport(
                        value.title, viewModel.shareUrl, ReportTarget.Job, value.id, auth, mine = auth.user?.userId == value.employerId,
                        next = "/jobs/${value.id}", nav, Modifier.padding(top = 12.dp),
                    )
                }
                job.loading -> JobSkeleton()
                job.error?.kind == ErrorKind.NotFound -> EmptyState(stringResource(R.string.jobs_notFound), icon = Lucide.Briefcase) {
                    XnButton(stringResource(R.string.jobs_backToList), { nav.openTab(JobsRoute()) })
                }
                else -> ErrorState(viewModel::refresh, error = job.error)
            }
        }
    }
}

@Composable
private fun JobSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SkeletonBox(Modifier.fillMaxWidth(fraction = 0.66f).height(32.dp))
        SkeletonBox(Modifier.fillMaxWidth(fraction = 0.33f).height(16.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(160.dp))
    }
}

/** Visitors may (they are asked to log in); workers when it is known that they have not applied yet. */
private fun canApply(job: Job, auth: AuthState, application: Loaded<Applied>): Boolean = job.status == JobStatus.Open && when (val user = auth.user) {
    null -> auth == AuthState.SignedOut
    else -> user.userId != job.employerId && auth.role == Role.Worker && user.profile?.isSuspended == false &&
        application.value?.let { it.application == null } == true
}

@Composable
private fun JobHead(job: Job, ref: ReferenceData, lang: AppLanguage, canApply: Boolean, applyBox: BringIntoViewRequester) {
    val scope = rememberCoroutineScope()
    val small = MaterialTheme.typography.bodyMedium
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        ref.tradeName(job.tradeId, lang).takeIf { it.isNotEmpty() }?.let { Text(it, style = small.copy(fontWeight = FontWeight.Medium)) }
        Text(stringResource(R.string.jobs_posted, Formatters.timeAgo(job.createdAt, lang)), style = small, color = siteColors.mutedText)
        if (job.status != JobStatus.Open) JobStatusBadge(job.status)
        if (!job.isApproved) Text(stringResource(R.string.jobs_pendingApproval), style = small, color = siteColors.mutedText)
    }
    Text(job.title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    EmployerLine(job, Modifier.padding(top = 8.dp), page = true)
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val perDay = job.payType == PayType.Daily
        Text(payText(job, lang, MaterialTheme.typography.bodyLarge), style = MaterialTheme.typography.headlineMedium.merge(TabularFigures))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ListenButton(
                listOfNotNull(
                    job.title,
                    job.employer?.displayName,
                    ref.locationName(job.locationId, lang),
                    stringResource(R.string.common_djf, job.payAmount.toString()) + if (perDay) stringResource(R.string.common_perDay) else "",
                    job.description,
                ).filter { it.isNotBlank() }.joinToString(". "),
            )
            if (canApply) XnButton(stringResource(R.string.jobs_apply), { scope.launch { applyBox.bringIntoView() } }, kind = ButtonKind.Accent)
        }
    }
}

@Composable
private fun JobFacts(job: Job, ref: ReferenceData, lang: AppLanguage) {
    val none = stringResource(R.string.app_none)
    val duration = job.durationValue?.let { n ->
        val unit = when (job.durationUnit) {
            DurationUnit.Days -> R.plurals.duration_days
            DurationUnit.Weeks -> R.plurals.duration_weeks
            DurationUnit.Months -> R.plurals.duration_months
        }
        pluralStringResource(unit, n, n)
    }
    FactList(
        listOf(
            stringResource(R.string.jobs_location) to ref.locationName(job.locationId, lang).ifEmpty { none },
            stringResource(R.string.jobs_workers) to pluralStringResource(R.plurals.jobs_workersNeeded, job.workersNeeded, job.workersNeeded),
            stringResource(R.string.jobs_startDate) to (job.startDate?.let { Formatters.date(it, lang) } ?: stringResource(R.string.jobs_flexible)),
            stringResource(R.string.jobs_duration) to (duration ?: none),
        ),
    )
    Text(
        stringResource(R.string.jobs_description), style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 36.dp).semantics { heading() },
    )
    Text(
        job.description, style = MaterialTheme.typography.reading, color = siteColors.foreground.copy(alpha = BODY),
        modifier = Modifier.padding(top = 12.dp),
    )
}

/** The text of a description is a little softer than titles. */
private const val BODY = 0.85f

/** What the reader of the page can do: manage their job, apply, or first log in. Employers see nothing here. */
@Composable
private fun ApplyBox(job: Job, auth: AuthState, application: Loaded<Applied>, viewModel: JobDetailViewModel, nav: Navigator, modifier: Modifier) {
    val user = auth.user
    when {
        user != null && user.userId == job.employerId -> Box(stringResource(R.string.jobs_yourJob), modifier) {
            XnButton(stringResource(R.string.jobs_viewApplicants), { nav.open(ApplicantsRoute(job.id)) }, Modifier.fillMaxWidth(), icon = Lucide.Users)
            XnButton(
                stringResource(R.string.common_edit), { nav.open(JobFormRoute(job.id)) }, Modifier.fillMaxWidth(),
                kind = ButtonKind.Outline, icon = Lucide.Pencil,
            )
        }
        auth.role == Role.Worker -> Box(stringResource(R.string.apply_title), modifier) {
            val applied = application.value
            when {
                applied?.application != null -> SentApplication(job, applied.application, viewModel, rememberStartChat(nav))
                applied == null && application.loading -> SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
                applied == null -> ErrorState(viewModel::checkApplication, error = application.error)
                job.status != JobStatus.Open ->
                    Text(stringResource(R.string.apply_closed), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
                user?.profile?.isSuspended == true ->
                    Text(stringResource(R.string.errors_suspended), style = MaterialTheme.typography.bodyMedium, color = siteColors.danger)
                else -> ApplicationForm(viewModel)
            }
        }
        auth == AuthState.SignedOut -> Box(stringResource(R.string.apply_title), modifier, stringResource(R.string.apply_loginPrompt)) {
            XnButton(stringResource(R.string.nav_signup), { nav.open(SignupRoute()) }, Modifier.fillMaxWidth(), kind = ButtonKind.Accent)
            // Logging in comes back to this job
            XnButton(
                stringResource(R.string.nav_login), { nav.open(LoginRoute(next = "/jobs/${job.id}")) }, Modifier.fillMaxWidth(), kind = ButtonKind.Outline,
            )
        }
    }
}

@Composable
private fun Box(title: String, modifier: Modifier, text: String? = null, content: @Composable ColumnScope.() -> Unit) {
    XnCard(modifier, filled = false) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
        if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, modifier = Modifier.padding(top = 6.dp))
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

private const val MESSAGE_MAX = 1000

@Composable
private fun ApplicationForm(viewModel: JobDetailViewModel) {
    val message by viewModel.message.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    FormField(
        message, { viewModel.message.value = it.take(MESSAGE_MAX) }, R.string.apply_message,
        placeholder = stringResource(R.string.apply_placeholder), singleLine = false,
    )
    LoadingButton(stringResource(R.string.apply_submit), viewModel::apply, Modifier.padding(top = 4.dp), loading = busy, accent = true, icon = Lucide.Send)
}

@Composable
private fun SentApplication(job: Job, application: Application, viewModel: JobDetailViewModel, chat: StartChat) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val small = MaterialTheme.typography.bodyMedium
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Lucide.CheckCircle, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.apply_already), style = small.copy(fontWeight = FontWeight.Medium))
    }
    Hairline(Modifier.padding(top = 4.dp))
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.apply_status), style = small, color = siteColors.mutedText, modifier = Modifier.weight(1f))
        ApplicationStatusBadge(application.status)
    }
    XnButton(
        stringResource(R.string.jobs_messageEmployer), { chat.start(job.employerId, job.id) }, Modifier.fillMaxWidth(),
        kind = ButtonKind.Outline, icon = Lucide.MessageCircle, loading = chat.busy,
    )
    if (application.status != ApplicationStatus.Accepted) {
        XnButton(
            stringResource(R.string.apply_withdraw), viewModel::withdraw, Modifier.fillMaxWidth(),
            kind = ButtonKind.Ghost, contentColor = siteColors.danger, loading = busy,
        )
    }
}

@Composable
private fun EmployerBox(job: Job) {
    val employer = job.employer ?: return
    val profile = employer.employerProfile
    XnCard(filled = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(employer.avatarUrl, employer.displayName, 48.dp)
            Column {
                Text(stringResource(R.string.jobs_postedBy), style = MaterialTheme.typography.bodySmall, color = siteColors.mutedText)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        employer.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (profile?.isVerified == true) VerifiedIcon()
                }
                Text(
                    stringResource(if (profile?.employerType == EmployerType.Company) R.string.employerType_company else R.string.employerType_individual),
                    style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
                )
            }
        }
    }
}
