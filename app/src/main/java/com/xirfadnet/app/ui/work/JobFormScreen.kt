package com.xirfadnet.app.ui.work

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.DurationUnit
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.DateField
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FieldLabel
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.NoteBox
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TradePicker
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.Navigator

/** The form of a new job or of one that is edited (JobForm.tsx). */
@Composable
fun JobFormScreen(suspended: Boolean, nav: Navigator, viewModel: JobFormViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    LaunchedEffect(state.saved) { state.saved?.let { nav.replace(JobDetailRoute(it)) } }
    val loaded = job
    when {
        loaded == null || loaded.value != null -> Form(state, suspended, viewModel, nav)
        loaded.error?.kind == ErrorKind.NotFound -> ScrollPage(loaded.loading, viewModel::refresh, padding = PagePadding) {
            EmptyState(stringResource(R.string.jobs_notFound), Modifier.gutter())
        }
        loaded.error != null && !loaded.loading -> ScrollPage(false, viewModel::refresh, padding = PagePadding) {
            ErrorState(viewModel::refresh, Modifier.gutter(), loaded.error)
        }
        else -> Column(Modifier.padding(PagePadding).gutter()) {
            PageHeader(stringResource(R.string.jobForm_editTitle), description = stringResource(R.string.jobForm_subtitle))
            SkeletonBox(Modifier.fillMaxWidth().height(384.dp))
        }
    }
}

@Composable
private fun Form(state: JobFormState, suspended: Boolean, viewModel: JobFormViewModel, nav: Navigator) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val new = viewModel.jobId == null
    val errors = remember { FormErrors() }
    WithFormErrors(errors) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding).gutter()) {
            PageHeader(
                stringResource(if (new) R.string.jobForm_newTitle else R.string.jobForm_editTitle), description = stringResource(R.string.jobForm_subtitle),
            )
            if (new && settings?.requireJobApproval == true) NoteBox(stringResource(R.string.jobForm_approvalNote), Modifier.padding(bottom = 16.dp))
            if (suspended) ErrorBanner(stringResource(R.string.errors_suspended), Modifier.padding(bottom = 16.dp))
            XnCard { Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { Fields(state, viewModel) } }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                XnButton(stringResource(R.string.common_cancel), nav::back, kind = ButtonKind.Outline)
                XnButton(
                    stringResource(if (new) R.string.jobForm_publish else R.string.common_saveChanges),
                    {
                        viewModel.save()
                        errors.showFirst()
                    },
                    kind = ButtonKind.Accent, loading = state.saving, enabled = !suspended,
                )
            }
        }
    }
}

/** What the job is, and where. */
@Composable
private fun Fields(state: JobFormState, viewModel: JobFormViewModel) {
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val f = state.form
    val e = state.errors
    val lang = currentLanguage()
    FormField(
        f.title, { v -> viewModel.edit { it.copy(title = v.take(JobRules.TITLE_MAX)) } }, R.string.jobForm_title,
        error = e["title"], hint = R.string.jobForm_titleHint, required = true,
    )
    TradePicker(
        ref.trades, f.tradeId, { v -> viewModel.edit { it.copy(tradeId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.jobForm_trade), emptyLabel = stringResource(R.string.fields_chooseTrade),
        error = e["trade"]?.let { stringResource(it) }, required = true,
    )
    LocationPicker(
        ref.locations, f.locationId, { v -> viewModel.edit { it.copy(locationId = v) } }, lang, Modifier.fillMaxWidth(),
        label = stringResource(R.string.jobForm_location), emptyLabel = stringResource(R.string.fields_chooseLocation),
        error = e["location"]?.let { stringResource(it) }, required = true,
    )
    FormField(
        f.description, { v -> viewModel.edit { it.copy(description = v.take(JobRules.DESCRIPTION_MAX)) } }, R.string.jobForm_description,
        error = e["description"], hint = R.string.jobForm_descriptionHint, required = true, singleLine = false, rows = 6,
    )
    Conditions(f, e, viewModel::edit)
}

/** How many, when, for how long and for how much. */
@Composable
private fun Conditions(f: JobForm, e: Map<String, Int>, edit: ((JobForm) -> JobForm) -> Unit) {
    FormField(
        f.workersNeeded, { v -> edit { it.copy(workersNeeded = v.filter(Char::isDigit)) } }, R.string.jobForm_workersNeeded,
        error = e["workers"], required = true, keyboardType = KeyboardType.Number,
    )
    DateField(f.startDate, R.string.jobForm_startDate) { v -> edit { it.copy(startDate = v) } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormField(
            f.durationValue, { v -> edit { it.copy(durationValue = v.filter(Char::isDigit)) } }, R.string.jobForm_duration, Modifier.weight(1f),
            error = e["duration"], keyboardType = KeyboardType.Number,
        )
        val units = listOf(
            PickerOption(DurationUnit.Days, stringResource(R.string.jobForm_units_days)),
            PickerOption(DurationUnit.Weeks, stringResource(R.string.jobForm_units_weeks)),
            PickerOption(DurationUnit.Months, stringResource(R.string.jobForm_units_months)),
        )
        // Both share the label of the first, as on the website; the space of the second keeps them on one line
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel("", Modifier.clearAndSetSemantics { })
            Picker(stringResource(R.string.jobForm_durationUnit), units, f.durationUnit, { v -> edit { it.copy(durationUnit = v) } }, showLabel = false)
        }
    }
    val kinds = listOf(PickerOption(PayType.Daily, stringResource(R.string.jobs_payDaily)), PickerOption(PayType.Fixed, stringResource(R.string.jobs_payFixed)))
    Picker(stringResource(R.string.jobForm_payType), kinds, f.payType, { v -> edit { it.copy(payType = v) } }, Modifier.fillMaxWidth())
    FormField(
        f.payAmount, { v -> edit { it.copy(payAmount = v.filter(Char::isDigit)) } },
        if (f.payType == PayType.Daily) R.string.jobForm_payAmountDaily else R.string.jobForm_payAmountFixed,
        error = e["pay"], required = true, keyboardType = KeyboardType.Number, last = true,
    )
    val statuses = JobStatus.entries.map { PickerOption(it, stringResource(it.label)) }
    Picker(stringResource(R.string.jobForm_status), statuses, f.status, { v -> edit { it.copy(status = v) } }, Modifier.fillMaxWidth())
}
