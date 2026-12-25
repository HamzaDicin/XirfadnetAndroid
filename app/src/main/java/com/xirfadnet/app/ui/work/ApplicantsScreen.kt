package com.xirfadnet.app.ui.work

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.Applicant
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.BackButton
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.DialogButtons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadedRows
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.Part
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.StarInput
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.payInLine
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.messages.StartChat
import com.xirfadnet.app.ui.messages.rememberStartChat
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.navigation.WorkersRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

private const val BEST = 5
private const val COMMENT_MAX = 1000

/** Who has applied for a job: accept or reject, write to them, and rate them when the work is done (Applicants.tsx). */
@Composable
fun ApplicantsScreen(nav: Navigator, viewModel: ApplicantsViewModel = hiltViewModel()) {
    val job by viewModel.job.collectAsStateWithLifecycle()
    val applicants by viewModel.applicants.collectAsStateWithLifecycle()
    val ratings by viewModel.ratings.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val chat = rememberStartChat(nav)
    ShowToasts(viewModel.messages, nav::say)
    if (job.error?.kind == ErrorKind.NotFound) {
        ScrollPage(job.loading, viewModel::refresh) {
            BackButton(nav::back, Modifier.gutter().padding(bottom = 20.dp))
            EmptyState(stringResource(R.string.jobs_notFound), Modifier.gutter())
        }
        return
    }
    var rated by rememberSaveable { mutableStateOf<String?>(null) }
    LoadedRows(
        applicants, { it.application.id }, viewModel::refresh,
        loading = job.loading || applicants.loading,
        empty = {
            EmptyState(stringResource(R.string.applicants_empty), icon = Lucide.Users, description = stringResource(R.string.applicants_emptyText)) {
                XnButton(
                    stringResource(R.string.applicants_findWorkers), { nav.open(WorkersRoute(trade = job.value?.tradeId)) }, kind = ButtonKind.Outline,
                )
            }
        },
        header = {
            item("job") {
                Column(Modifier.gutter().padding(bottom = 40.dp)) {
                    BackButton(nav::back, Modifier.padding(bottom = 20.dp), stringResource(R.string.myJobs_title))
                    Part(job, viewModel::refresh, { JobSkeleton() }) { value ->
                        val someoneAccepted = applicants.value.orEmpty().any { it.application.status == ApplicationStatus.Accepted }
                        JobHead(value, ref, someoneAccepted, viewModel::complete)
                    }
                }
            }
            item("applicants") {
                val count = applicants.value.orEmpty().size
                SectionTitle(
                    pluralStringResource(R.plurals.applicants_title, count, count), Modifier.gutter().padding(bottom = 12.dp),
                    MaterialTheme.typography.titleLarge,
                )
            }
        },
    ) { applicant ->
        ApplicantRow(applicant, ref, nav) {
            Answers(applicant, job.value?.status, viewModel::setStatus)
            Contact(applicant, chat, viewModel.jobId)
            if (job.value?.status == JobStatus.Completed && applicant.application.status == ApplicationStatus.Accepted) {
                Rating(ratings, { rated = applicant.application.workerId }, applicant.application.workerId)
            }
        }
    }
    rated?.let { workerId ->
        if (ratings.value?.containsKey(workerId) == true) {
            LaunchedEffect(workerId) { rated = null } // it has arrived
        } else {
            val name = applicants.value.orEmpty().firstOrNull { it.application.workerId == workerId }?.worker?.fullName.orEmpty()
            ReviewSheet(name, viewModel, workerId) { rated = null }
        }
    }
}

@Composable
private fun JobSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBox(Modifier.size(width = 72.dp, height = 24.dp))
        SkeletonBox(Modifier.fillMaxWidth(fraction = 0.66f).height(36.dp))
        SkeletonBox(Modifier.fillMaxWidth(fraction = 0.5f).height(20.dp))
    }
}

@Composable
private fun JobHead(job: Job, ref: ReferenceData, someoneAccepted: Boolean, onComplete: () -> Unit) {
    val lang = currentLanguage()
    var asking by rememberSaveable { mutableStateOf(false) }
    JobStatusBadge(job.status)
    Text(job.title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
    Text(
        dotted(
            ref.locationName(job.locationId, lang), payInLine(job.payAmount, job.payType, lang),
            pluralStringResource(R.plurals.jobs_workersNeeded, job.workersNeeded, job.workersNeeded),
        ),
        style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText, modifier = Modifier.padding(top = 8.dp),
    )
    if (job.status == JobStatus.Completed) {
        Text(
            stringResource(R.string.applicants_reviewPrompt), style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 16.dp).fillMaxWidth().background(siteColors.secondary, MaterialTheme.shapes.medium).padding(12.dp),
        )
    } else if (someoneAccepted) {
        XnButton(stringResource(R.string.applicants_markCompleted), { asking = true }, Modifier.padding(top = 16.dp).fillMaxWidth(), icon = Lucide.CheckCircle)
    }
    if (asking) {
        ConfirmDialog(
            stringResource(R.string.applicants_completeTitle), stringResource(R.string.applicants_completeText), stringResource(R.string.common_confirm),
            onConfirm = {
                asking = false
                onComplete()
            },
            onDismiss = { asking = false },
        )
    }
}

