package com.xirfadnet.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.theme.siteColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * "Request account deletion" (answer to Q4 of FEATURE_PARITY.md): the request is a contact
 * message for the administrators, who delete the account from the admin area. No backend change.
 */
object DeletionRequest {
    const val REASON_MAX = 1000
    private const val NAME_MIN = 2
    private const val NAME_MAX = 120

    /** What goes in contact_messages: name, e-mail (required by the table), phone and the message. */
    data class Contact(val name: String, val email: String, val phone: String?, val message: String)

    /** The account's sign-in address: the e-mail, or for phone accounts the internal login address. */
    fun accountEmail(user: AuthState.SignedIn): String =
        if (user.isPhoneAccount) PhoneAccount.normalize(user.login)?.let(PhoneAccount::loginEmail) ?: user.login else user.login

    /**
     * Phone accounts send their internal login address (the table needs an e-mail) and their phone
     * number; the admin inbox shows the phone and never that address.
     */
    fun contact(user: AuthState.SignedIn, reason: String): Contact {
        val email = accountEmail(user)
        val name = user.profile?.fullName?.trim().orEmpty().take(NAME_MAX).takeIf { it.length >= NAME_MIN } ?: user.login.take(NAME_MAX)
        val phone = PhoneAccount.phoneOfAccount(email) ?: user.profile?.phone?.trim()?.ifEmpty { null }
        return Contact(name, email, phone, message(user, reason))
    }

    /** Fixed bilingual header so the administrators recognise it whatever the user's language. */
    fun message(user: AuthState.SignedIn, reason: String): String = buildString {
        appendLine("[Demande de suppression de compte / Account deletion request]")
        appendLine("ID: ${user.userId}")
        appendLine("Login: ${user.login}")
        user.profile?.let { appendLine("Role: ${it.role.name.lowercase()}") }
        val r = reason.trim()
        if (r.isNotEmpty()) {
            appendLine()
            append(r)
        }
    }.trimEnd()
}

data class DeletionState(
    val reason: String = "",
    val reasonError: Int? = null,
    val busy: Boolean = false,
    val error: AppError? = null,
    val sent: Boolean = false,
)

@HiltViewModel
class AccountDeletionViewModel @Inject constructor(
    private val support: SupportRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(DeletionState())
    val state: StateFlow<DeletionState> = _state.asStateFlow()
    private val _sent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits once the request is stored. */
    val sent: SharedFlow<Unit> = _sent.asSharedFlow()

    fun onReason(value: String) = _state.update { it.copy(reason = value, reasonError = null, error = null) }

    fun send(user: AuthState.SignedIn) {
        val s = _state.value
        if (s.busy || s.sent) return
        if (s.reason.trim().length > DeletionRequest.REASON_MAX) {
            _state.update { it.copy(reasonError = R.string.validation_tooLong) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            val c = DeletionRequest.contact(user, s.reason)
            when (val r = support.sendContact(c.name, c.email, c.phone, c.message)) {
                is AppResult.Success -> {
                    _state.update { DeletionState(sent = true) }
                    _sent.tryEmit(Unit)
                }
                is AppResult.Failure -> _state.update { it.copy(busy = false, error = r.error) }
            }
        }
    }
}

/** The request to delete the account; it asks once more before it is sent. */
@Composable
fun DeletionSection(user: AuthState.SignedIn, onSent: (String) -> Unit, viewModel: AccountDeletionViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    val sentText = stringResource(R.string.app_deleteSent)
    val currentOnSent by rememberUpdatedState(onSent)
    LaunchedEffect(viewModel) { viewModel.sent.collect { currentOnSent(sentText) } }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.app_deleteText), style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
        if (state.sent) {
            InfoBox { Text(sentText, Modifier.testTag("deletion_sent"), style = MaterialTheme.typography.bodyMedium) }
            return@Column
        }
        FormField(
            state.reason, viewModel::onReason, R.string.app_deleteReason, Modifier.testTag("deletion_reason"), error = state.reasonError,
            singleLine = false, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        state.error?.let { ErrorBanner(it.message.asString()) }
        XnButton(
            stringResource(R.string.app_deleteButton), { confirm = true }, Modifier.testTag("deletion_request"),
            kind = ButtonKind.Outline, contentColor = siteColors.danger, loading = state.busy,
        )
    }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(R.string.app_deleteConfirmTitle),
            text = stringResource(R.string.app_deleteConfirmText),
            confirmLabel = stringResource(R.string.app_deleteButton),
            onConfirm = {
                confirm = false
                viewModel.send(user)
            },
            onDismiss = { confirm = false },
            destructive = true,
            confirmModifier = Modifier.testTag("deletion_confirm"),
        )
    }
}
