package com.xirfadnet.app.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.ReportReason
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

const val REPORT_DETAILS_MAX = 1000

data class ReportUiState(val busy: Boolean = false, val error: AppError? = null)

@HiltViewModel
class ReportViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val support: SupportRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ReportUiState())
    val state: StateFlow<ReportUiState> = _state.asStateFlow()

    fun submit(target: ReportTarget, targetId: String, reason: ReportReason, details: String, onSent: () -> Unit) {
        val user = auth.state.value as? AuthState.SignedIn ?: return
        viewModelScope.launch {
            _state.value = ReportUiState(busy = true)
            when (val r = support.report(user.userId, target, targetId, reason, details.take(REPORT_DETAILS_MAX))) {
                is AppResult.Success -> {
                    _state.value = ReportUiState()
                    onSent()
                }
                is AppResult.Failure -> _state.value = ReportUiState(error = r.error)
            }
        }
    }
}

/** The "Report" link; opens the report sheet, or the login screen for signed-out users (ReportDialog.tsx). */
@Composable
fun ReportButton(target: ReportTarget, targetId: String, signedIn: Boolean, onLogin: () -> Unit, onSent: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { if (signedIn) open = true else onLogin() },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) {
        Icon(Icons.Outlined.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.report_button), modifier = Modifier.padding(start = 6.dp))
    }
    if (open) {
        ReportSheet(target, targetId, onDismiss = { open = false }, onSent = {
            open = false
            onSent()
        })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportSheet(target: ReportTarget, targetId: String, onDismiss: () -> Unit, onSent: () -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var reason by rememberSaveable { mutableStateOf(ReportReason.Spam) }
    var details by rememberSaveable { mutableStateOf("") }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val title = when (target) {
        ReportTarget.User -> R.string.report_titleUser
        ReportTarget.Job -> R.string.report_titleJob
        ReportTarget.Tender -> R.string.report_titleTender
    }
    val reasons = listOf(
        ReportReason.Spam to R.string.report_reasons_spam,
        ReportReason.Fraud to R.string.report_reasons_fraud,
        ReportReason.Inappropriate to R.string.report_reasons_inappropriate,
        ReportReason.FakeProfile to R.string.report_reasons_fake_profile,
        ReportReason.Other to R.string.report_reasons_other,
    ).map { (r, label) -> PickerOption(r, stringResource(label)) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.report_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Picker(stringResource(R.string.report_reason), reasons, reason, { reason = it }, Modifier.fillMaxWidth())
            FormField(
                value = details,
                onValueChange = { details = it.take(REPORT_DETAILS_MAX) },
                label = R.string.report_details,
                hint = R.string.report_detailsHint,
                singleLine = false,
            )
            state.error?.let { ErrorBanner(it.message.asString()) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_cancel))
                }
                LoadingButton(
                    text = stringResource(R.string.report_submit),
                    onClick = { viewModel.submit(target, targetId, reason, details, onSent) },
                    loading = state.busy,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
