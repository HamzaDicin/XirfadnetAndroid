package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.AppViewModel
import com.xirfadnet.app.ui.admin.AdminDestination
import com.xirfadnet.app.ui.admin.AdminHomeScreen
import com.xirfadnet.app.ui.admin.AdminInboxScreen
import com.xirfadnet.app.ui.admin.AdminJobsActions
import com.xirfadnet.app.ui.admin.AdminJobsScreen
import com.xirfadnet.app.ui.admin.AdminNamedScreen
import com.xirfadnet.app.ui.admin.AdminOverviewScreen
import com.xirfadnet.app.ui.admin.AdminReportsActions
import com.xirfadnet.app.ui.admin.AdminReportsScreen
import com.xirfadnet.app.ui.admin.AdminReviewsScreen
import com.xirfadnet.app.ui.admin.AdminSettingsScreen
import com.xirfadnet.app.ui.admin.AdminTendersActions
import com.xirfadnet.app.ui.admin.AdminTendersScreen
import com.xirfadnet.app.ui.admin.AdminUsersActions
import com.xirfadnet.app.ui.admin.AdminUsersScreen
import com.xirfadnet.app.ui.admin.AdminVerificationActions
import com.xirfadnet.app.ui.admin.AdminVerificationScreen
import com.xirfadnet.app.ui.account.AccountLinks
import com.xirfadnet.app.ui.account.AccountScreen
import com.xirfadnet.app.ui.account.themeLabel
import com.xirfadnet.app.ui.auth.ForgotPasswordRoute as ForgotPasswordContent
import com.xirfadnet.app.ui.auth.LoginRoute as LoginContent
import com.xirfadnet.app.ui.auth.ResetPasswordRoute as ResetPasswordContent
import com.xirfadnet.app.ui.auth.SignupRoute as SignupContent
import com.xirfadnet.app.ui.components.AnnouncementBanner
import com.xirfadnet.app.ui.components.OfflineBanner
import com.xirfadnet.app.ui.components.XnLogo
import com.xirfadnet.app.ui.dashboard.DashboardActions
import com.xirfadnet.app.ui.dashboard.DashboardScreen
import com.xirfadnet.app.ui.home.HomeActions
import com.xirfadnet.app.ui.home.HomeScreen
import com.xirfadnet.app.ui.info.AboutScreen
import com.xirfadnet.app.ui.info.ContactScreen
import com.xirfadnet.app.ui.info.LegalScreen
import com.xirfadnet.app.ui.info.NotFoundScreen
import com.xirfadnet.app.ui.jobs.JobDetailActions
import com.xirfadnet.app.ui.jobs.JobDetailScreen
import com.xirfadnet.app.ui.jobs.JobsScreen
import com.xirfadnet.app.ui.messages.ChatActions
import com.xirfadnet.app.ui.messages.ChatScreen
import com.xirfadnet.app.ui.messages.ConversationsScreen
import com.xirfadnet.app.ui.notifications.NotificationTarget
import com.xirfadnet.app.ui.notifications.NotificationsScreen
import com.xirfadnet.app.ui.profile.ProfileEditActions
import com.xirfadnet.app.ui.profile.ProfileEditScreen
import com.xirfadnet.app.ui.tenders.MyTendersActions
import com.xirfadnet.app.ui.tenders.MyTendersScreen
import com.xirfadnet.app.ui.tenders.TenderDetailActions
import com.xirfadnet.app.ui.tenders.TenderDetailScreen
import com.xirfadnet.app.ui.tenders.TenderManageActions
import com.xirfadnet.app.ui.tenders.TenderManageScreen
import com.xirfadnet.app.ui.tenders.TenderNewActions
import com.xirfadnet.app.ui.tenders.TenderNewScreen
import com.xirfadnet.app.ui.tenders.TendersScreen
import com.xirfadnet.app.ui.verification.VerificationScreen
import com.xirfadnet.app.ui.work.ApplicantsActions
import com.xirfadnet.app.ui.work.ApplicantsScreen
import com.xirfadnet.app.ui.work.FavouritesScreen
import com.xirfadnet.app.ui.work.JobFormActions
import com.xirfadnet.app.ui.work.JobFormScreen
import com.xirfadnet.app.ui.work.MyApplicationsScreen
import com.xirfadnet.app.ui.work.MyJobsActions
import com.xirfadnet.app.ui.work.MyJobsScreen
import com.xirfadnet.app.ui.workers.WorkerDetailActions
import com.xirfadnet.app.ui.workers.WorkerDetailScreen
import com.xirfadnet.app.ui.workers.WorkersScreen
import kotlin.reflect.KClass
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private data class BottomItem(val route: Any, val routeClass: KClass<*>, val label: Int, val icon: ImageVector, val badge: Long = 0)

