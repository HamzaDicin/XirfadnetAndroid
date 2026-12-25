package com.xirfadnet.app.ui.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.auth.NewPasswordFields
import com.xirfadnet.app.ui.auth.ResetPasswordViewModel
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnMenu
import com.xirfadnet.app.ui.components.XnMenuItem
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.dashboard.roleLabel
import com.xirfadnet.app.ui.navigation.AboutRoute
import com.xirfadnet.app.ui.navigation.ContactRoute
import com.xirfadnet.app.ui.navigation.LegalRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** What the account page can change in the whole app. */
class AccountActions(val language: (AppLanguage) -> Unit, val theme: (ThemeMode) -> Unit, val signOut: () -> Unit)

/**
 * Account.tsx: how one logs in, language and theme, the password, logging out. Only in the app: the request to delete
 * the account (not for administrators) and the links that the website has at the bottom of every page.
 */
@Composable
fun AccountScreen(
    user: AuthState.SignedIn,
    language: AppLanguage,
    theme: ThemeMode,
    actions: AccountActions,
    nav: Navigator,
    password: ResetPasswordViewModel = hiltViewModel(),
) {
    ShowToasts(password.messages, nav::say)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding).gutter()) {
        PageHeader(stringResource(R.string.account_title))
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            TitledCard(stringResource(R.string.account_info)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fact(stringResource(if (user.isPhoneAccount) R.string.fields_loginPhone else R.string.fields_email), user.login, ltr = true)
                    user.profile?.let { Fact(stringResource(R.string.account_role), stringResource(roleLabel(it.role))) }
                }
            }
            TitledCard(stringResource(R.string.account_preferences)) {
                Preference(stringResource(R.string.nav_language)) {
                    Choice(AppLanguage.entries, language, Lucide.Languages, { it.label }, actions.language)
                }
                Preference(stringResource(R.string.app_theme)) {
                    Choice(ThemeMode.entries, theme, themeIcon(theme), { stringResource(themeLabel(it)) }, actions.theme)
                }
            }
            PasswordCard(password)
            XnButton(
                stringResource(R.string.nav_logout), actions.signOut, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, icon = Lucide.LogOut,
            )
            if (!user.isAdmin) TitledCard(stringResource(R.string.app_deleteTitle)) { DeletionSection(user, nav::say) }
            About(nav)
        }
    }
}

@Composable
private fun Fact(label: String, value: String, ltr: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label:", style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
        // Phone numbers and e-mails stay left-to-right in Arabic
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(textDirection = if (ltr) TextDirection.Ltr else TextDirection.Content))
    }
}

@Composable
private fun Preference(label: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
        control()
    }
}

/** A small button with the current choice that opens a menu with the others. */
@Composable
private fun <T> Choice(options: List<T>, selected: T, icon: ImageVector, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        XnButton(label(selected), { open = true }, kind = ButtonKind.Outline, size = ButtonSize.Small, icon = icon, trailingIcon = Lucide.ChevronDown)
        XnMenu(open, { open = false }) {
            options.forEach { option ->
                XnMenuItem(
                    label(option),
                    {
                        open = false
                        onSelect(option)
                    },
                    selected = option == selected,
                )
            }
        }
    }
}

@StringRes
private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.System -> R.string.app_themeSystem
    ThemeMode.Light -> R.string.app_themeLight
    ThemeMode.Dark -> R.string.app_themeDark
}

private fun themeIcon(mode: ThemeMode): ImageVector = when (mode) {
    ThemeMode.System -> Lucide.SunMoon
    ThemeMode.Light -> Lucide.Sun
    ThemeMode.Dark -> Lucide.Moon
}

@Composable
private fun PasswordCard(viewModel: ResetPasswordViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TitledCard(stringResource(R.string.account_changePassword), subtitle = stringResource(R.string.fields_passwordHint)) {
        NewPasswordFields(state, viewModel)
        XnButton(stringResource(R.string.auth_savePassword), viewModel::submit, loading = state.loading)
    }
}

@Composable
private fun About(nav: Navigator) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        InfoLink(R.string.nav_about) { nav.open(AboutRoute) }
        InfoLink(R.string.nav_contact) { nav.open(ContactRoute) }
        InfoLink(R.string.nav_terms) { nav.open(LegalRoute(privacy = false)) }
        InfoLink(R.string.nav_privacy) { nav.open(LegalRoute(privacy = true)) }
    }
}

@Composable
private fun InfoLink(@StringRes text: Int, onClick: () -> Unit) =
    XnButton(stringResource(text), onClick, kind = ButtonKind.Ghost, size = ButtonSize.Small, contentColor = siteColors.mutedText)
