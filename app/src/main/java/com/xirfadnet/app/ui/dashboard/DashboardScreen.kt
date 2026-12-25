package com.xirfadnet.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.outdent
import com.xirfadnet.app.ui.navigation.AccountRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** The first page after logging in: what is new, and the way to everything of one's own (Dashboard.tsx). */
@Composable
fun DashboardScreen(user: AuthState.SignedIn, nav: Navigator) {
    val profile = user.profile ?: return
    when (profile.role) {
        Role.Worker -> WorkerDashboard(profile, nav)
        Role.Employer -> EmployerDashboard(profile, nav)
        // Somebody whose administration rights are suspended
        Role.Admin -> DashboardPage(profile, emptyList(), {}) {
            XnButton(stringResource(R.string.nav_accountSettings), { nav.open(AccountRoute) }, Modifier.gutter(), kind = ButtonKind.Outline)
        }
    }
}

/** The greeting and the [parts] of a dashboard. What could not be refreshed is said once, above them. */
@Composable
internal fun DashboardPage(profile: Profile, parts: List<Loaded<*>>, onRefresh: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ScrollPage(parts.any { it.loading }, onRefresh, padding = PagePadding) {
        Column(Modifier.gutter().padding(bottom = 32.dp)) {
            Text(stringResource(R.string.dashboard_welcomeBack), style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText)
            Text(
                profile.fullName.ifBlank { stringResource(R.string.common_myAccount) }, style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 4.dp).semantics { heading() },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            parts.firstOrNull { it.value != null && it.error != null }?.error?.let { RefreshFailed(it, onRefresh, Modifier.gutter()) }
            content()
        }
    }
}

/** A figure of the panel: a placeholder (null) while it is on its way, a dash when it could not be loaded. */
@Composable
internal fun figure(number: Number?, loading: Boolean): String? =
    number?.let { Formatters.number(it, currentLanguage()) } ?: stringResource(R.string.app_none).takeUnless { loading }

/** The quiet link at the end of a card's title. */
@Composable
internal fun ViewAll(onClick: () -> Unit) = XnButton(
    stringResource(R.string.common_viewAll), onClick, Modifier.outdent(Alignment.End), kind = ButtonKind.Ghost, size = ButtonSize.Small,
    trailingIcon = Lucide.ArrowRight,
)
