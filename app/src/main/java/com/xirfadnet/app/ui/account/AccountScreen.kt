package com.xirfadnet.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.auth.NewPasswordForm
import com.xirfadnet.app.ui.auth.ResetPasswordViewModel
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.dashboard.roleLabel

/** The website footer's links, shown at the bottom of Account. */
data class AccountLinks(
    val about: () -> Unit,
    val contact: () -> Unit,
    val terms: () -> Unit,
    val privacy: () -> Unit,
)

/**
 * Account settings: login, role, preferences (language, theme), password, sign out, the
 * request to delete the account (not for administrators) and the information links.
 */
@Composable
fun AccountScreen(
    state: AuthState.SignedIn,
    language: AppLanguage,
    theme: ThemeMode,
    onLanguage: (AppLanguage) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onPasswordSaved: () -> Unit,
    onSignOut: () -> Unit,
    links: AccountLinks,
    onMessage: (String) -> Unit,
    passwordViewModel: ResetPasswordViewModel = hiltViewModel(),
) {
    val pw by passwordViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(pw.done) { if (pw.done) onPasswordSaved() }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.account_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        if (state.profile?.isSuspended == true) ErrorBanner(stringResource(R.string.account_suspendedBanner))
        Section(R.string.account_info) {
            // Phone numbers and e-mails stay left-to-right in Arabic, as the website's dir="ltr"
            Labeled(if (state.isPhoneAccount) R.string.fields_loginPhone else R.string.fields_email, state.login, ltr = true)
            state.profile?.let { Labeled(R.string.account_role, stringResource(roleLabel(it.role))) }
        }
        Section(R.string.account_preferences) {
            Text(stringResource(R.string.nav_language), style = MaterialTheme.typography.titleSmall)
            ChoiceGroup(AppLanguage.entries, language, { it.label }, onLanguage)
            Text(stringResource(R.string.app_theme), style = MaterialTheme.typography.titleSmall)
            ChoiceGroup(ThemeMode.entries, theme, { stringResource(themeLabel(it)) }, onTheme)
        }
        Section(R.string.account_changePassword) {
            NewPasswordForm(pw, passwordViewModel::onPassword, passwordViewModel::onConfirm, passwordViewModel::submit)
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null)
            Text("  " + stringResource(R.string.nav_logout))
        }
        if (!state.isAdmin) {
            Section(R.string.app_deleteTitle) { DeletionSection(state, onMessage) }
        }
        LinksRow(links)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinksRow(links: AccountLinks) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = links.about, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_about)) }
        TextButton(onClick = links.contact, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_contact)) }
        TextButton(onClick = links.terms, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_terms)) }
        TextButton(onClick = links.privacy, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_privacy)) }
    }
}

fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.app_themeSystem
    ThemeMode.Light -> R.string.app_themeLight
    ThemeMode.Dark -> R.string.app_themeDark
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) {
    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

@Composable
private fun Labeled(label: Int, value: String, ltr: Boolean = false) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val style = MaterialTheme.typography.bodyLarge
        Text(value, style = if (ltr) style.copy(textDirection = TextDirection.Ltr) else style)
    }
}

@Composable
fun <T> ChoiceGroup(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = option == selected, role = Role.RadioButton, onClick = { onSelect(option) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Text("  " + label(option))
            }
        }
    }
}
