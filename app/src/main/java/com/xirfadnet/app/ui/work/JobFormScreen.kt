package com.xirfadnet.app.ui.work

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.DurationUnit
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobInput
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.navigation.JobFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Limits of JobForm.tsx (zod) and the SQL checks. */
object JobRules {
    const val TITLE_MIN = 3
    const val TITLE_MAX = 120
    const val DESCRIPTION_MIN = 10
    const val DESCRIPTION_MAX = 4000
    const val WORKERS_MIN = 1L
    const val WORKERS_MAX = 500L
    const val DURATION_MIN = 1L
    const val DURATION_MAX = 1000L
    const val PAY_MAX = 100_000_000L
}

/** The job form as text fields hold it. */
data class JobForm(
    val title: String = "",
    val tradeId: Int? = null,
    val description: String = "",
    val locationId: Int? = null,
    val workersNeeded: String = "1",
    /** ISO date ("2026-12-09") or empty. */
    val startDate: String = "",
    val durationValue: String = "",
    val durationUnit: DurationUnit = DurationUnit.Days,
    val payType: PayType = PayType.Daily,
    val payAmount: String = "",
    val status: JobStatus = JobStatus.Open,
) {
    fun validate(): Map<String, Int> = buildMap {
        Validators.text(title, JobRules.TITLE_MIN, JobRules.TITLE_MAX)?.let { put("title", it) }
        if (tradeId == null) put("trade", R.string.validation_required)
        Validators.text(description, JobRules.DESCRIPTION_MIN, JobRules.DESCRIPTION_MAX)?.let { put("description", it) }
        if (locationId == null) put("location", R.string.validation_required)
        Validators.requiredInt(workersNeeded, JobRules.WORKERS_MIN, JobRules.WORKERS_MAX)?.let { put("workers", it) }
        Validators.optionalInt(durationValue, JobRules.DURATION_MIN, JobRules.DURATION_MAX)?.let { put("duration", it) }
        Validators.requiredInt(payAmount, 0, JobRules.PAY_MAX)?.let { put("pay", it) }
    }

    /** Call only when [validate] is empty. */
    fun toInput() = JobInput(
        title = title.trim(),
        tradeId = requireNotNull(tradeId),
        description = description.trim(),
        locationId = requireNotNull(locationId),
        workersNeeded = workersNeeded.trim().toInt(),
        startDate = startDate.ifBlank { null },
        durationValue = durationValue.trim().toIntOrNull(),
        durationUnit = durationUnit,
        payType = payType,
        payAmount = payAmount.trim().toLong(),
        status = status,
    )

    companion object {
        fun of(j: Job) = JobForm(
            title = j.title,
            tradeId = j.tradeId,
            description = j.description,
            locationId = j.locationId,
            workersNeeded = j.workersNeeded.toString(),
            startDate = j.startDate.orEmpty().take(ISO_DATE_LENGTH),
            durationValue = j.durationValue?.toString().orEmpty(),
            durationUnit = j.durationUnit,
            payType = j.payType,
            payAmount = j.payAmount.toString(),
            status = j.status,
        )

        private const val ISO_DATE_LENGTH = 10
    }
}

data class JobFormState(
    val loading: Loadable<Unit> = Loadable.Ready(Unit),
    val notFound: Boolean = false,
    val form: JobForm = JobForm(),
    val errors: Map<String, Int> = emptyMap(),
    val saving: Boolean = false,
    val suspended: Boolean = false,
)

