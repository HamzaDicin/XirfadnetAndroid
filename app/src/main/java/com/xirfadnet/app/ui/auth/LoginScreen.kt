package com.xirfadnet.app.ui.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormErrors
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.FormFooterLink
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.WithFormErrors
import com.xirfadnet.app.ui.navigation.ForgotPasswordRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.SignupRoute
import com.xirfadnet.app.ui.theme.siteColors

/** Login.tsx. Whoever is logged in already goes on at once. */
@Composable
fun LoginPage(signedIn: Boolean, onSignedIn: () -> Unit, nav: Navigator, viewModel: LoginViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val done = signedIn || state.done
    LaunchedEffect(done) { if (done) onSignedIn() }
    LoginScreen(state, viewModel::onLogin, viewModel::onPassword, viewModel::submit, { nav.open(SignupRoute()) }, { nav.open(ForgotPasswordRoute) })
}

/** One field for both: workers log in with their phone number, employers with their e-mail. */
@Composable
fun LoginScreen(
    state: LoginUiState,
    onLogin: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onSignup: () -> Unit,
    onForgot: () -> Unit,
) {
    val errors = remember { FormErrors() }
    val submit = {
        onSubmit()
        errors.showFirst()
    }
    WithFormErrors(errors) {
        AuthCard(
            title = stringResource(R.string.auth_loginTitle),
            subtitle = stringResource(R.string.auth_loginSubtitle),
            footer = { FormFooterLink(stringResource(R.string.nav_signup), onSignup, text = stringResource(R.string.auth_noAccount)) },
        ) {
            state.formError?.let { ErrorBanner(it.asString()) }
            FormField(
                state.login, onLogin, R.string.fields_phoneOrEmail,
                hint = R.string.auth_phoneOrEmailHint,
                error = state.loginError,
                placeholder = "77 12 34 56",
                ltr = true,
                keyboardType = KeyboardType.Email,
                autofill = ContentType.Username,
                modifier = Modifier.testTag("login_field"),
            )
            Column {
                FormField(
                    state.password, onPassword, R.string.fields_password,
                    error = state.passwordError,
                    password = true,
                    ltr = true,
                    keyboardType = KeyboardType.Password,
                    onDone = submit,
                    autofill = ContentType.Password,
                    modifier = Modifier.testTag("password_field"),
                )
                Text(
                    stringResource(R.string.auth_forgot),
                    Modifier.align(Alignment.End).padding(top = 6.dp).clickable(role = Role.Button, onClick = onForgot).padding(vertical = 10.dp),
                    color = siteColors.primary,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                )
            }
            LoadingButton(stringResource(R.string.nav_login), submit, Modifier.testTag("login_submit"), loading = state.loading)
        }
    }
}
