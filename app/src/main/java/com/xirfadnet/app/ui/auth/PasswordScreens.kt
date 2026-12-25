package com.xirfadnet.app.ui.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.FormFooterLink
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.link
import com.xirfadnet.app.ui.components.linkLook
import com.xirfadnet.app.ui.navigation.ContactRoute
import com.xirfadnet.app.ui.navigation.ForgotPasswordRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** ForgotPassword.tsx. Phone accounts have no e-mail: they are sent to the contact page. */
@Composable
fun ForgotPasswordPage(nav: Navigator, viewModel: ForgotPasswordViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AuthCard(
        title = stringResource(R.string.auth_forgotTitle),
        subtitle = if (state.sent) null else stringResource(R.string.auth_forgotSubtitle),
        footer = { FormFooterLink(stringResource(R.string.auth_backToLogin), nav::back) },
    ) {
        if (state.sent) {
            Sent(stringResource(R.string.auth_resetSent))
            return@AuthCard
        }
        state.formError?.let { ErrorBanner(it.asString()) }
        FormField(
            state.email, viewModel::onEmail, R.string.fields_email, error = state.emailError, ltr = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false),
            onDone = viewModel::submit, autofill = ContentType.EmailAddress,
        )
        LoadingButton(stringResource(R.string.auth_sendReset), viewModel::submit, loading = state.loading)
        val look = linkLook()
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.auth_phoneResetHint) + " ")
                link(stringResource(R.string.nav_contact), look) { nav.open(ContactRoute) }
            },
            Modifier.fillMaxWidth().background(siteColors.muted, MaterialTheme.shapes.medium).padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = siteColors.mutedText,
        )
    }
}

/** Something was sent by e-mail: an envelope with a tick, a text and what can be done next. */
@Composable
internal fun Sent(text: String, next: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Lucide.MailCheck, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(56.dp))
        Text(text, Modifier.padding(top = 16.dp), color = siteColors.mutedText, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        next()
    }
}

/** ResetPassword.tsx: choosing a new password after opening a recovery link; [onDone] runs once it is saved. */
@Composable
fun ResetPasswordPage(onDone: () -> Unit, nav: Navigator, viewModel: ResetPasswordViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    LaunchedEffect(state.done) { if (state.done) onDone() }
    AuthCard(stringResource(R.string.auth_resetTitle)) {
        when (state.phase) {
            ResetPhase.Waiting -> SkeletonBox(Modifier.fillMaxWidth().height(128.dp))
            ResetPhase.Failed -> ErrorState(viewModel::open, error = state.linkError)
            ResetPhase.Invalid -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.auth_resetInvalid), color = siteColors.mutedText, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
                XnButton(stringResource(R.string.auth_sendReset), { nav.replace(ForgotPasswordRoute) }, Modifier.padding(top = 16.dp))
            }
            ResetPhase.Ready -> {
                NewPasswordFields(state, viewModel, hint = R.string.fields_passwordHint)
                LoadingButton(stringResource(R.string.auth_savePassword), viewModel::submit, loading = state.loading)
            }
        }
    }
}

/** The new password, twice, with the answer of the server above when it was refused. */
@Composable
internal fun NewPasswordFields(state: NewPasswordUiState, viewModel: ResetPasswordViewModel, @StringRes hint: Int? = null) {
    state.formError?.let { ErrorBanner(it.asString()) }
    FormField(
        state.password, viewModel::onPassword, R.string.fields_newPassword, error = state.passwordError, hint = hint,
        password = true, ltr = true, keyboardType = KeyboardType.Password, autofill = ContentType.NewPassword,
    )
    FormField(
        state.confirm, viewModel::onConfirm, R.string.fields_confirmPassword, error = state.confirmError,
        password = true, ltr = true, keyboardType = KeyboardType.Password, onDone = viewModel::submit, autofill = ContentType.NewPassword,
    )
}
