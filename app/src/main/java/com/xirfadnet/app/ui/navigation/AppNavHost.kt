package com.xirfadnet.app.ui.navigation

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Translate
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.AppViewModel
import com.xirfadnet.app.ui.account.AccountScreen
import com.xirfadnet.app.ui.account.themeLabel
import com.xirfadnet.app.ui.auth.ForgotPasswordRoute as ForgotPasswordContent
import com.xirfadnet.app.ui.auth.LoginRoute as LoginContent
import com.xirfadnet.app.ui.auth.ResetPasswordRoute as ResetPasswordContent
import com.xirfadnet.app.ui.auth.SignupRoute as SignupContent
import com.xirfadnet.app.ui.components.XnLogo
import com.xirfadnet.app.ui.dashboard.DashboardScreen
import com.xirfadnet.app.ui.home.HomeScreen
import kotlinx.coroutines.launch
import kotlin.reflect.KClass

private data class BottomItem(val route: Any, val routeClass: KClass<*>, val label: Int, val icon: ImageVector)

/**
 * Bottom bar by role (approved plan). Items for Jobs, Workers, Tenders, Messages and Admin
 * join it in the phases that build those screens; the admin entry only ever shows when
 * is_admin() is true.
 */
private fun bottomItems(state: AuthState): List<BottomItem> = buildList {
    add(BottomItem(HomeRoute, HomeRoute::class, R.string.nav_home, Icons.Outlined.Home))
    if (state is AuthState.SignedIn) {
        add(BottomItem(DashboardRoute, DashboardRoute::class, R.string.nav_dashboard, Icons.Outlined.Dashboard))
    } else {
        add(BottomItem(LoginRoute, LoginRoute::class, R.string.nav_login, Icons.AutoMirrored.Outlined.Login))
    }
}

/** Opens a page of the website (legal pages and contact, until those screens exist in the app). */
private fun openSite(context: android.content.Context, siteUrl: String, path: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, "$siteUrl$path".toUri()))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavHost(
    appViewModel: AppViewModel,
    siteUrl: String,
    deepLink: Any?,
    onDeepLinkHandled: () -> Unit,
    navController: NavHostController = rememberNavController(),
) {
    val authState by appViewModel.authState.collectAsStateWithLifecycle()
    val theme by appViewModel.theme.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val passwordUpdated = stringResource(R.string.auth_passwordUpdated)
    val welcome = stringResource(R.string.auth_welcome)

    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            navController.navigate(deepLink)
            onDeepLinkHandled()
        }
    }

    fun goTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun afterSignIn(message: String?) {
        navController.navigate(DashboardRoute) {
            popUpTo(navController.graph.findStartDestination().id)
            launchSingleTop = true
        }
        if (message != null) scope.launch { snackbar.showSnackbar(message) }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { XnLogo(height = 36.dp) },
                actions = { LanguageMenu(appViewModel.language, appViewModel::setLanguage); ThemeMenu(theme, appViewModel::setTheme) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            NavigationBar {
                bottomItems(authState).forEach { item ->
                    NavigationBarItem(
                        selected = destination?.hierarchy?.any { it.hasRoute(item.routeClass) } == true,
                        onClick = { goTopLevel(item.route) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        NavHost(navController, startDestination = HomeRoute, modifier = Modifier.padding(padding)) {
            composable<HomeRoute> {
                HomeScreen(
                    signedIn = authState is AuthState.SignedIn,
                    onSignup = { employer -> navController.navigate(SignupRoute(employer)) },
                    onDashboard = { goTopLevel(DashboardRoute) },
                )
            }
            composable<LoginRoute> {
                LoginContent(
                    onSignedIn = { afterSignIn(null) },
                    onSignup = { navController.navigate(SignupRoute()) },
                    onForgot = { navController.navigate(ForgotPasswordRoute) },
                )
            }
            composable<SignupRoute> {
                SignupContent(
                    onSignedIn = { afterSignIn(welcome) },
                    onLogin = { navController.navigate(LoginRoute) { popUpTo<SignupRoute> { inclusive = true } } },
                    onOpenTerms = { openSite(context, siteUrl, "/terms") },
                    onOpenPrivacy = { openSite(context, siteUrl, "/privacy") },
                )
            }
            composable<ForgotPasswordRoute> {
                ForgotPasswordContent(
                    onBack = { navController.popBackStack() },
                    onContact = { openSite(context, siteUrl, "/contact") },
                )
            }
            composable<ResetPasswordRoute> {
                ResetPasswordContent(
                    onDone = { afterSignIn(passwordUpdated) },
                    onRequestNewLink = { navController.navigate(ForgotPasswordRoute) { popUpTo<ResetPasswordRoute> { inclusive = true } } },
                )
            }
            composable<DashboardRoute> {
                SignedInOnly(authState, onSignedOut = { goTopLevel(LoginRoute) }) { signedIn ->
                    DashboardScreen(signedIn, onAccount = { navController.navigate(AccountRoute) })
                }
            }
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
                    )
                }
            }
        }
    }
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