/** Badge text as the website's bell: the number, or "9+". */
fun badgeText(count: Long): String = if (count > BADGE_MAX) "$BADGE_MAX+" else count.toString()

private const val BADGE_MAX = 9L

/**
 * Bottom bar by role: workers and employers get Messages and Dashboard; signed-out users get
 * Tenders and Log in; admins get Tenders and Admin (MobileNav.tsx). The admin entry only ever
 * shows when is_admin() is true.
 */
private fun bottomItems(state: AuthState, unreadMessages: Long): List<BottomItem> = buildList {
    add(BottomItem(HomeRoute, HomeRoute::class, R.string.nav_home, Icons.Outlined.Home))
    add(BottomItem(JobsRoute(), JobsRoute::class, R.string.nav_jobs, Icons.Outlined.WorkOutline))
    add(BottomItem(WorkersRoute(), WorkersRoute::class, R.string.nav_workers, Icons.Outlined.Groups))
    val signedIn = state as? AuthState.SignedIn
    if (signedIn == null || signedIn.isAdmin) {
        add(BottomItem(TendersRoute, TendersRoute::class, R.string.nav_tendersShort, Icons.Outlined.Description))
    }
    if (signedIn != null && !signedIn.isAdmin) {
        add(BottomItem(MessagesRoute, MessagesRoute::class, R.string.nav_messages, Icons.AutoMirrored.Outlined.Chat, unreadMessages))
    }
    if (signedIn?.isAdmin == true) {
        add(BottomItem(AdminRoute, AdminRoute::class, R.string.nav_admin, Icons.Outlined.AdminPanelSettings))
    } else if (signedIn != null) {
        add(BottomItem(DashboardRoute, DashboardRoute::class, R.string.nav_dashboard, Icons.Outlined.Dashboard))
    } else {
        add(BottomItem(LoginRoute(), LoginRoute::class, R.string.nav_login, Icons.AutoMirrored.Outlined.Login))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(
    appViewModel: AppViewModel,
    deepLink: IncomingLink?,
    onDeepLinkHandled: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    val authState by appViewModel.authState.collectAsStateWithLifecycle()
    val theme by appViewModel.theme.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val passwordUpdated = stringResource(R.string.auth_passwordUpdated)
    val reportSent = stringResource(R.string.report_sent)
    val welcome = stringResource(R.string.auth_welcome)
    val online by appViewModel.online.collectAsStateWithLifecycle()
    val settings by appViewModel.settings.collectAsStateWithLifecycle()
    val announcementDismissed by appViewModel.announcementDismissed.collectAsStateWithLifecycle()
    val showMessage: (String) -> Unit = { message -> scope.launch { snackbar.showSnackbar(message) } }
    val unread by appViewModel.unread.collectAsStateWithLifecycle()
    val inChat = destination?.hasRoute(ChatRoute::class) == true

    LifecycleResumeEffect(appViewModel) {
        appViewModel.foreground(true)
        onPauseOrDispose { appViewModel.foreground(false) }
    }


    DeepLinkEffect(deepLink, appViewModel, navController, onDeepLinkHandled)

    fun goTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun afterSignIn(message: String?, route: Any = DashboardRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id)
            launchSingleTop = true
        }
        if (message != null) scope.launch { snackbar.showSnackbar(message) }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { XnLogo(height = 36.dp) },
                actions = {
                    if (authState is AuthState.SignedIn) {
                        NotificationBell(unread.notifications) { navController.navigate(NotificationsRoute) { launchSingleTop = true } }
                    }
                    LanguageMenu(appViewModel.language, appViewModel::setLanguage)
                    ThemeMenu(theme, appViewModel::setTheme)
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (!inChat) NavigationBar {
                bottomItems(authState, unread.messages).forEach { item ->
                    NavigationBarItem(
                        selected = destination?.hierarchy?.any { it.hasRoute(item.routeClass) } == true,
                        onClick = { goTopLevel(item.route) },
                        icon = { BadgedIcon(item.icon, item.badge) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
      Column(Modifier.padding(padding).consumeWindowInsets(padding)) {
        if (!online) OfflineBanner()
        val announcement = settings?.announcement(appViewModel.language).orEmpty()
        if (announcement.isNotBlank() && !announcementDismissed) AnnouncementBanner(announcement, appViewModel::dismissAnnouncement)
        NavHost(navController, startDestination = HomeRoute, modifier = Modifier.weight(1f)) {
            composable<HomeRoute> {
                HomeScreen(
                    signedIn = authState is AuthState.SignedIn,
                    actions = HomeActions(
                        search = { workers, trade, location ->
                            navController.navigate(if (workers) WorkersRoute(trade, location) else JobsRoute(trade, location))
                        },
                        signup = { employer -> navController.navigate(SignupRoute(employer)) },
                        dashboard = { goTopLevel(DashboardRoute) },
                        job = { navController.navigate(JobDetailRoute(it)) },
                        worker = { navController.navigate(WorkerDetailRoute(it)) },
                        tender = { navController.navigate(TenderDetailRoute(it)) },
                        allJobs = { goTopLevel(JobsRoute()) },
                        allWorkers = { goTopLevel(WorkersRoute()) },
                        allTenders = { navController.navigate(TendersRoute) },
                        postTender = { navController.navigate(TenderNewRoute) },
                        postJob = {
                            when (val a = authState) {
                                is AuthState.SignedIn ->
                                    if (a.profile?.role == Role.Employer) navController.navigate(JobFormRoute()) else goTopLevel(DashboardRoute)
                                else -> navController.navigate(SignupRoute(employer = true))
                            }
                        },
                        about = { navController.navigate(AboutRoute) },
                    ),
                )
            }
            marketGraph(navController, showMessage, reportSent, ::goTopLevel)
            composable<AboutRoute> {
                AboutScreen(
                    onSignup = { navController.navigate(SignupRoute()) },
                    onContact = { navController.navigate(ContactRoute) },
                    onTerms = { navController.navigate(LegalRoute(privacy = false)) },
                    onPrivacy = { navController.navigate(LegalRoute(privacy = true)) },
                )
            }
            composable<ContactRoute> { ContactScreen() }
            composable<LegalRoute> { entry -> LegalScreen(entry.toRoute<LegalRoute>().privacy) }
            composable<ProfileEditRoute> {
                SignedInOnly(authState, onSignedOut = { goTopLevel(LoginRoute()) }) {
                    ProfileEditScreen(
                        ProfileEditActions(
                            viewPublic = { navController.navigate(WorkerDetailRoute(it)) },
                            verification = { navController.navigate(VerificationRoute) },
                            message = showMessage,
                        ),
                    )
                }
            }
            composable<LoginRoute> { entry ->
                val next = entry.toRoute<LoginRoute>().next
                LoginContent(
                    onSignedIn = { afterSignIn(null, nextRoute(next)) },
                    onSignup = { navController.navigate(SignupRoute()) },
                    onForgot = { navController.navigate(ForgotPasswordRoute) },
                )
            }
            composable<SignupRoute> {
                SignupContent(
                    onSignedIn = { afterSignIn(welcome, ProfileEditRoute) },
                    onLogin = { navController.navigate(LoginRoute()) { popUpTo<SignupRoute> { inclusive = true } } },
                    onOpenTerms = { navController.navigate(LegalRoute(privacy = false)) },
                    onOpenPrivacy = { navController.navigate(LegalRoute(privacy = true)) },
                )
            }
            composable<ForgotPasswordRoute> {
                ForgotPasswordContent(
                    onBack = { navController.popBackStack() },
                    onContact = { navController.navigate(ContactRoute) },
                )
            }
            composable<ResetPasswordRoute> {
                ResetPasswordContent(
                    onDone = { afterSignIn(passwordUpdated) },
                    onRequestNewLink = { navController.navigate(ForgotPasswordRoute) { popUpTo<ResetPasswordRoute> { inclusive = true } } },
                )
            }
            dashboardGraph(navController, authState, showMessage, ::goTopLevel)
            workGraph(navController, authState, showMessage, ::goTopLevel)
            messagingGraph(navController, authState, showMessage, ::goTopLevel)
            tendersGraph(navController, authState, showMessage, ::goTopLevel, reportSent)
            adminGraph(navController, authState, showMessage, ::goTopLevel)
            composable<AccountRoute> {
                SignedInOnly(authState, onSignedOut = { goTopLevel(HomeRoute) }) { signedIn ->
                    AccountScreen(
                        state = signedIn,
                        language = appViewModel.language,
                        theme = theme,
                        onLanguage = appViewModel::setLanguage,
                        onTheme = appViewModel::setTheme,
                        onPasswordSaved = { scope.launch { snackbar.showSnackbar(passwordUpdated) } },
                        onSignOut = appViewModel::signOut,
                        links = AccountLinks(
                            about = { navController.navigate(AboutRoute) },
                            contact = { navController.navigate(ContactRoute) },
                            terms = { navController.navigate(LegalRoute(privacy = false)) },
                            privacy = { navController.navigate(LegalRoute(privacy = true)) },
                        ),
                        onMessage = showMessage,
                    )
                }
            }
            composable<NotFoundRoute> { NotFoundScreen(onHome = { goTopLevel(HomeRoute) }) }
        }
      }
    }
}

/** Public lists and detail pages (jobs, workers, tenders list); "log in" comes back to the same page. */
private fun NavGraphBuilder.marketGraph(
    navController: NavHostController,
    showMessage: (String) -> Unit,
    reportSent: String,
    goTopLevel: (Any) -> Unit,
) {
    composable<JobsRoute> { JobsScreen(onJob = { navController.navigate(JobDetailRoute(it)) }) }
    composable<JobDetailRoute> { entry ->
        val jobId = entry.toRoute<JobDetailRoute>().id
        JobDetailScreen(
            JobDetailActions(
                back = { if (!navController.popBackStack()) goTopLevel(JobsRoute()) },
                login = { navController.navigate(LoginRoute(next = "/jobs/$jobId")) },
                signupWorker = { navController.navigate(SignupRoute()) },
                reported = { showMessage(reportSent) },
                applicants = { navController.navigate(ApplicantsRoute(it)) },
                edit = { navController.navigate(JobFormRoute(it)) },
                message = showMessage,
                chat = { navController.navigate(ChatRoute(it)) },
            ),
        )
    }
    composable<WorkersRoute> { WorkersScreen(onWorker = { navController.navigate(WorkerDetailRoute(it)) }) }
    composable<WorkerDetailRoute> { entry ->
        val workerId = entry.toRoute<WorkerDetailRoute>().id
        WorkerDetailScreen(
            WorkerDetailActions(
                back = { if (!navController.popBackStack()) goTopLevel(WorkersRoute()) },
                login = { navController.navigate(LoginRoute(next = "/workers/$workerId")) },
                editProfile = { navController.navigate(ProfileEditRoute) },
                message = showMessage,
                chat = { navController.navigate(ChatRoute(it)) },
            ),
        )
    }
    composable<TendersRoute> {
        TendersScreen(onTender = { navController.navigate(TenderDetailRoute(it)) }, onPost = { navController.navigate(TenderNewRoute) })
    }
}

/**
 * Website links: wait for the session, then open the page, or log in first for pages that
 * need an account (Login.tsx `?next=`), as the website's ProtectedRoute does.
 */
@Composable
private fun DeepLinkEffect(deepLink: IncomingLink?, appViewModel: AppViewModel, navController: NavHostController, onHandled: () -> Unit) {
    LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        val target = DeepLinks.parseLocation(link.location, link.fragment)
        val session = appViewModel.authState.first { it != AuthState.Loading }
        val route = if (target.needsSignIn && session !is AuthState.SignedIn) LoginRoute(next = link.location) else target.route
        navController.navigate(route) { launchSingleTop = true }
        onHandled()
    }
}

/** Where to go after logging in: the `next` page when it is one of ours, otherwise the dashboard. */
internal fun nextRoute(next: String?): Any {
    val safe = next?.takeIf(DeepLinks::isSafeNext) ?: return DashboardRoute
    val route = DeepLinks.parseLocation(safe).route
    return if (route is NotFoundRoute || route is LoginRoute) DashboardRoute else route
}

/** The dashboard; administrators are sent to the admin menu instead, as the website does. */
private fun NavGraphBuilder.dashboardGraph(
    navController: NavHostController,
    authState: AuthState,
    showMessage: (String) -> Unit,
    goTopLevel: (Any) -> Unit,
) {
    composable<DashboardRoute> {
        SignedInOnly(authState, onSignedOut = { goTopLevel(LoginRoute()) }) { signedIn ->
            // The website sends administrators to /admin instead of the dashboard
            if (signedIn.isAdmin) {
                LaunchedEffect(Unit) { goTopLevel(AdminRoute) }
                return@SignedInOnly
            }
            DashboardScreen(
                signedIn,
                DashboardActions(
                    editProfile = { navController.navigate(ProfileEditRoute) },
                    account = { navController.navigate(AccountRoute) },
                    about = { navController.navigate(AboutRoute) },
                    contact = { navController.navigate(ContactRoute) },
                    publicProfile = { navController.navigate(WorkerDetailRoute(it)) },
                    job = { navController.navigate(JobDetailRoute(it)) },
                    jobs = { goTopLevel(JobsRoute()) },
                    workers = { goTopLevel(WorkersRoute()) },
                    tenders = { navController.navigate(TendersRoute) },
                    myTenders = { navController.navigate(MyTendersRoute) },
                    myApplications = { navController.navigate(MyApplicationsRoute) },
                    myJobs = { navController.navigate(MyJobsRoute) },
                    postJob = { navController.navigate(JobFormRoute()) },
                    applicants = { navController.navigate(ApplicantsRoute(it)) },
                    favourites = { navController.navigate(FavouritesRoute) },
                    verification = { navController.navigate(VerificationRoute) },
                    messages = { goTopLevel(MessagesRoute) },
                    message = showMessage,
                ),
            )
        }
    }
}

/**
 * Admin pages: shown only to is_admin() users. Anyone else is sent home (or to log in); row-level
 * security still decides on the server.
 */
@Composable
private fun AdminOnly(state: AuthState, goTopLevel: (Any) -> Unit, content: @Composable (AuthState.SignedIn) -> Unit) {
    when {
        state is AuthState.SignedIn && state.isAdmin -> content(state)
        state is AuthState.SignedIn -> LaunchedEffect(Unit) { goTopLevel(HomeRoute) }
        state == AuthState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> LaunchedEffect(Unit) { goTopLevel(LoginRoute()) }
    }
}

/** Phase 6: the admin menu and its pages (AdminApp.tsx). */
private fun NavGraphBuilder.adminGraph(
    navController: NavHostController,
    authState: AuthState,
    showMessage: (String) -> Unit,
    goTopLevel: (Any) -> Unit,
) {
    val worker: (String) -> Unit = { navController.navigate(WorkerDetailRoute(it)) }
    val job: (String) -> Unit = { navController.navigate(JobDetailRoute(it)) }
    val tender: (String) -> Unit = { navController.navigate(TenderDetailRoute(it)) }
    composable<AdminRoute> {
        AdminOnly(authState, goTopLevel) { signedIn ->
            AdminHomeScreen(signedIn.profile?.fullName.orEmpty(), onOpen = { navController.navigate(adminRoute(it)) })
        }
    }
    composable<AdminOverviewRoute> { AdminOnly(authState, goTopLevel) { AdminOverviewScreen() } }
    composable<AdminUsersRoute> { AdminOnly(authState, goTopLevel) { AdminUsersScreen(AdminUsersActions(worker, showMessage)) } }
    composable<AdminVerificationRoute> {
        AdminOnly(authState, goTopLevel) { AdminVerificationScreen(AdminVerificationActions(worker, showMessage)) }
    }
    composable<AdminJobsRoute> { AdminOnly(authState, goTopLevel) { AdminJobsScreen(AdminJobsActions(job, showMessage)) } }
    composable<AdminTendersRoute> { AdminOnly(authState, goTopLevel) { AdminTendersScreen(AdminTendersActions(tender, showMessage)) } }
    composable<AdminReportsRoute> {
        AdminOnly(authState, goTopLevel) { AdminReportsScreen(AdminReportsActions(worker, job, tender, showMessage)) }
    }
    composable<AdminReviewsRoute> { AdminOnly(authState, goTopLevel) { AdminReviewsScreen(worker, showMessage) } }
    composable<AdminNamedRoute> { AdminOnly(authState, goTopLevel) { AdminNamedScreen(showMessage) } }
    composable<AdminInboxRoute> { AdminOnly(authState, goTopLevel) { AdminInboxScreen(showMessage) } }
    composable<AdminSettingsRoute> { AdminOnly(authState, goTopLevel) { AdminSettingsScreen(showMessage) } }
}

private fun adminRoute(d: AdminDestination): Any = when (d) {
    AdminDestination.Overview -> AdminOverviewRoute
    AdminDestination.Users -> AdminUsersRoute
    AdminDestination.Verification -> AdminVerificationRoute
    AdminDestination.Jobs -> AdminJobsRoute
    AdminDestination.Tenders -> AdminTendersRoute
    AdminDestination.Reports -> AdminReportsRoute
    AdminDestination.Reviews -> AdminReviewsRoute
    is AdminDestination.Named -> AdminNamedRoute(d.table)
    AdminDestination.Inbox -> AdminInboxRoute
    AdminDestination.Settings -> AdminSettingsRoute
    AdminDestination.Account -> AccountRoute
}

/** Screens that need a session: waits while the session loads and leaves when signed out. */
@Composable
private fun SignedInOnly(state: AuthState, onSignedOut: () -> Unit, content: @Composable (AuthState.SignedIn) -> Unit) {
    when (state) {
        is AuthState.SignedIn -> content(state)
        AuthState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        AuthState.SignedOut -> LaunchedEffect(Unit) { onSignedOut() }
    }
}

@Composable
private fun LanguageMenu(current: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.Translate, contentDescription = stringResource(R.string.nav_language)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AppLanguage.entries.forEach { lang ->
                DropdownMenuItem(
                    text = { Text(lang.label) },
                    onClick = { open = false; onSelect(lang) },
                    trailingIcon = if (lang == current) { { Text("✓") } } else null,
                )
            }
        }
    }
}

@Composable
private fun ThemeMenu(current: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.DarkMode, contentDescription = stringResource(R.string.app_theme)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ThemeMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(stringResource(themeLabel(mode))) },
                    onClick = { open = false; onSelect(mode) },
                    trailingIcon = if (mode == current) { { Text("✓") } } else null,
                )
            }
        }
    }
}