@Composable
private fun ApplicantRow(applicant: Applicant, ref: ReferenceData, nav: Navigator, actions: @Composable FlowRowScope.() -> Unit) {
    val lang = currentLanguage()
    val worker = applicant.worker
    val application = applicant.application
    val name = worker?.fullName ?: stringResource(R.string.common_someone)
    Column(
        Modifier.fillMaxWidth().clickable { nav.open(WorkerDetailRoute(application.workerId)) }.padding(horizontal = PageGutter, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(worker?.avatarUrl, name, 48.dp)
            Column(Modifier.weight(1f)) {
                BadgeRow {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    if (worker?.isVerified == true) VerifiedIcon()
                    ApplicationStatusBadge(application.status)
                }
                if (worker != null) {
                    Text(
                        dotted(
                            ref.tradeName(worker.mainTradeId, lang),
                            pluralStringResource(R.plurals.workers_yearsExp, worker.yearsExperience, worker.yearsExperience),
                        ),
                        style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
                    )
                    RatingStars(worker.avgRating, lang, count = worker.reviewCount)
                }
                if (application.message.isNotBlank()) {
                    UserText(
                        application.message, MaterialTheme.typography.bodyMedium,
                        Modifier.padding(top = 8.dp).fillMaxWidth()
                            .background(siteColors.muted.copy(alpha = MESSAGE_ALPHA), MaterialTheme.shapes.large).padding(12.dp),
                    )
                }
                TimeText(Formatters.timeAgo(application.createdAt, lang), Modifier.padding(top = 4.dp))
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically, content = actions,
        )
    }
}

private const val MESSAGE_ALPHA = 0.6f

/** Accept and reject, as long as the work is not done. The answer can be changed. */
@Composable
private fun Answers(applicant: Applicant, job: JobStatus?, onAnswer: (Applicant, ApplicationStatus) -> Unit) {
    if (job == null || job == JobStatus.Completed) return
    if (applicant.application.status != ApplicationStatus.Accepted) {
        XnButton(
            stringResource(R.string.applicants_accept), { onAnswer(applicant, ApplicationStatus.Accepted) }, size = ButtonSize.Small, icon = Lucide.Check,
        )
    }
    if (applicant.application.status != ApplicationStatus.Rejected) {
        XnButton(
            stringResource(R.string.applicants_reject), { onAnswer(applicant, ApplicationStatus.Rejected) },
            kind = ButtonKind.Outline, size = ButtonSize.Small, icon = Lucide.Close,
        )
    }
}

@Composable
private fun Contact(applicant: Applicant, chat: StartChat, jobId: String) {
    val context = LocalContext.current
    val workerId = applicant.application.workerId
    XnButton(
        stringResource(R.string.workers_message), { chat.start(workerId, jobId) }, kind = ButtonKind.Outline, size = ButtonSize.Small,
        icon = Lucide.MessageCircle, loading = chat.opens(workerId, jobId), enabled = !chat.busy,
    )
    listOf(applicant.contact?.whatsapp, applicant.contact?.phone).firstOrNull { !it.isNullOrBlank() }?.let { number ->
        XnButton(
            stringResource(R.string.app_whatsapp), { Intents.open(context, whatsappLink(number).toUri()) }, kind = ButtonKind.Outline, size = ButtonSize.Small,
        )
    }
}

/** The rating that was given, or the button to give one. Nothing as long as that is not known. */
@Composable
private fun Rating(ratings: Loaded<Map<String, Int>>, onRate: () -> Unit, workerId: String) {
    val known = ratings.value ?: return
    val given = known[workerId]
    if (given == null) {
        XnButton(stringResource(R.string.applicants_rate), onRate, kind = ButtonKind.Accent, size = ButtonSize.Small, icon = Lucide.Star)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Lucide.StarFilled, contentDescription = null, tint = siteColors.accent, modifier = Modifier.size(16.dp))
        Text(
            stringResource(R.string.applicants_reviewed, Formatters.number(given, currentLanguage())),
            style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
        )
    }
}

/** Stars and a few words about a worker. It stays open until the server has them, so that nothing written is lost. */
@Composable
private fun ReviewSheet(name: String, viewModel: ApplicantsViewModel, workerId: String, onDismiss: () -> Unit) {
    val sending by viewModel.reviewing.collectAsStateWithLifecycle()
    var rating by rememberSaveable(workerId) { mutableIntStateOf(BEST) }
    var comment by rememberSaveable(workerId) { mutableStateOf("") }
    XnSheet(
        stringResource(R.string.reviews_leaveTitle, name), onDismiss, description = stringResource(R.string.reviews_leaveDesc), busy = sending.busy,
        footer = { close ->
            DialogButtons(
                stringResource(R.string.reviews_submit), { viewModel.review(workerId, rating, comment) }, close,
                kind = ButtonKind.Accent, busy = sending.busy,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            StarInput(rating, { rating = it })
            FormField(
                comment, { comment = it.take(COMMENT_MAX) }, R.string.reviews_comment,
                placeholder = stringResource(R.string.reviews_placeholder), singleLine = false,
            )
            sending.error?.let { ErrorBanner(it.message.asString()) }
        }
    }
}
