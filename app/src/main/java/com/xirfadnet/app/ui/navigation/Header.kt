package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.CountBadge
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.XnLogo
import com.xirfadnet.app.ui.components.XnMenu
import com.xirfadnet.app.ui.components.XnMenuItem
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** Badge text of the website's bell: the number, or "9+". */
fun badgeText(count: Long): String = if (count > BADGE_MAX) "$BADGE_MAX+" else count.toString()

private const val BADGE_MAX = 9L

/** The top of every page (Header.tsx): the logo, the language, light or dark, the bell and the account menu. */
@Composable
internal fun SiteHeader(
    auth: AuthState,
    unread: Long,
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    nav: Navigator,
) {
    Column {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = PageGutter), verticalAlignment = Alignment.CenterVertically) {
            val home = stringResource(R.string.nav_home)
            HeaderLogo(home) { nav.openTab(HomeRoute) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                LanguageMenu(language, onLanguage)
                ThemeButton(onTheme)
                if (auth.user != null) {
                    Bell(unread) { nav.open(NotificationsRoute) }
                    AccountMenu(auth.user?.profile, onSignOut, nav)
                } else if (auth == AuthState.Loading) {
                    SkeletonBox(Modifier.padding(start = 4.dp).size(36.dp), round = true)
                }
            }
        }
        Hairline()
    }
}

/** The logo at the start of a header. On a very narrow phone it becomes smaller, and not the buttons after it. */
@Composable
internal fun RowScope.HeaderLogo(leadsTo: String, onClick: () -> Unit) {
    Box(Modifier.weight(1f)) {
        XnLogo(Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = leadsTo, role = SemanticsRole.Button, onClick = onClick))
    }
}

@Composable
internal fun LanguageMenu(current: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.nav_language)
    Box {
        Row(
            Modifier
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = SemanticsRole.DropdownList) { open = true }
                .semantics(mergeDescendants = true) { contentDescription = label }
                .height(40.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Lucide.Languages, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(current.short, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
        }
        XnMenu(open, { open = false }) {
            AppLanguage.entries.forEach { language ->
                XnMenuItem(
                    language.label,
                    {
                        open = false
                        onSelect(language)
                    },
                    selected = language == current,
                )
            }
        }
    }
}

/** One tap changes between light and dark. "As the phone" can be chosen in the account settings. */
@Composable
internal fun ThemeButton(onTheme: (ThemeMode) -> Unit, room: Dp = 48.dp) {
    val dark = siteColors.isDark
    XnIconButton(
        if (dark) Lucide.Sun else Lucide.Moon,
        stringResource(if (dark) R.string.nav_lightMode else R.string.nav_darkMode),
        { onTheme(if (dark) ThemeMode.Light else ThemeMode.Dark) },
        iconSize = 18.dp,
        room = room,
    )
}

/** The bell with the number of unread notifications; opens their page. */
@Composable
private fun Bell(unread: Long, onClick: () -> Unit) {
    val label = stringResource(R.string.nav_notifications)
    Box {
        XnIconButton(Lucide.Bell, if (unread > 0) "$label (${badgeText(unread)})" else label, onClick, iconSize = 18.dp)
        if (unread > 0) CountBadge(badgeText(unread), Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp))
    }
}

private class Entry(val icon: ImageVector, val label: Int, val route: Any, val tab: Boolean = false)

@Composable
private fun AccountMenu(profile: Profile?, onSignOut: () -> Unit, nav: Navigator) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.nav_account)
    Box(Modifier.padding(start = 4.dp)) {
        Box(
            Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(role = SemanticsRole.DropdownList) { open = true }
                .semantics { contentDescription = label },
        ) {
            if (profile == null) {
                SkeletonBox(Modifier.size(36.dp))
            } else {
                Avatar(profile.avatarUrl, profile.fullName.ifBlank { "?" }, 36.dp, style = MaterialTheme.typography.titleSmall)
            }
        }
        XnMenu(open, { open = false }) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(min = 200.dp)) {
                Text(
                    profile?.fullName.orEmpty().ifBlank { stringResource(R.string.common_myAccount) },
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                profile?.let { Text(stringResource(it.role.label), style = MaterialTheme.typography.labelMedium, color = siteColors.mutedText) }
            }
            Hairline(Modifier.padding(vertical = 4.dp))
            entries(profile).forEach { e ->
                XnMenuItem(
                    stringResource(e.label),
                    {
                        open = false
                        if (e.tab) nav.openTab(e.route) else nav.open(e.route)
                    },
                    icon = e.icon,
                )
            }
            Hairline(Modifier.padding(vertical = 4.dp))
            XnMenuItem(
                stringResource(R.string.nav_logout),
                {
                    open = false
                    onSignOut()
                },
                icon = Lucide.LogOut,
            )
        }
    }
}

private fun entries(profile: Profile?): List<Entry> = buildList {
    if (profile?.role == Role.Admin) {
        add(Entry(Lucide.Shield, R.string.nav_admin, AdminRoute, tab = true))
    } else {
        add(Entry(Lucide.LayoutDashboard, R.string.nav_dashboard, DashboardRoute, tab = true))
        add(Entry(Lucide.UserCog, R.string.nav_editProfile, ProfileEditRoute))
        add(Entry(Lucide.FileText, R.string.tenders_myTendersTitle, MyTendersRoute))
        if (profile?.role == Role.Worker) add(Entry(Lucide.User, R.string.nav_publicProfile, WorkerDetailRoute(profile.id)))
    }
    add(Entry(Lucide.UserCog, R.string.nav_accountSettings, AccountRoute))
}
