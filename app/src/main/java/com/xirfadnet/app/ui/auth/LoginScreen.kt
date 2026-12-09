package com.xirfadnet.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LoadingButton

@Composable
fun LoginRoute(
    onSignedIn: () -> Unit,
    onSignup: () -> Unit,
    onForgot: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onSignedIn() }
    LoginScreen(state, viewModel::onLogin, viewModel::onPassword, viewModel::submit, onSignup, onForgot)
}

@Composable
fun LoginScreen(
    state: LoginUiState,
    onLogin: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onSignup: () -> Unit,
    onForgot: () -> Unit,
) {
    AuthCard(
        title = stringResource(R.string.auth_loginTitle),
        subtitle = stringResource(R.string.auth_loginSubtitle),
        footer = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.auth_noAccount), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onSignup) { Text(stringResource(R.string.nav_signup), fontWeight = FontWeight.SemiBold) }
            }
        },
    ) {
        state.formError?.let { ErrorBanner(it.asString()) }
        FormField(
            value = state.login,
            onValueChange = onLogin,
            label = R.string.fields_phoneOrEmail,
            hint = R.string.auth_phoneOrEmailHint,
            error = state.loginError,
            placeholder = "77 12 34 56",
            ltr = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.testTag("login_field"),
        )
        FormField(
            value = state.password,
            onValueChange = onPassword,
            label = R.string.fields_password,
            error = state.passwordError,
            password = true,
            ltr = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            onDone = { onSubmit() },
            modifier = Modifier.testTag("password_field"),
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TextButton(onClick = onForgot) { Text(stringResource(R.string.auth_forgot)) }
        }
        LoadingButton(
            text = stringResource(R.string.nav_login),
            onClick = onSubmit,
            loading = state.loading,
            modifier = Modifier.testTag("login_submit"),
        )
    }
}

@Composable
internal fun FooterLink(prefix: Int, link: Int, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Text(stringResource(prefix), color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClick) { Text(stringResource(link), fontWeight = FontWeight.SemiBold) }
    }
}