@HiltViewModel
class JobFormViewModel @Inject constructor(
    handle: SavedStateHandle,
    auth: AuthRepository,
    private val repository: EmployerJobsRepository,
    reference: ReferenceRepository,
) : SignedInViewModel(auth) {
    val jobId: String? = handle.toRoute<JobFormRoute>().id
    private val _state = MutableStateFlow(JobFormState(loading = if (jobId != null) Loadable.Loading else Loadable.Ready(Unit)))
    val state: StateFlow<JobFormState> = _state.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())
    val settings: StateFlow<SiteSettings?> = reference.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)
    private val _saved = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** Emits the job id once saved: the screen then opens the job, like the website. */
    val saved: SharedFlow<String> = _saved.asSharedFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val u = user()
            _state.update { it.copy(suspended = u.profile?.isSuspended == true) }
            val id = jobId ?: return@launch
            _state.update { it.copy(loading = Loadable.Loading) }
            when (val r = repository.own(id, u.userId)) {
                is AppResult.Success -> _state.update {
                    val job = r.value
                    if (job == null) {
                        it.copy(loading = Loadable.Ready(Unit), notFound = true)
                    } else {
                        it.copy(loading = Loadable.Ready(Unit), form = JobForm.of(job))
                    }
                }
                is AppResult.Failure -> _state.update { it.copy(loading = Loadable.Failed(r.error)) }
            }
        }
    }

    fun edit(transform: (JobForm) -> JobForm) = _state.update { s ->
        val form = transform(s.form)
        s.copy(form = form, errors = if (s.errors.isEmpty()) s.errors else form.validate())
    }

    fun save() {
        val s = _state.value
        if (s.saving || s.suspended) return
        val errors = s.form.validate()
        _state.update { it.copy(errors = errors) }
        if (errors.isNotEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            when (val r = repository.save(jobId, user().userId, s.form.toInput())) {
                is AppResult.Success -> {
                    show(
                        UiText.Res(
                            when {
                                jobId != null -> R.string.jobForm_updated
                                r.value.isApproved -> R.string.jobForm_published
                                else -> R.string.jobForm_submittedForReview
                            },
                        ),
                    )
                    _saved.emit(r.value.id)
                }
                is AppResult.Failure -> show(r.error.message)
            }
            _state.update { it.copy(saving = false) }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

data class JobFormActions(val saved: (String) -> Unit, val cancel: () -> Unit, val message: (String) -> Unit)

@Composable
fun JobFormScreen(actions: JobFormActions, viewModel: JobFormViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val editing = viewModel.jobId != null
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    LaunchedEffect(viewModel) { viewModel.saved.collect(actions.saved) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PageTitle(stringResource(if (editing) R.string.jobForm_editTitle else R.string.jobForm_newTitle), stringResource(R.string.jobForm_subtitle))
            when (val l = state.loading) {
                Loadable.Loading -> SkeletonBox(Modifier.fillMaxWidth().height(400.dp))
                is Loadable.Failed -> ErrorState(viewModel::load, error = l.error)
                is Loadable.Ready -> if (state.notFound) {
                    EmptyState(stringResource(R.string.jobs_notFound))
                } else {
                    if (!editing && settings?.requireJobApproval == true) InfoBox { Text(stringResource(R.string.jobForm_approvalNote)) }
                    if (state.suspended) ErrorBanner(stringResource(R.string.errors_suspended))
                    XnCard(padding = 20.dp) { Fields(state, ref, viewModel) }
                }
            }
        }
        if (state.loading is Loadable.Ready && !state.notFound) {
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.cancel, modifier = Modifier.weight(1f).height(48.dp)) { Text(stringResource(R.string.common_cancel)) }
                LoadingButton(
                    stringResource(if (editing) R.string.common_saveChanges else R.string.jobForm_publish),
                    onClick = viewModel::save,
                    loading = state.saving,
                    accent = true,
                    enabled = !state.suspended,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Fields(state: JobFormState, ref: ReferenceData, viewModel: JobFormViewModel) {
    val f = state.form
    val e = state.errors
    val lang = currentLanguage()
    FormField(f.title, { v -> viewModel.edit { it.copy(title = v.take(JobRules.TITLE_MAX)) } }, R.string.jobForm_title, error = e["title"],
        hint = R.string.jobForm_titleHint, required = true)
    TradePicker(
        ref.trades, f.tradeId, { v -> viewModel.edit { it.copy(tradeId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.jobForm_trade) + " *", emptyLabel = stringResource(R.string.fields_chooseTrade),
        error = e["trade"]?.let { stringResource(it) },
    )
    Spacer(Modifier.height(8.dp))
    LocationPicker(
        ref.locations, f.locationId, { v -> viewModel.edit { it.copy(locationId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.jobForm_location) + " *", emptyLabel = stringResource(R.string.fields_chooseLocation),
        error = e["location"]?.let { stringResource(it) },
    )
    Spacer(Modifier.height(8.dp))
    FormField(f.description, { v -> viewModel.edit { it.copy(description = v.take(JobRules.DESCRIPTION_MAX)) } }, R.string.jobForm_description,
        error = e["description"], hint = R.string.jobForm_descriptionHint, required = true, singleLine = false)
    FormField(f.workersNeeded, { v -> viewModel.edit { it.copy(workersNeeded = v.filter(Char::isDigit)) } }, R.string.jobForm_workersNeeded,
        error = e["workers"], required = true, keyboardType = KeyboardType.Number)
    DateField(f.startDate, R.string.jobForm_startDate) { v -> viewModel.edit { it.copy(startDate = v) } }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormField(f.durationValue, { v -> viewModel.edit { it.copy(durationValue = v.filter(Char::isDigit)) } }, R.string.jobForm_duration,
            error = e["duration"], keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
        Picker(
            stringResource(R.string.jobForm_durationUnit),
            listOf(
                PickerOption(DurationUnit.Days, stringResource(R.string.jobForm_units_days)),
                PickerOption(DurationUnit.Weeks, stringResource(R.string.jobForm_units_weeks)),
                PickerOption(DurationUnit.Months, stringResource(R.string.jobForm_units_months)),
            ),
            f.durationUnit,
            { v -> viewModel.edit { it.copy(durationUnit = v) } },
            Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(8.dp))
    Picker(
        stringResource(R.string.jobForm_payType),
        listOf(PickerOption(PayType.Daily, stringResource(R.string.jobs_payDaily)), PickerOption(PayType.Fixed, stringResource(R.string.jobs_payFixed))),
        f.payType,
        { v -> viewModel.edit { it.copy(payType = v) } },
        Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    FormField(
        f.payAmount, { v -> viewModel.edit { it.copy(payAmount = v.filter(Char::isDigit)) } },
        if (f.payType == PayType.Daily) R.string.jobForm_payAmountDaily else R.string.jobForm_payAmountFixed,
        error = e["pay"], required = true, ltr = true, keyboardType = KeyboardType.Number,
    )
    Picker(
        stringResource(R.string.jobForm_status),
        JobStatus.entries.map { PickerOption(it, jobStatusLabel(it)) },
        f.status,
        { v -> viewModel.edit { it.copy(status = v) } },
        Modifier.fillMaxWidth(),
    )
}

/** Optional date with the Material date picker; stored as an ISO date like `<input type="date">`. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(value: String, @StringRes labelRes: Int, onChange: (String) -> Unit) {
    val lang = currentLanguage()
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = if (value.isBlank()) "" else Formatters.date(value, lang)
    val label = stringResource(labelRes)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            OutlinedTextField(
                value = shown,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text(label) },
                trailingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(role = Role.Button) { open = true }
                    .semantics(mergeDescendants = true) { contentDescription = "$label, $shown" },
            )
        }
        if (value.isNotBlank()) {
            IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.common_delete)) }
        }
    }
    if (open) {
        val initial = value.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val picker = rememberDatePickerState(initialSelectedDateMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text(stringResource(R.string.common_confirm)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(picker) }
    }
}

