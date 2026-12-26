package com.xirfadnet.app.ui.navigation

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.AppViewModel
import com.xirfadnet.app.ui.account.AccountActions
import com.xirfadnet.app.ui.account.AccountScreen
import com.xirfadnet.app.ui.admin.AdminBadges
import com.xirfadnet.app.ui.admin.AdminFiguresViewModel
import com.xirfadnet.app.ui.admin.AdminInboxScreen
import com.xirfadnet.app.ui.admin.AdminJobsScreen
import com.xirfadnet.app.ui.admin.AdminNamedScreen
import com.xirfadnet.app.ui.admin.AdminOverviewScreen
import com.xirfadnet.app.ui.admin.AdminReportsScreen
import com.xirfadnet.app.ui.admin.AdminReviewsScreen
import com.xirfadnet.app.ui.admin.AdminSettingsScreen
import com.xirfadnet.app.ui.admin.AdminTendersScreen
import com.xirfadnet.app.ui.admin.AdminUsersScreen
import com.xirfadnet.app.ui.admin.AdminVerificationScreen
import com.xirfadnet.app.ui.auth.ForgotPasswordPage
import com.xirfadnet.app.ui.auth.LoginPage
import com.xirfadnet.app.ui.auth.ResetPasswordPage
import com.xirfadnet.app.ui.auth.SignupPage
import com.xirfadnet.app.ui.components.AnnouncementBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.OfflineBanner
import com.xirfadnet.app.ui.components.RowSkeletons
import com.xirfadnet.app.ui.components.SuspendedBanner
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.dashboard.DashboardScreen
import com.xirfadnet.app.ui.home.HomeScreen
import com.xirfadnet.app.ui.info.AboutScreen
import com.xirfadnet.app.ui.info.ContactScreen
import com.xirfadnet.app.ui.info.LegalScreen
import com.xirfadnet.app.ui.info.NotFoundScreen
import com.xirfadnet.app.ui.jobs.JobDetailScreen
import com.xirfadnet.app.ui.jobs.JobsScreen
import com.xirfadnet.app.ui.messages.ChatScreen
import com.xirfadnet.app.ui.messages.ConversationsScreen
import com.xirfadnet.app.ui.notifications.NotificationsScreen
import com.xirfadnet.app.ui.profile.ProfileEditScreen
import com.xirfadnet.app.ui.tenders.MyTendersScreen
import com.xirfadnet.app.ui.tenders.TenderDetailScreen
import com.xirfadnet.app.ui.tenders.TenderManageScreen
import com.xirfadnet.app.ui.tenders.TenderNewScreen
import com.xirfadnet.app.ui.tenders.TendersScreen
import com.xirfadnet.app.ui.theme.siteColors
import com.xirfadnet.app.ui.verification.VerificationScreen
import com.xirfadnet.app.ui.work.ApplicantsScreen
import com.xirfadnet.app.ui.work.FavouritesScreen
import com.xirfadnet.app.ui.work.JobFormScreen
import com.xirfadnet.app.ui.work.MyApplicationsScreen
import com.xirfadnet.app.ui.work.MyJobsScreen
import com.xirfadnet.app.ui.workers.WorkerDetailScreen
import com.xirfadnet.app.ui.workers.WorkersScreen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The whole app: the header, the bottom bar and the page between them. */
@Composable
fun AppNavHost(
    appViewModel: AppViewModel,
    deepLink: IncomingLink?,
    onDeepLinkHandled: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    val messages = remember { SnackbarHostState() }
    val say = rememberSay(messages)
    var leaving by remember { mutableStateOf(false) }
    val signOut = remember(appViewModel) {
        {
            leaving = true
            appViewModel.signOut()
        }
    }
    val pages = remember(appViewModel, navController, say) { Pages(navController, appViewModel, say, signOut) }

    ForegroundEffect(appViewModel::foreground)
    AccountEffect(appViewModel.authState, navController, byItself = { !leaving }) { leaving = false }
    DeepLinkEffect(deepLink, appViewModel.authState, navController, onDeepLinkHandled)
    ShowToasts(appViewModel.notices, say)

    val menu = rememberDrawerState(DrawerValue.Closed)
    WithAdminMenu(menu, appViewModel, navController, pages.around) {
        AppFrame(
            messages,
            header = { Top(appViewModel, navController, pages.around, signOut, menu) },
            bottomBar = { Bottom(appViewModel, navController, pages.around) },
        ) {
            NavHost(
                navController, startDestination = HomeRoute,
                enterTransition = { fadeIn(tween(FADE_MS)) }, exitTransition = { fadeOut(tween(FADE_MS)) },
            ) {
                publicPages(pages)
                tenderPages(pages)
                loginPages(pages)
                dashboardPages(pages)
                messagePages(pages)
                adminPages(pages)
            }
        }
    }
}