/** Phase 3 screens: applications, job management, applicants, favourites and verification. */
private fun NavGraphBuilder.workGraph(
    navController: NavHostController,
    authState: AuthState,
    showMessage: (String) -> Unit,
    goTopLevel: (Any) -> Unit,
) {
    val toLogin = { goTopLevel(LoginRoute()) }
    composable<MyApplicationsRoute> {
        SignedInOnly(authState, toLogin) {
            MyApplicationsScreen(
                onJob = { navController.navigate(JobDetailRoute(it)) },
                onBrowse = { goTopLevel(JobsRoute()) },
                onChat = { navController.navigate(ChatRoute(it)) },
                onMessage = showMessage,
            )
        }
    }
    composable<MyJobsRoute> {
        SignedInOnly(authState, toLogin) {
            MyJobsScreen(
                MyJobsActions(
                    job = { navController.navigate(JobDetailRoute(it)) },
                    edit = { navController.navigate(JobFormRoute(it)) },
                    applicants = { navController.navigate(ApplicantsRoute(it)) },
                    post = { navController.navigate(JobFormRoute()) },
                    message = showMessage,
                ),
            )
        }
    }
    composable<JobFormRoute> {
        SignedInOnly(authState, toLogin) {
            JobFormScreen(
                JobFormActions(
                    saved = { id -> navController.navigate(JobDetailRoute(id)) { popUpTo<JobFormRoute> { inclusive = true } } },
                    cancel = { navController.popBackStack() },
                    message = showMessage,
                ),
            )
        }
    }
    composable<ApplicantsRoute> {
        SignedInOnly(authState, toLogin) {
            ApplicantsScreen(
                ApplicantsActions(
                    worker = { navController.navigate(WorkerDetailRoute(it)) },
                    findWorkers = { trade -> navController.navigate(WorkersRoute(trade = trade)) },
                    message = showMessage,
                    chat = { navController.navigate(ChatRoute(it)) },
                ),
            )
        }
    }
    composable<FavouritesRoute> {
        SignedInOnly(authState, toLogin) {
            FavouritesScreen(onWorker = { navController.navigate(WorkerDetailRoute(it)) }, onBrowse = { goTopLevel(WorkersRoute()) })
        }
    }
    composable<VerificationRoute> {
        SignedInOnly(authState, toLogin) { VerificationScreen(onMessage = showMessage) }
    }
}

