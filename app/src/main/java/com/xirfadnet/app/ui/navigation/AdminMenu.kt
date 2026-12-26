package com.xirfadnet.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.admin.AdminBadges
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.QuietWhite
import com.xirfadnet.app.ui.components.StopTyping
import com.xirfadnet.app.ui.components.WhiteLine
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.XnLogo
import com.xirfadnet.app.ui.theme.LightStatusBar
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.siteColors
import kotlinx.coroutines.launch

/** The pages of the admin area, in the order of its menu, with the number of things that wait there. */
internal enum class AdminPage(@StringRes val label: Int, val icon: ImageVector, val route: Any, val waiting: (AdminBadges) -> Long = { 0 }) {
    Overview(R.string.admin_nav_overview, Lucide.BarChart, AdminRoute),
    Users(R.string.admin_nav_users, Lucide.Users, AdminUsersRoute),
    Verification(R.string.admin_nav_verification, Lucide.FileCheck, AdminVerificationRoute, AdminBadges::verification),
    Jobs(R.string.admin_nav_jobs, Lucide.Briefcase, AdminJobsRoute, AdminBadges::jobs),
    Tenders(R.string.admin_nav_tenders, Lucide.FileText, AdminTendersRoute, AdminBadges::tenders),
    Reports(R.string.admin_nav_reports, Lucide.Flag, AdminReportsRoute, AdminBadges::reports),
    Reviews(R.string.admin_nav_reviews, Lucide.Star, AdminReviewsRoute),
    Trades(R.string.admin_nav_trades, Lucide.Wrench, AdminNamedRoute(NamedTable.Trades)),
    Places(R.string.admin_nav_locations, Lucide.MapPin, AdminNamedRoute(NamedTable.Locations)),
    Inbox(R.string.admin_nav_inbox, Lucide.Inbox, AdminInboxRoute, AdminBadges::inbox),
    Settings(R.string.admin_nav_settings, Lucide.Settings, AdminSettingsRoute),
}

/** The page of the admin area that is open; nothing on every other page. */
internal fun adminPageOf(entry: NavBackStackEntry?): AdminPage? = AdminPage.entries.firstOrNull { entry.shows(it.route) }

/** The top of the admin area (AdminApp.tsx): its menu, the logo, the language, light or dark, and the way out. */
@Composable
internal fun AdminHeader(
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onMenu: () -> Unit,
    nav: Navigator,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().height(HEAD).padding(horizontal = PageGutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            XnIconButton(Lucide.Menu, stringResource(R.string.admin_menu), onMenu, iconSize = 16.dp, room = 40.dp)
            HeaderLogo(stringResource(R.string.admin_nav_overview)) { nav.openTab(AdminRoute) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                LanguageMenu(language, onLanguage)
                ThemeButton(onTheme, room = 40.dp)
                XnIconButton(Lucide.LogOut, stringResource(R.string.nav_logout), onSignOut, iconSize = 16.dp, room = 40.dp)
            }
        }
        Hairline()
    }
}

/** The menu of the admin area. It slides over the whole app, and only while a [page] of that area is open. */
@Composable
internal fun AdminMenu(state: DrawerState, page: AdminPage?, badges: AdminBadges, nav: Navigator, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val open: (Any) -> Unit = { route ->
        scope.launch { state.close() }
        nav.openTab(route)
    }
    LaunchedEffect(page) { if (state.targetValue == DrawerValue.Open) state.close() }
    if (state.targetValue == DrawerValue.Open) {
        LightStatusBar()
        StopTyping()
    }
    ModalNavigationDrawer(
        drawerContent = {
            // Always as wide, also when it is empty: how far it slides is measured when it is not open
            ModalDrawerSheet(
                state, Modifier.width(MENU_WIDTH), drawerShape = RectangleShape,
                drawerContainerColor = siteColors.deep, drawerContentColor = Color.White,
            ) { if (page != null) Entries(page, badges, open) { scope.launch { state.close() } } }
        },
        drawerState = state,
        gesturesEnabled = state.isOpen,
        scrimColor = Color.Black.copy(alpha = SCRIM_ALPHA),
    ) { content() }
}

private val HEAD = 64.dp
private val MENU_WIDTH = 288.dp
private const val SCRIM_ALPHA = 0.5f

@Composable
private fun Entries(current: AdminPage, badges: AdminBadges, onOpen: (Any) -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(HEAD).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        XnLogo(height = 36.dp, plate = true)
        Spacer(Modifier.weight(1f))
        XnIconButton(Lucide.Close, stringResource(R.string.common_close), onClose, tint = Color.White, iconSize = 16.dp, room = 40.dp)
    }
    Hairline(color = WhiteLine)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AdminPage.entries.forEach { page -> Entry(page.icon, stringResource(page.label), page == current, page.waiting(badges)) { onOpen(page.route) } }
        Hairline(Modifier.padding(vertical = 8.dp), color = WhiteLine)
        Entry(Lucide.ExternalLink, stringResource(R.string.admin_viewSite), selected = false, waiting = 0) { onOpen(HomeRoute) }
    }
}

@Composable
private fun Entry(icon: ImageVector, label: String, selected: Boolean, waiting: Long, onClick: () -> Unit) {
    val color = if (selected) Color.White else QuietWhite
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) WhiteLine else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = color, modifier = Modifier.weight(1f))
        if (waiting > 0) {
            Text(
                waiting.toString(),
                style = MaterialTheme.typography.labelSmall.merge(TabularFigures).copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.background(WhiteLine, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}