/** Short: opening a page should feel immediate. */
private const val FADE_MS = 120

/** The page of the admin area that is open, if whoever is logged in may be there. */
@Composable
private fun openAdminPage(app: AppViewModel, navController: NavController): AdminPage? {
    val auth by app.authState.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    return if (auth.user?.isAdmin == true) adminPageOf(entry) else null
}

/** The admin menu beside the whole app. Its figures are those of the overview, which lies below every page of that area. */
@Composable
private fun WithAdminMenu(menu: DrawerState, app: AppViewModel, navController: NavController, nav: Navigator, content: @Composable () -> Unit) {
    val page = openAdminPage(app, navController)
    val entry by navController.currentBackStackEntryAsState()
    val overview = remember(entry, page) { if (page == null) null else runCatching { navController.getBackStackEntry<AdminRoute>() }.getOrNull() }
    val badges = overview?.let { hiltViewModel<AdminFiguresViewModel>(it).badges.collectAsStateWithLifecycle().value } ?: AdminBadges()
    AdminMenu(menu, page, badges, nav, content)
}

@Composable
private fun Top(app: AppViewModel, navController: NavController, nav: Navigator, onSignOut: () -> Unit, menu: DrawerState) {
    val auth by app.authState.collectAsStateWithLifecycle()
    val unread by app.unread.collectAsStateWithLifecycle()
    val online by app.online.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val dismissed by app.announcementDismissed.collectAsStateWithLifecycle()
    Column(Modifier.background(siteColors.background).statusBarsPadding()) {
        if (openAdminPage(app, navController) != null) {
            val scope = rememberCoroutineScope()
            AdminHeader(app.language, app::setLanguage, app::setTheme, onSignOut, { scope.launch { menu.open() } }, nav)
        } else {
            val announcement = settings?.announcement(app.language).orEmpty()
            if (announcement.isNotBlank() && !dismissed) AnnouncementBanner(announcement, app::dismissAnnouncement)
            SiteHeader(auth, unread.notifications ?: 0, app.language, app::setLanguage, app::setTheme, onSignOut, nav)
        }
        if (auth.user?.profile?.isSuspended == true) SuspendedBanner()
        if (!online) OfflineBanner()
    }
}

@Composable
private fun Bottom(app: AppViewModel, navController: NavController, nav: Navigator) {
    val auth by app.authState.collectAsStateWithLifecycle()
    val unread by app.unread.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    // A conversation needs the room for the messages and the keyboard; the admin area has its own menu
    if (entry?.destination?.hasRoute(ChatRoute::class) == true || openAdminPage(app, navController) != null) return
    BottomBar(tabs(auth), tabOf(entry?.destination), (unread.messages ?: 0) > 0) { nav.openTab(it.route) }
}

/** What the pages are built with. The same object as long as the app is open: the pages are only described once. */
private class Pages(
    private val nav: NavHostController,
    val app: AppViewModel,
    val say: (message: String, done: Boolean) -> Unit,
    val signOut: () -> Unit,
) {
    /** For the header and the bottom bar. */
    val around: Navigator = AppNavigator(nav, null, say)

    fun navigator(page: NavBackStackEntry): Navigator = AppNavigator(nav, page, say)

    fun signedIn(next: Any) = nav.afterLogin(next)

    /** "Log in" on the sign-up page goes back to the login page it was opened from. */
    fun login() {
        if (!nav.popBackStack<LoginRoute>(inclusive = false)) {
            nav.navigate(LoginRoute()) { popUpTo<SignupRoute> { inclusive = true } }
        }
    }
}

private inline fun <reified R : Any> NavGraphBuilder.page(pages: Pages, crossinline content: @Composable (Navigator, NavBackStackEntry) -> Unit) =
    composable<R> { entry -> content(remember(entry, pages) { pages.navigator(entry) }, entry) }

/** A page of the user's account, once their profile is known: a visitor is asked to log in. */
private inline fun <reified R : Any> NavGraphBuilder.accountPage(
    pages: Pages,
    crossinline content: @Composable (Navigator, AuthState.SignedIn) -> Unit,
) = page<R>(pages) { nav, _ ->
    val auth by pages.app.authState.collectAsStateWithLifecycle()
    val user = auth.user
    when {
        user == null -> {
            RowSkeletons()
            if (auth == AuthState.SignedOut) LaunchedEffect(Unit) { nav.replace(LoginRoute()) }
        }
        user.profile == null -> ProfilePending(pages.app::loadProfile)
        else -> content(nav, user)
    }
}