@Composable
private fun BadgedIcon(icon: ImageVector, count: Long) {
    if (count > 0) {
        BadgedBox(badge = { Badge { Text(badgeText(count)) } }) { Icon(icon, contentDescription = null) }
    } else {
        Icon(icon, contentDescription = null)
    }
}

/** Bell with the unread count (NotificationBell.tsx); the app opens the full list instead of a dropdown. */
@Composable
private fun NotificationBell(count: Long, onClick: () -> Unit) {
    val label = stringResource(R.string.nav_notifications)
    val described = if (count > 0) "$label (${badgeText(count)})" else label
    IconButton(onClick = onClick) {
        if (count > 0) {
            BadgedBox(badge = { Badge { Text(badgeText(count)) } }) { Icon(Icons.Outlined.Notifications, contentDescription = described) }
        } else {
            Icon(Icons.Outlined.Notifications, contentDescription = described)
        }
    }
}

/** Phase 4: conversations, one chat, notifications. */
private fun NavGraphBuilder.messagingGraph(
    navController: NavHostController,
    authState: AuthState,
    showMessage: (String) -> Unit,
    goTopLevel: (Any) -> Unit,
) {
    val toLogin = { goTopLevel(LoginRoute()) }
    composable<MessagesRoute> {
        SignedInOnly(authState, toLogin) { ConversationsScreen(onChat = { navController.navigate(ChatRoute(it)) }) }
    }
    composable<ChatRoute> {
        SignedInOnly(authState, toLogin) { signedIn ->
            ChatScreen(
                signedIn,
                ChatActions(
                    back = { if (!navController.popBackStack()) goTopLevel(MessagesRoute) },
                    worker = { navController.navigate(WorkerDetailRoute(it)) },
                    job = { navController.navigate(JobDetailRoute(it)) },
                    message = showMessage,
                ),
            )
        }
    }
    composable<NotificationsRoute> {
        SignedInOnly(authState, toLogin) { signedIn ->
            NotificationsScreen(signedIn.profile?.role, onOpen = { target ->
                when (target) {
                    is NotificationTarget.Applicants -> navController.navigate(ApplicantsRoute(target.jobId))
                    NotificationTarget.MyApplications -> navController.navigate(MyApplicationsRoute)
                    is NotificationTarget.Chat -> navController.navigate(ChatRoute(target.conversationId))
                    NotificationTarget.ProfileEdit -> navController.navigate(ProfileEditRoute)
                    NotificationTarget.Dashboard -> goTopLevel(DashboardRoute)
                    NotificationTarget.Verification -> navController.navigate(VerificationRoute)
                    NotificationTarget.MyTenders -> navController.navigate(MyTendersRoute)
                    NotificationTarget.Notifications -> Unit
                }
            })
        }
    }
}

