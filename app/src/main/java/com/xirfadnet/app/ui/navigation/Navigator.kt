package com.xirfadnet.app.ui.navigation

import androidx.compose.runtime.Stable

/** What a page can do besides showing itself: open other pages (Routes.kt) and say something at the top of the screen. */
@Stable
interface Navigator {
    /** Opens a page on top of this one. */
    fun open(route: Any)

    /** Opens a page in the place of this one: "back" then skips this one. */
    fun replace(route: Any)

    /** Opens a page of the bottom bar as it was left, or a [fresh] one with the filters of [route]. */
    fun openTab(route: Any, fresh: Boolean = false)

    /** Leaves this page. */
    fun back()

    /** A short message about what was [done], or why it was not. */
    fun say(message: String, done: Boolean = true)
}
