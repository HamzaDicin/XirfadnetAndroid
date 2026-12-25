package com.xirfadnet.app.ui.auth

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

@Composable
fun ForgotPasswordRoute(onBack: () -> Unit, onContact: () -> Unit, viewModel: ForgotPasswordViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AuthCard(
        title = stringResource(R.string.auth_forgotTitle),
        subtitle = if (state.sent) null else stringResource(R.string.auth_forgotSubtitle),
        footer = { TextButton(onClick = onBack) { Text(stringResource(R.string.auth_backToLogin)) } },
    ) {
        if (state.sent) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Lucide.MailCheck, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.auth_resetSent), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            state.formError?.let { ErrorBanner(it.asString()) }
            FormField(
                state.email, viewModel::onEmail, R.string.fields_email, error = state.emailError, ltr = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                onDone = { viewModel.submit() },
            )
            LoadingButton(stringResource(R.string.auth_sendReset), viewModel::submit, loading = state.loading)
            // Phone accounts have no e-mail: the website sends them to the contact page
            InfoBox {
                Column {
                    Text(
                        stringResource(R.string.auth_phoneResetHint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onContact) { Text(stringResource(R.string.nav_contact)) }
                }
            }
        }
    }
}

/** Choosing a new password after opening a recovery link; [onDone] runs once it is saved. */
@Composable
fun ResetPasswordRoute(onDone: () -> Unit, onRequestNewLink: () -> Unit, viewModel: ResetPasswordViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    AuthCard(title = stringResource(R.string.auth_resetTitle)) {
        when (state.phase) {
            ResetPhase.Waiting -> LinearProgressIndicator(Modifier.fillMaxWidth())
            ResetPhase.Failed -> ErrorState(viewModel::open, error = state.linkError)
            ResetPhase.Invalid -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.auth_resetInvalid), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                LoadingButton(stringResource(R.string.auth_sendReset), onRequestNewLink)
            }
            ResetPhase.Ready -> NewPasswordForm(state, viewModel::onPassword, viewModel::onConfirm, viewModel::submit)
        }
    }
}

@Composable
fun NewPasswordForm(state: NewPasswordUiState, onPassword: (String) -> Unit, onConfirm: (String) -> Unit, onSubmit: () -> Unit) {
    Column {
        state.formError?.let { ErrorBanner(it.asString()) }
        FormField(
            state.password, onPassword, R.string.fields_newPassword, error = state.passwordError, hint = R.string.fields_passwordHint,
            password = true, ltr = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        )
        FormField(
            state.confirm, onConfirm, R.string.fields_confirmPassword, error = state.confirmError,
            password = true, ltr = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            onDone = { onSubmit() },
        )
        Spacer(Modifier.height(8.dp))
        LoadingButton(stringResource(R.string.auth_savePassword), onSubmit, loading = state.loading)
    }
}
