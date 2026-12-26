package com.xirfadnet.app.testing

import com.xirfadnet.app.ui.navigation.Navigator

/** For pages whose links are not part of the test. */
object NoNavigator : Navigator {
    override fun open(route: Any) = Unit
    override fun replace(route: Any) = Unit
    override fun openTab(route: Any, fresh: Boolean) = Unit
    override fun back() = Unit
    override fun say(message: String, done: Boolean) = Unit
}
