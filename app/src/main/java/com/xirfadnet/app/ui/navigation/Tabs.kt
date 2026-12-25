package com.xirfadnet.app.ui.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.toRoute
import kotlin.reflect.KClass

/*
 * The home page is always at the bottom of the open pages. Above it is the page of a tab, and above that whatever was
 * opened from there. Leaving a tab keeps its own page as it is (the filters, the place in the list), but not the pages
 * opened from it: a tab always shows what its name says.
 *
 * The pages of the admin area lie above its overview, one at a time. They are left as they are, too.
 */

private val TAB_PAGES: Set<KClass<*>> = Tab.entries.mapTo(mutableSetOf()) { it.route::class }
private val LOGIN_PAGES = listOf(LoginRoute::class, SignupRoute::class, ForgotPasswordRoute::class, ResetPasswordRoute::class)
private val ACCOUNT_TABS = listOf(MessagesRoute::class, DashboardRoute::class, AdminRoute::class)
private val ADMIN_PAGES: Set<KClass<*>> = AdminPage.entries.mapTo(mutableSetOf<KClass<*>>()) { it.route::class } - AdminRoute::class

private fun NavBackStackEntry?.isOneOf(pages: Collection<KClass<*>>): Boolean = this != null && pages.any { destination.hasRoute(it) }

private val HOME = listOf(HomeRoute::class)

/** Opens the page of a tab or of the admin area as it was left, or a [fresh] one for a new search. */
internal fun NavController.openTab(route: Any, fresh: Boolean = false) {
    if (route::class in ADMIN_PAGES && currentBackStackEntry.shows(route)) return
    leaveAdminPage()
    if (route::class in ADMIN_PAGES) {
        openTab(AdminRoute)
        navigate(route) { restoreState = route !is AdminNamedRoute }
        return
    }
    if (!fresh && goBackTo(route::class)) return
    // Down to the page right above the home page
    while (previousBackStackEntry != null && !previousBackStackEntry.isOneOf(HOME)) popBackStack()
    val keep = currentBackStackEntry.isOneOf(TAB_PAGES) && !currentBackStackEntry.isOneOf(HOME)
    if (route is HomeRoute) {
        popBackStack<HomeRoute>(inclusive = false, saveState = keep)
        return
    }
    if (fresh) clearBackStack(route::class)
    navigate(route) {
        popUpTo<HomeRoute> { saveState = keep }
        launchSingleTop = true
        restoreState = !fresh
    }
}

/** Whether this is the page of [route], with the same things on it: trades and places are one page with other rows. */
internal fun NavBackStackEntry?.shows(route: Any): Boolean =
    this != null && destination.hasRoute(route::class) && toRoute<Any>(route::class) == route

/** Closes an open page of the admin area. It is kept for later, but what was changed on the trades must not come back on the places. */
private fun NavController.leaveAdminPage() {
    val page = ADMIN_PAGES.firstOrNull { currentBackStackEntry.isOneOf(listOf(it)) } ?: return
    popBackStack(page, inclusive = true, saveState = page != AdminNamedRoute::class)
}

/** Whether the page is open already, now with nothing above it. The home page is left to the caller. */
private fun NavController.goBackTo(page: KClass<*>): Boolean = when {
    currentBackStackEntry.isOneOf(listOf(page)) -> true
    page == HomeRoute::class -> false
    else -> popBackStack(page, inclusive = false)
}

/** Opens any page: a page of a tab or of the admin area as such, another one on top of the page that is open. */
internal fun NavController.show(route: Any) {
    if (route::class in TAB_PAGES || route::class in ADMIN_PAGES) {
        openTab(route, fresh = route is JobsRoute || route is WorkersRoute)
    } else {
        navigate(route) { launchSingleTop = true }
    }
}

/** After logging in: the login pages go away, and [next] opens unless it is the page the user came from. */
internal fun NavController.afterLogin(next: Any) {
    while (currentBackStackEntry.isOneOf(LOGIN_PAGES)) popBackStack()
    val here = currentBackStackEntry
    if (here.isOneOf(listOf(next::class)) && here?.toRoute<Any>(next::class) == next) return
    // Behind the pages of the account is the dashboard
    if (next is ProfileEditRoute) openTab(DashboardRoute)
    show(next)
}

/** After logging out: back to the home page, and nothing of the account is left behind. */
internal fun NavController.leaveAccount() {
    popBackStack<HomeRoute>(inclusive = false)
    (ACCOUNT_TABS + ADMIN_PAGES).forEach { clearBackStack(it) }
}