/** Phase 5: tender detail with quotes, posting, management by private link, my tenders. */
private fun NavGraphBuilder.tendersGraph(
    navController: NavHostController,
    authState: AuthState,
    showMessage: (String) -> Unit,
    goTopLevel: (Any) -> Unit,
    reportSent: String,
) {
    composable<TenderDetailRoute> { entry ->
        val tenderId = entry.toRoute<TenderDetailRoute>().id
        TenderDetailScreen(
            TenderDetailActions(
                backToList = { if (!navController.popBackStack()) goTopLevel(TendersRoute) },
                login = { navController.navigate(LoginRoute(next = "/tenders/$tenderId")) },
                signupWorker = { navController.navigate(SignupRoute()) },
                reported = { showMessage(reportSent) },
                manageMine = { navController.navigate(MyTendersRoute) },
                message = showMessage,
            ),
        )
    }
    composable<TenderNewRoute> {
        TenderNewScreen(
            TenderNewActions(
                manage = { token -> navController.navigate(TenderManageRoute(token)) { popUpTo<TenderNewRoute> { inclusive = true } } },
                backToList = { goTopLevel(TendersRoute) },
                terms = { navController.navigate(LegalRoute(privacy = false)) },
                message = showMessage,
            ),
        )
    }
    composable<TenderManageRoute> {
        TenderManageScreen(
            TenderManageActions(
                viewPublic = { navController.navigate(TenderDetailRoute(it)) },
                worker = { navController.navigate(WorkerDetailRoute(it)) },
                backToList = { goTopLevel(TendersRoute) },
                message = showMessage,
            ),
        )
    }
    composable<MyTendersRoute> {
        SignedInOnly(authState, { goTopLevel(LoginRoute()) }) {
            MyTendersScreen(
                MyTendersActions(
                    post = { navController.navigate(TenderNewRoute) },
                    manage = { navController.navigate(TenderManageRoute(it)) },
                    tender = { navController.navigate(TenderDetailRoute(it)) },
                    browse = { navController.navigate(TendersRoute) },
                ),
            )
        }
    }
}
