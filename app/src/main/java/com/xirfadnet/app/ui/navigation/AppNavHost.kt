package com.xirfadnet.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.AppViewModel
import com.xirfadnet.app.ui.account.AccountLinks
import com.xirfadnet.app.ui.account.AccountScreen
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
import com.xirfadnet.app.ui.auth.ForgotPasswordRoute as ForgotPasswordContent
import com.xirfadnet.app.ui.auth.LoginRoute as LoginContent
import com.xirfadnet.app.ui.auth.ResetPasswordRoute as ResetPasswordContent
import com.xirfadnet.app.ui.auth.SignupRoute as SignupContent
import com.xirfadnet.app.ui.components.AnnouncementBanner
import com.xirfadnet.app.ui.components.OfflineBanner
import com.xirfadnet.app.ui.components.RowSkeletons
import com.xirfadnet.app.ui.components.SuspendedBanner
import com.xirfadnet.app.ui.dashboard.DashboardActions
import com.xirfadnet.app.ui.dashboard.DashboardScreen
import com.xirfadnet.app.ui.home.HomeScreen
import com.xirfadnet.app.ui.info.AboutScreen
import com.xirfadnet.app.ui.info.ContactScreen
import com.xirfadnet.app.ui.info.LegalScreen
import com.xirfadnet.app.ui.info.NotFoundScreen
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
import com.xirfadnet.app.ui.theme.siteColors
import com.xirfadnet.app.ui.verification.VerificationScreen
import com.xirfadnet.app.ui.work.ApplicantsActions
import com.xirfadnet.app.ui.work.ApplicantsScreen
import com.xirfadnet.app.ui.work.FavouritesScreen
import com.xirfadnet.app.ui.work.JobFormActions
import com.xirfadnet.app.ui.work.JobFormScreen
import com.xirfadnet.app.ui.work.MyApplicationsScreen
import com.xirfadnet.app.ui.work.MyJobsActions
import com.xirfadnet.app.ui.work.MyJobsScreen
import com.xirfadnet.app.ui.workers.WorkerDetailScreen
import com.xirfadnet.app.ui.workers.WorkersScreen
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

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

    LifecycleResumeEffect(appViewModel) {
        appViewModel.foreground(true)
        onPauseOrDispose { appViewModel.foreground(false) }
    }
    AccountEffect(appViewModel.authState, navController, byItself = { !leaving }) { leaving = false }
    DeepLinkEffect(deepLink, appViewModel.authState, navController, onDeepLinkHandled)

    AppFrame(messages, header = { Top(appViewModel, pages.around, signOut) }, bottomBar = { Bottom(appViewModel, navController, pages.around) }) {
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

/** Short: opening a page should feel immediate. */
private const val FADE_MS = 120

@Composable
private fun Top(app: AppViewModel, nav: Navigator, onSignOut: () -> Unit) {
    val auth by app.authState.collectAsStateWithLifecycle()
    val unread by app.unread.collectAsStateWithLifecycle()
    val online by app.online.collectAsStateWithLifecycle()
    val settings by app.settings.collectAsStateWithLifecycle()
    val dismissed by app.announcementDismissed.collectAsStateWithLifecycle()
    Column(Modifier.background(siteColors.background).statusBarsPadding()) {
        val announcement = settings?.announcement(app.language).orEmpty()
        if (announcement.isNotBlank() && !dismissed) AnnouncementBanner(announcement, app::dismissAnnouncement)
        SiteHeader(auth, unread.notifications, app.language, app::setLanguage, app::setTheme, onSignOut, nav)
        if (auth.user?.profile?.isSuspended == true) SuspendedBanner()
        if (!online) OfflineBanner()
    }
}

@Composable
private fun Bottom(app: AppViewModel, navController: NavController, nav: Navigator) {
    val auth by app.authState.collectAsStateWithLifecycle()
    val unread by app.unread.collectAsStateWithLifecycle()
    val entry by navController.currentBackStackEntryAsState()
    // A conversation needs the room for the messages and the keyboard
    if (entry?.destination?.hasRoute(ChatRoute::class) == true) return
    BottomBar(tabs(auth), tabOf(entry?.destination), unread.messages > 0) { nav.openTab(it.route) }
}

/** What the pages are built with. The same object as long as the app is open: the pages are only described once. */
private class Pages(
    private val nav: NavHostController,
    val app: AppViewModel,
    val say: (String) -> Unit,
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

/** A page of the user's account: a visitor is asked to log in. */
private inline fun <reified R : Any> NavGraphBuilder.accountPage(
    pages: Pages,
    crossinline content: @Composable (Navigator, AuthState.SignedIn) -> Unit,
) = page<R>(pages) { nav, _ ->
    val auth by pages.app.authState.collectAsStateWithLifecycle()
    when (val user = auth.user) {
        null -> {
            RowSkeletons()
            if (auth == AuthState.SignedOut) LaunchedEffect(Unit) { nav.replace(LoginRoute()) }
        }
        else -> content(nav, user)
    }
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
    page<AboutRoute>(pages) { nav, _ ->
        AboutScreen(
            onSignup = { nav.open(SignupRoute()) },
            onContact = { nav.open(ContactRoute) },
            onTerms = { nav.open(LegalRoute(privacy = false)) },
            onPrivacy = { nav.open(LegalRoute(privacy = true)) },
        )
    }
    page<ContactRoute>(pages) { _, _ -> ContactScreen() }
    page<LegalRoute>(pages) { _, entry -> LegalScreen(entry.toRoute<LegalRoute>().privacy) }
    page<NotFoundRoute>(pages) { nav, _ -> NotFoundScreen(onHome = { nav.openTab(HomeRoute) }) }
}

private fun NavGraphBuilder.tenderPages(pages: Pages) {
    page<TendersRoute>(pages) { nav, _ -> TendersScreen(nav) }
    page<TenderDetailRoute>(pages) { nav, entry ->
        val sent = stringResource(R.string.report_sent)
        TenderDetailScreen(
            TenderDetailActions(
                backToList = nav::back,
                login = { nav.open(LoginRoute(next = "/tenders/${entry.toRoute<TenderDetailRoute>().id}")) },
                signupWorker = { nav.open(SignupRoute()) },
                reported = { nav.say(sent) },
                manageMine = { nav.open(MyTendersRoute) },
                message = nav::say,
            ),
        )
    }
    page<TenderNewRoute>(pages) { nav, _ ->
        TenderNewScreen(
            TenderNewActions(
                manage = { token -> nav.replace(TenderManageRoute(token)) },
                backToList = { nav.openTab(TendersRoute) },
                terms = { nav.open(LegalRoute(privacy = false)) },
                message = nav::say,
            ),
        )
    }
    page<TenderManageRoute>(pages) { nav, _ ->
        TenderManageScreen(
            TenderManageActions(
                viewPublic = { nav.open(TenderDetailRoute(it)) },
                worker = { nav.open(WorkerDetailRoute(it)) },
                backToList = { nav.openTab(TendersRoute) },
                message = nav::say,
            ),
        )
    }
    accountPage<MyTendersRoute>(pages) { nav, _ ->
        MyTendersScreen(
            MyTendersActions(
                post = { nav.open(TenderNewRoute) },
                manage = { nav.open(TenderManageRoute(it)) },
                tender = { nav.open(TenderDetailRoute(it)) },
                browse = { nav.openTab(TendersRoute) },
            ),
        )
    }
}

private fun NavGraphBuilder.loginPages(pages: Pages) {
    page<LoginRoute>(pages) { nav, entry ->
        LoginContent(
            onSignedIn = { pages.signedIn(nextRoute(entry.toRoute<LoginRoute>().next)) },
            onSignup = { nav.open(SignupRoute()) },
            onForgot = { nav.open(ForgotPasswordRoute) },
        )
    }
    page<SignupRoute>(pages) { nav, _ ->
        val welcome = stringResource(R.string.auth_welcome)
        SignupContent(
            onSignedIn = {
                pages.signedIn(ProfileEditRoute)
                pages.say(welcome)
            },
            onLogin = pages::login,
            onOpenTerms = { nav.open(LegalRoute(privacy = false)) },
            onOpenPrivacy = { nav.open(LegalRoute(privacy = true)) },
        )
    }
    page<ForgotPasswordRoute>(pages) { nav, _ -> ForgotPasswordContent(onBack = nav::back, onContact = { nav.open(ContactRoute) }) }
    page<ResetPasswordRoute>(pages) { nav, _ ->
        val updated = stringResource(R.string.auth_passwordUpdated)
        ResetPasswordContent(
            onDone = {
                pages.signedIn(DashboardRoute)
                pages.say(updated)
            },
            onRequestNewLink = { nav.replace(ForgotPasswordRoute) },
        )
    }
}

private fun NavGraphBuilder.dashboardPages(pages: Pages) {
    accountPage<DashboardRoute>(pages) { nav, user ->
        // Administrators have their own pages instead, as on the website
        if (user.isAdmin) {
            LaunchedEffect(Unit) { nav.openTab(AdminRoute) }
        } else {
            DashboardScreen(
                user,
                DashboardActions(
                    editProfile = { nav.open(ProfileEditRoute) },
                    account = { nav.open(AccountRoute) },
                    about = { nav.open(AboutRoute) },
                    contact = { nav.open(ContactRoute) },
                    publicProfile = { nav.open(WorkerDetailRoute(it)) },
                    job = { nav.open(JobDetailRoute(it)) },
                    jobs = { nav.openTab(JobsRoute()) },
                    workers = { nav.openTab(WorkersRoute()) },
                    tenders = { nav.openTab(TendersRoute) },
                    myTenders = { nav.open(MyTendersRoute) },
                    myApplications = { nav.open(MyApplicationsRoute) },
                    myJobs = { nav.open(MyJobsRoute) },
                    postJob = { nav.open(JobFormRoute()) },
                    applicants = { nav.open(ApplicantsRoute(it)) },
                    favourites = { nav.open(FavouritesRoute) },
                    verification = { nav.open(VerificationRoute) },
                    messages = { nav.openTab(MessagesRoute) },
                    message = nav::say,
                ),
            )
        }
    }
    accountPage<ProfileEditRoute>(pages) { nav, _ ->
        ProfileEditScreen(
            ProfileEditActions(
                viewPublic = { nav.open(WorkerDetailRoute(it)) },
                verification = { nav.open(VerificationRoute) },
                message = nav::say,
            ),
        )
    }
    accountPage<AccountRoute>(pages) { nav, user ->
        val theme by pages.app.theme.collectAsStateWithLifecycle()
        val updated = stringResource(R.string.auth_passwordUpdated)
        AccountScreen(
            state = user,
            language = pages.app.language,
            theme = theme,
            onLanguage = pages.app::setLanguage,
            onTheme = pages.app::setTheme,
            onPasswordSaved = { nav.say(updated) },
            onSignOut = pages.signOut,
            links = AccountLinks(
                about = { nav.open(AboutRoute) },
                contact = { nav.open(ContactRoute) },
                terms = { nav.open(LegalRoute(privacy = false)) },
                privacy = { nav.open(LegalRoute(privacy = true)) },
            ),
            onMessage = nav::say,
        )
    }
    accountPage<MyApplicationsRoute>(pages) { nav, _ ->
        MyApplicationsScreen(
            onJob = { nav.open(JobDetailRoute(it)) },
            onBrowse = { nav.openTab(JobsRoute()) },
            onChat = { nav.open(ChatRoute(it)) },
            onMessage = nav::say,
        )
    }
    accountPage<MyJobsRoute>(pages) { nav, _ ->
        MyJobsScreen(
            MyJobsActions(
                job = { nav.open(JobDetailRoute(it)) },
                edit = { nav.open(JobFormRoute(it)) },
                applicants = { nav.open(ApplicantsRoute(it)) },
                post = { nav.open(JobFormRoute()) },
                message = nav::say,
            ),
        )
    }
    accountPage<JobFormRoute>(pages) { nav, _ ->
        JobFormScreen(JobFormActions(saved = { nav.replace(JobDetailRoute(it)) }, cancel = nav::back, message = nav::say))
    }
    accountPage<ApplicantsRoute>(pages) { nav, _ ->
        ApplicantsScreen(
            ApplicantsActions(
                worker = { nav.open(WorkerDetailRoute(it)) },
                findWorkers = { nav.open(WorkersRoute(trade = it)) },
                message = nav::say,
                chat = { nav.open(ChatRoute(it)) },
            ),
        )
    }
    accountPage<FavouritesRoute>(pages) { nav, _ ->
        FavouritesScreen(onWorker = { nav.open(WorkerDetailRoute(it)) }, onBrowse = { nav.openTab(WorkersRoute()) })
    }
    accountPage<VerificationRoute>(pages) { nav, _ -> VerificationScreen(onMessage = nav::say) }
}

private fun NavGraphBuilder.messagePages(pages: Pages) {
    accountPage<MessagesRoute>(pages) { nav, _ -> ConversationsScreen(onChat = { nav.open(ChatRoute(it)) }) }
    accountPage<ChatRoute>(pages) { nav, user ->
        ChatScreen(
            user,
            ChatActions(
                back = nav::back,
                worker = { nav.open(WorkerDetailRoute(it)) },
                job = { nav.open(JobDetailRoute(it)) },
                message = nav::say,
            ),
        )
    }
    accountPage<NotificationsRoute>(pages) { nav, user ->
        NotificationsScreen(user.profile?.role, onOpen = { target ->
            when (target) {
                is NotificationTarget.Applicants -> nav.open(ApplicantsRoute(target.jobId))
                NotificationTarget.MyApplications -> nav.open(MyApplicationsRoute)
                is NotificationTarget.Chat -> nav.open(ChatRoute(target.conversationId))
                NotificationTarget.ProfileEdit -> nav.open(ProfileEditRoute)
                NotificationTarget.Dashboard -> nav.openTab(DashboardRoute)
                NotificationTarget.Verification -> nav.open(VerificationRoute)
                NotificationTarget.MyTenders -> nav.open(MyTendersRoute)
                NotificationTarget.Notifications -> Unit
            }
        })
    }
}

private fun NavGraphBuilder.adminPages(pages: Pages) {
    adminPage<AdminRoute>(pages) { nav, user -> AdminHomeScreen(user.profile?.fullName.orEmpty(), onOpen = { nav.open(adminRoute(it)) }) }
    adminPage<AdminOverviewRoute>(pages) { _, _ -> AdminOverviewScreen() }
    adminPage<AdminUsersRoute>(pages) { nav, _ -> AdminUsersScreen(AdminUsersActions({ nav.open(WorkerDetailRoute(it)) }, nav::say)) }
    adminPage<AdminVerificationRoute>(pages) { nav, _ ->
        AdminVerificationScreen(AdminVerificationActions({ nav.open(WorkerDetailRoute(it)) }, nav::say))
    }
    adminPage<AdminJobsRoute>(pages) { nav, _ -> AdminJobsScreen(AdminJobsActions({ nav.open(JobDetailRoute(it)) }, nav::say)) }
    adminPage<AdminTendersRoute>(pages) { nav, _ -> AdminTendersScreen(AdminTendersActions({ nav.open(TenderDetailRoute(it)) }, nav::say)) }
    adminPage<AdminReportsRoute>(pages) { nav, _ ->
        AdminReportsScreen(
            AdminReportsActions({ nav.open(WorkerDetailRoute(it)) }, { nav.open(JobDetailRoute(it)) }, { nav.open(TenderDetailRoute(it)) }, nav::say),
        )
    }
    adminPage<AdminReviewsRoute>(pages) { nav, _ -> AdminReviewsScreen({ nav.open(WorkerDetailRoute(it)) }, nav::say) }
    adminPage<AdminNamedRoute>(pages) { nav, _ -> AdminNamedScreen(nav::say) }
    adminPage<AdminInboxRoute>(pages) { nav, _ -> AdminInboxScreen(nav::say) }
    adminPage<AdminSettingsRoute>(pages) { nav, _ -> AdminSettingsScreen(nav::say) }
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
