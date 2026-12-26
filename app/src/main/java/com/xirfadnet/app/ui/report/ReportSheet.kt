package com.xirfadnet.app.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.ReportReason
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.DialogButtons
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.navigation.LoginRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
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
        val user = auth.state.value.user ?: return
        if (_state.value.busy) return
        _state.value = ReportUiState(busy = true)
        viewModelScope.launch {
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

/** The quiet "Report" link; opens the report sheet, or the login page for visitors (ReportDialog.tsx). */
@Composable
fun ReportButton(
    target: ReportTarget,
    targetId: String,
    signedIn: Boolean,
    onLogin: () -> Unit,
    onSent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    XnButton(
        stringResource(R.string.report_button), { if (signedIn) open = true else onLogin() }, modifier,
        kind = ButtonKind.Ghost, size = ButtonSize.Small, icon = Lucide.Flag, contentColor = siteColors.mutedText,
    )
    if (open) {
        ReportSheet(target, targetId, onDismiss = { open = false }, onSent = {
            open = false
            onSent()
        })
    }
}

/** The quiet links under a job, a worker or a tender. Whoever is asked to log in first comes back to this page ([next]). */
@Composable
fun ShareAndReport(
    title: String,
    url: String,
    target: ReportTarget,
    targetId: String,
    auth: AuthState,
    mine: Boolean,
    next: String,
    nav: Navigator,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val share = stringResource(R.string.app_share)
    val sent = stringResource(R.string.report_sent)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        XnButton(
            share, { Intents.share(context, title, url, share) }, Modifier.offset(x = -SMALL_BUTTON_PADDING),
            kind = ButtonKind.Ghost, size = ButtonSize.Small, icon = Lucide.Share, contentColor = siteColors.mutedText,
        )
        if (!mine) {
            ReportButton(
                target, targetId, auth.user != null, onLogin = { nav.open(LoginRoute(next)) }, onSent = { nav.say(sent) },
                Modifier.offset(x = SMALL_BUTTON_PADDING),
            )
        }
    }
}

/** So that the texts, not the invisible edges of the buttons, stand in line with the page. */
private val SMALL_BUTTON_PADDING = 12.dp

@Composable
private fun ReportSheet(target: ReportTarget, targetId: String, onDismiss: () -> Unit, onSent: () -> Unit, viewModel: ReportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var reason by rememberSaveable { mutableStateOf(ReportReason.Spam) }
    var details by rememberSaveable { mutableStateOf("") }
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
    XnSheet(
        stringResource(title), onDismiss, description = stringResource(R.string.report_description), busy = state.busy,
        footer = { close ->
            DialogButtons(
                stringResource(R.string.report_submit), { viewModel.submit(target, targetId, reason, details, onSent) }, close,
                kind = ButtonKind.Danger, busy = state.busy,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Picker(stringResource(R.string.report_reason), reasons, reason, { reason = it })
            FormField(
                details, { details = it.take(REPORT_DETAILS_MAX) }, R.string.report_details, hint = R.string.report_detailsHint, singleLine = false, rows = 2,
            )
            state.error?.let { ErrorBanner(it.message.asString()) }
        }
    }
}
