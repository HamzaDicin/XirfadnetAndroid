package com.xirfadnet.app.ui.work

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.Applicant
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.JobStatusBadge
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.StarInput
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.messages.MessageButton
import com.xirfadnet.app.ui.messages.StartChat
import com.xirfadnet.app.ui.messages.rememberStartChat
import com.xirfadnet.app.ui.navigation.ApplicantsRoute
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ApplicantsState(
    val job: Loadable<Job?> = Loadable.Loading,
    val applicants: Loadable<List<Applicant>> = Loadable.Loading,
    /** worker id → rating already given for this job. */
    val ratings: Map<String, Int> = emptyMap(),
    val busy: Boolean = false,
    val refreshing: Boolean = false,
) {
    val accepted: List<Applicant>
        get() = (applicants as? Loadable.Ready)?.value.orEmpty().filter { it.application.status == ApplicationStatus.Accepted }
}

@HiltViewModel
class ApplicantsViewModel @Inject constructor(
    handle: SavedStateHandle,
    auth: AuthRepository,
    private val repository: EmployerJobsRepository,
    reference: ReferenceRepository,
) : SignedInViewModel(auth) {
    val jobId: String = handle.toRoute<ApplicantsRoute>().jobId
    private val _state = MutableStateFlow(ApplicantsState())
    val state: StateFlow<ApplicantsState> = _state.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    init {
        load()
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            _state.value = _state.value.copy(refreshing = pull, job = if (pull) _state.value.job else Loadable.Loading)
            val job = repository.own(jobId, user().userId).toLoadable()
            _state.value = _state.value.copy(job = job)
            if (job is Loadable.Ready && job.value != null) loadApplicants(markViewed = true)
            _state.value = _state.value.copy(refreshing = false)
        }
    }

    private suspend fun loadApplicants(markViewed: Boolean = false) {
        val list = repository.applicants(jobId).toLoadable()
        val ratings = (repository.ratings(jobId) as? AppResult.Success)?.value ?: _state.value.ratings
        _state.value = _state.value.copy(applicants = list, ratings = ratings)
        // Opening the list marks new applications as "viewed" (the worker is notified), as Applicants.tsx.
        val fresh = (list as? Loadable.Ready)?.value.orEmpty().filter { it.application.status == ApplicationStatus.Sent }.map { it.application.id }
        if (markViewed && fresh.isNotEmpty() && repository.markViewed(fresh) is AppResult.Success) loadApplicants()
    }

    fun setStatus(applicant: Applicant, status: ApplicationStatus) {
        viewModelScope.launch {
            when (val r = repository.setApplicationStatus(applicant.application.id, status)) {
                is AppResult.Success -> {
                    show(UiText.Res(if (status == ApplicationStatus.Accepted) R.string.applicants_accepted else R.string.applicants_rejected))
                    loadApplicants()
                }
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    fun complete(onDone: () -> Unit) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            val r = repository.setStatus(jobId, JobStatus.Completed)
            _state.value = _state.value.copy(busy = false)
            onDone()
            when (r) {
                is AppResult.Success -> {
                    show(UiText.Res(R.string.applicants_completedToast))
                    _state.value = _state.value.copy(job = repository.own(jobId, user().userId).toLoadable())
                }
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    fun review(workerId: String, rating: Int, comment: String, onDone: () -> Unit) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            val r = repository.review(jobId, workerId, user().userId, rating, comment)
            _state.value = _state.value.copy(busy = false)
            when (r) {
                is AppResult.Success -> {
                    show(UiText.Res(R.string.reviews_thanks))
                    onDone()
                    loadApplicants()
                }
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

data class ApplicantsActions(
    val worker: (String) -> Unit,
    val findWorkers: (tradeId: Int?) -> Unit,
    val message: (String) -> Unit,
    /** Opens a conversation by id. */
    val chat: (String) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplicantsScreen(actions: ApplicantsActions, viewModel: ApplicantsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmComplete by rememberSaveable { mutableStateOf(false) }
    var reviewFor by remember { mutableStateOf<Applicant?>(null) }
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    val startChat = rememberStartChat(actions.chat, actions.message)
    PullToRefreshBox(state.refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            when (val j = state.job) {
                Loadable.Loading -> item {
                    SkeletonBox(Modifier.fillMaxWidth().height(96.dp))
                    Spacer(Modifier.height(12.dp))
                    CardSkeletons()
                }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = j.error) }
                is Loadable.Ready -> {
                    val job = j.value
                    if (job == null) {
                        item { EmptyState(stringResource(R.string.jobs_notFound)) }
                    } else {
                        item { JobHeader(job, ref, state.accepted.isNotEmpty()) { confirmComplete = true } }
                        applicantItems(job, state, ref, actions, viewModel, startChat) { reviewFor = it }
                    }
                }
            }
        }
    }
    if (confirmComplete) {
        ConfirmDialog(
            title = stringResource(R.string.applicants_completeTitle),
            text = stringResource(R.string.applicants_completeText),
            confirmLabel = stringResource(R.string.common_confirm),
            onConfirm = { viewModel.complete { confirmComplete = false } },
            onDismiss = { confirmComplete = false },
            busy = state.busy,
        )
    }
    reviewFor?.let { a ->
        ReviewDialog(
            name = a.worker?.fullName.orEmpty(),
            busy = state.busy,
            onSubmit = { rating, comment -> viewModel.review(a.application.workerId, rating, comment) { reviewFor = null } },
            onDismiss = { reviewFor = null },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.applicantItems(
    job: Job,
    state: ApplicantsState,
    ref: ReferenceData,
    actions: ApplicantsActions,
    viewModel: ApplicantsViewModel,
    startChat: StartChat,
    onRate: (Applicant) -> Unit,
) {
    val list = state.applicants
    item {
        val n = (list as? Loadable.Ready)?.value?.size ?: 0
        Text(pluralStringResource(R.plurals.applicants_title, n, n), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() })
    }
    when (list) {
        Loadable.Loading -> item { CardSkeletons() }
        is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = list.error) }
        is Loadable.Ready -> if (list.value.isEmpty()) {
            item {
                EmptyState(
                    stringResource(R.string.applicants_empty),
                    icon = Icons.Outlined.Groups,
                    description = stringResource(R.string.applicants_emptyText),
                    action = { OutlinedButton(onClick = { actions.findWorkers(job.tradeId) }) { Text(stringResource(R.string.applicants_findWorkers)) } },
                )
            }
        } else {
            items(list.value, key = { it.application.id }) { a ->
                ApplicantCard(
                    a,
                    job,
                    state.ratings[a.application.workerId],
                    ref,
                    actions,
                    onStatus = { viewModel.setStatus(a, it) },
                    onRate = { onRate(a) },
                    onChat = if (startChat.busy) null else ({ startChat.start(a.application.workerId, job.id) }),
                )
            }
        }
    }
}

@Composable
private fun JobHeader(job: Job, ref: ReferenceData, canComplete: Boolean, onComplete: () -> Unit) {
    val lang = currentLanguage()
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        JobStatusBadge(job.status)
        Text(
            job.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        Text(
            listOf(
                ref.locationName(job.locationId, lang),
                money(job.payAmount, lang, perDay = job.payType == PayType.Daily),
                pluralStringResource(R.plurals.jobs_workersNeeded, job.workersNeeded, job.workersNeeded),
            ).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (job.status != JobStatus.Completed && canComplete) {
            Button(
                onClick = onComplete,
                colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.padding(top = 12.dp).height(48.dp),
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.applicants_markCompleted), modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (job.status == JobStatus.Completed) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(top = 12.dp)) {
                Text(stringResource(R.string.applicants_reviewPrompt), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApplicantCard(
    a: Applicant,
    job: Job,
    rating: Int?,
    ref: ReferenceData,
    actions: ApplicantsActions,
    onStatus: (ApplicationStatus) -> Unit,
    onRate: () -> Unit,
    onChat: (() -> Unit)?,
) {
    val lang = currentLanguage()
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val w = a.worker
    val status = a.application.status
    val completed = job.status == JobStatus.Completed
    val name = w?.fullName ?: stringResource(R.string.common_someone)
    XnCard {
        Row(verticalAlignment = Alignment.Top) {
            Avatar(w?.avatarUrl, name, 48.dp, Modifier.clickable { actions.worker(a.application.workerId) })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { actions.worker(a.application.workerId) })
                    if (w?.isVerified == true) VerifiedIcon(Modifier.align(Alignment.CenterVertically))
                    ApplicationStatusBadge(status)
                }
                if (w != null) {
                    Text(
                        ref.tradeName(w.mainTradeId, lang) + " · " + pluralStringResource(R.plurals.workers_yearsExp, w.yearsExperience, w.yearsExperience),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RatingStars(w.avgRating, lang, count = w.reviewCount)
                }
                if (a.application.message.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(a.application.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                    }
                }
                Text(Formatters.timeAgo(a.application.createdAt, lang), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (status != ApplicationStatus.Accepted && !completed) {
                Button(
                    onClick = { onStatus(ApplicationStatus.Accepted) },
                    colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = MaterialTheme.colorScheme.surface),
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.applicants_accept), modifier = Modifier.padding(start = 4.dp))
                }
            }
            if (status != ApplicationStatus.Rejected && !completed) {
                OutlinedButton(onClick = { onStatus(ApplicationStatus.Rejected) }) {
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.applicants_reject), modifier = Modifier.padding(start = 4.dp))
                }
            }
            MessageButton(stringResource(R.string.workers_message), enabled = onChat != null, onClick = { onChat?.invoke() })
            val wa = a.contact?.whatsapp?.takeIf(String::isNotBlank) ?: a.contact?.phone?.takeIf(String::isNotBlank)
            if (wa != null) {
                OutlinedButton(onClick = { Intents.open(context, whatsappLink(wa).toUri()) }) { Text(stringResource(R.string.app_whatsapp)) }
            }
            if (completed && status == ApplicationStatus.Accepted) {
                if (rating != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Filled.Star, contentDescription = null, tint = extra.accent, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.applicants_reviewed, rating), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                    }
                } else {
                    Button(onClick = onRate, colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent)) {
                        Icon(Icons.Outlined.StarOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.applicants_rate), modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewDialog(name: String, busy: Boolean, onSubmit: (Int, String) -> Unit, onDismiss: () -> Unit) {
    var rating by rememberSaveable { mutableIntStateOf(DEFAULT_RATING) }
    var comment by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.reviews_leaveTitle, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.reviews_leaveDesc), style = MaterialTheme.typography.bodyMedium)
                StarInput(rating, { rating = it })
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(COMMENT_MAX) },
                    label = { Text(stringResource(R.string.reviews_comment)) },
                    placeholder = { Text(stringResource(R.string.reviews_placeholder)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { LoadingButton(stringResource(R.string.reviews_submit), onClick = { onSubmit(rating, comment) }, loading = busy, accent = true) },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private const val DEFAULT_RATING = 5
private const val COMMENT_MAX = 1000