/** While the profile of whoever is logged in is on its way, and the way to ask for it again when it did not arrive. */
@Composable
internal fun ProfilePending(load: suspend () -> Unit) {
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        missing = false
        load() // with a profile, the page itself takes this place
        missing = true
    }
    if (missing) ErrorState({ attempt++ }, Modifier.gutter().padding(top = 32.dp)) else RowSkeletons(Modifier.padding(top = 32.dp))
}

/** A page of the administration: only when is_admin() said so. Row-level security still decides on the server. */
private inline fun <reified R : Any> NavGraphBuilder.adminPage(pages: Pages, crossinline content: @Composable (Navigator, AuthState.SignedIn) -> Unit) =
    accountPage<R>(pages) { nav, user ->
        when {
            user.isAdmin -> content(nav, user)
            user.adminChecked -> LaunchedEffect(Unit) { nav.openTab(HomeRoute) }
            else -> RowSkeletons()
        }
    }

private fun NavGraphBuilder.publicPages(pages: Pages) {
    page<HomeRoute>(pages) { nav, _ ->
        val auth by pages.app.authState.collectAsStateWithLifecycle()
        HomeScreen(auth, nav)
    }
    page<JobsRoute>(pages) { nav, _ ->
        val auth by pages.app.authState.collectAsStateWithLifecycle()
        JobsScreen(canPost = auth.role == Role.Employer, nav)
    }
    page<JobDetailRoute>(pages) { nav, _ -> JobDetailScreen(nav) }
    page<WorkersRoute>(pages) { nav, _ -> WorkersScreen(nav) }
    page<WorkerDetailRoute>(pages) { nav, _ -> WorkerDetailScreen(nav) }
    page<AboutRoute>(pages) { nav, _ -> AboutScreen(nav) }
    page<ContactRoute>(pages) { _, _ -> ContactScreen() }
    page<LegalRoute>(pages) { _, entry -> LegalScreen(entry.toRoute<LegalRoute>().privacy) }
    page<NotFoundRoute>(pages) { nav, _ -> NotFoundScreen(onHome = { nav.openTab(HomeRoute) }, onJobs = { nav.openTab(JobsRoute()) }) }
}

private fun NavGraphBuilder.tenderPages(pages: Pages) {
    page<TendersRoute>(pages) { nav, _ -> TendersScreen(nav) }
    page<TenderDetailRoute>(pages) { nav, _ -> TenderDetailScreen(nav) }
    page<TenderNewRoute>(pages) { nav, _ -> TenderNewScreen(nav) }
    page<TenderManageRoute>(pages) { nav, _ -> TenderManageScreen(nav) }
    accountPage<MyTendersRoute>(pages) { nav, _ -> MyTendersScreen(nav) }
}

private fun NavGraphBuilder.loginPages(pages: Pages) {
    page<LoginRoute>(pages) { nav, entry ->
        val auth by pages.app.authState.collectAsStateWithLifecycle()
        LoginPage(auth.user != null, { pages.signedIn(nextRoute(entry.toRoute<LoginRoute>().next)) }, nav)
    }
    page<SignupRoute>(pages) { nav, _ ->
        val auth by pages.app.authState.collectAsStateWithLifecycle()
        SignupPage(auth.user != null, pages::signedIn, pages::login, nav)
    }
    page<ForgotPasswordRoute>(pages) { nav, _ -> ForgotPasswordPage(nav) }
    page<ResetPasswordRoute>(pages) { nav, _ -> ResetPasswordPage({ pages.signedIn(DashboardRoute) }, nav) }
}

