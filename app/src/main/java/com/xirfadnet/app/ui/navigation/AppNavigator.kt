package com.xirfadnet.app.ui.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController

/**
 * The [Navigator] of one [page], or of what is around the pages (the header and the bottom bar) when that is null.
 * As soon as another page is open, this one has no say any more: neither with a second tap on the same row, nor with
 * an answer that arrives after the user has left.
 */
internal class AppNavigator(
    private val nav: NavController,
    private val page: NavBackStackEntry?,
    private val show: (message: String, done: Boolean) -> Unit,
) : Navigator {
    private inline fun ifOpen(action: NavController.() -> Unit) {
        if (page == null || nav.currentBackStackEntry?.id == page.id) nav.action()
    }

    override fun open(route: Any) = ifOpen { navigate(route) { launchSingleTop = page == null } }

    override fun replace(route: Any) = ifOpen {
        popBackStack()
        navigate(route)
    }

    override fun openTab(route: Any, fresh: Boolean) = ifOpen { openTab(route, fresh) }

    override fun back() = ifOpen { popBackStack() }

    override fun say(message: String, done: Boolean) = show(message, done)
}
