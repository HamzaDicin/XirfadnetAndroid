package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import kotlin.reflect.KClass

/** A page of the bottom bar with the pages that belong to it, as the website's addresses do ("/jobs/…"). */
internal enum class Tab(val label: Int, val icon: ImageVector, val route: Any, vararg val pages: KClass<*>) {
    Home(R.string.nav_home, Lucide.Home, HomeRoute, HomeRoute::class),
    Jobs(R.string.nav_jobs, Lucide.Briefcase, JobsRoute(), JobsRoute::class, JobDetailRoute::class),
    Workers(R.string.nav_workers, Lucide.Users, WorkersRoute(), WorkersRoute::class, WorkerDetailRoute::class),
    Tenders(
        R.string.nav_tendersShort, Lucide.FileText, TendersRoute,
        TendersRoute::class, TenderDetailRoute::class, TenderNewRoute::class, TenderManageRoute::class,
    ),
    Messages(R.string.nav_messages, Lucide.MessageCircle, MessagesRoute, MessagesRoute::class, ChatRoute::class),
    Dashboard(
        R.string.nav_dashboard, Lucide.LayoutDashboard, DashboardRoute,
        DashboardRoute::class, ProfileEditRoute::class, VerificationRoute::class, MyApplicationsRoute::class, MyJobsRoute::class,
        JobFormRoute::class, ApplicantsRoute::class, FavouritesRoute::class, MyTendersRoute::class,
    ),
    Admin(R.string.nav_admin, Lucide.Shield, AdminRoute, AdminRoute::class),
    Login(R.string.nav_login, Lucide.LogIn, LoginRoute(), LoginRoute::class),
}

internal fun tabOf(destination: NavDestination?): Tab? = destination?.let { d -> Tab.entries.firstOrNull { tab -> tab.pages.any { d.hasRoute(it) } } }

/** The pages at the bottom for whoever uses the app (MobileNav.tsx). The admin page is only there when is_admin() said so. */
internal fun tabs(auth: AuthState): List<Tab> = listOf(Tab.Home, Tab.Jobs, Tab.Workers, Tab.Tenders) + when {
    auth.user?.isAdmin == true -> listOf(Tab.Admin)
    auth.role == Role.Admin -> emptyList()
    auth.user != null -> listOf(Tab.Messages, Tab.Dashboard)
    auth == AuthState.SignedOut -> listOf(Tab.Login)
    else -> emptyList()
}

@Composable
internal fun BottomBar(tabs: List<Tab>, selected: Tab?, unreadMessages: Boolean, onOpen: (Tab) -> Unit) {
    val c = siteColors
    val name = stringResource(R.string.nav_main)
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.background)
            .drawBehind { drawRect(c.border, size = Size(size.width, 1.dp.toPx())) }
            .navigationBarsPadding()
            .semantics { contentDescription = name }
            .selectableGroup(),
    ) {
        tabs.forEach { tab -> TabButton(tab, tab == selected, dot = tab == Tab.Messages && unreadMessages, Modifier.weight(1f)) { onOpen(tab) } }
    }
}

@Composable
private fun TabButton(tab: Tab, selected: Boolean, dot: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = siteColors
    val color = if (selected) c.foreground else c.mutedText
    Column(
        modifier
            .selectable(selected, role = SemanticsRole.Tab, onClick = onClick)
            .drawBehind { if (selected) drawRect(c.foreground, Offset.Zero, Size(size.width, 2.dp.toPx())) }
            .padding(top = 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            if (dot) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp).size(8.dp).background(c.accent, CircleShape))
        }
        Text(
            stringResource(tab.label), style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