private fun NavGraphBuilder.dashboardPages(pages: Pages) {
    accountPage<DashboardRoute>(pages) { nav, user ->
        when {
            // Administrators have their own pages instead, as on the website
            user.isAdmin -> LaunchedEffect(Unit) { nav.openTab(AdminRoute) }
            user.profile?.role == Role.Admin && !user.adminChecked -> RowSkeletons()
            else -> DashboardScreen(user, nav)
        }
    }
    accountPage<ProfileEditRoute>(pages) { nav, user -> ProfileEditScreen(user, nav) }
    accountPage<AccountRoute>(pages) { nav, user ->
        val theme by pages.app.theme.collectAsStateWithLifecycle()
        AccountScreen(user, pages.app.language, theme ?: ThemeMode.System, AccountActions(pages.app::setLanguage, pages.app::setTheme, pages.signOut), nav)
    }
    accountPage<MyApplicationsRoute>(pages) { nav, _ -> MyApplicationsScreen(nav) }
    accountPage<MyJobsRoute>(pages) { nav, _ -> MyJobsScreen(nav) }
    accountPage<JobFormRoute>(pages) { nav, user -> JobFormScreen(user.profile?.isSuspended == true, nav) }
    accountPage<ApplicantsRoute>(pages) { nav, _ -> ApplicantsScreen(nav) }
    accountPage<FavouritesRoute>(pages) { nav, _ -> FavouritesScreen(nav) }
    accountPage<VerificationRoute>(pages) { nav, _ -> VerificationScreen(nav) }
}

private fun NavGraphBuilder.messagePages(pages: Pages) {
    accountPage<MessagesRoute>(pages) { nav, user -> ConversationsScreen(user, nav) }
    accountPage<ChatRoute>(pages) { nav, user -> ChatScreen(user, nav) }
    accountPage<NotificationsRoute>(pages) { nav, user -> NotificationsScreen(user, nav) }
}

private fun NavGraphBuilder.adminPages(pages: Pages) {
    adminPage<AdminRoute>(pages) { nav, _ -> AdminOverviewScreen(nav) }
    adminPage<AdminUsersRoute>(pages) { nav, _ -> AdminUsersScreen(nav) }
    adminPage<AdminVerificationRoute>(pages) { nav, _ -> AdminVerificationScreen(nav) }
    adminPage<AdminJobsRoute>(pages) { nav, _ -> AdminJobsScreen(nav) }
    adminPage<AdminTendersRoute>(pages) { nav, _ -> AdminTendersScreen(nav) }
    adminPage<AdminReportsRoute>(pages) { nav, _ -> AdminReportsScreen(nav) }
    adminPage<AdminReviewsRoute>(pages) { nav, _ -> AdminReviewsScreen(nav) }
    adminPage<AdminNamedRoute>(pages) { nav, _ -> AdminNamedScreen(nav) }
    adminPage<AdminInboxRoute>(pages) { nav, _ -> AdminInboxScreen(nav) }
    adminPage<AdminSettingsRoute>(pages) { nav, _ -> AdminSettingsScreen(nav) }
}

/** Tells whether the app is on screen. Nobody has left when the screen is only built anew: in another language, or turned. */
@Composable
internal fun ForegroundEffect(onChange: (Boolean) -> Unit) {
    val activity = LocalActivity.current
    LifecycleResumeEffect(onChange) {
        onChange(true)
        onPauseOrDispose { if (activity?.isChangingConfigurations != true) onChange(false) }
    }
}

/**
 * When whoever was logged in is gone, their pages go too. After "log out" that leads home; when the session ended
 * [byItself], the user is asked to log in again.
 */
@Composable
internal fun AccountEffect(auth: StateFlow<AuthState>, nav: NavController, byItself: () -> Boolean, onLeft: () -> Unit) {
    var known by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(auth, nav) {
        auth.collect { state ->
            if (state == AuthState.Loading) return@collect
            val now = state.user?.userId
            if (known != null && known != now) {
                nav.currentBackStackEntryFlow.first()
                nav.leaveAccount()
                if (now == null && byItself()) nav.navigate(LoginRoute())
                onLeft()
            }
            known = now
        }
    }
}

/**
 * Website links: wait for the session, then open the page, or log in first for pages that
 * need an account (Login.tsx `?next=`), as the website's ProtectedRoute does.
 */
@Composable
private fun DeepLinkEffect(link: IncomingLink?, auth: StateFlow<AuthState>, nav: NavController, onHandled: () -> Unit) {
    LaunchedEffect(link) {
        if (link == null) return@LaunchedEffect
        val target = DeepLinks.parseLocation(link.location, link.fragment)
        val session = auth.first { it != AuthState.Loading }
        nav.currentBackStackEntryFlow.first()
        nav.show(if (target.needsSignIn && session.user == null) LoginRoute(next = link.location) else target.route)
        onHandled()
    }
}

/** Where to go after logging in: the `next` page when it is one of ours, otherwise the dashboard. */
internal fun nextRoute(next: String?): Any {
    val safe = next?.takeIf(DeepLinks::isSafeNext) ?: return DashboardRoute
    val route = DeepLinks.parseLocation(safe).route
    return if (route is NotFoundRoute || route is LoginRoute) DashboardRoute else route
}
