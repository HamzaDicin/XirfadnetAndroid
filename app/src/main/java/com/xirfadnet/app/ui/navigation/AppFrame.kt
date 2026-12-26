package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xirfadnet.app.ui.components.stopTypingOnTap
import com.xirfadnet.app.ui.components.typingInAStrip
import com.xirfadnet.app.ui.theme.siteColors

/** What is around the pages: the header, the bar at the bottom and the short messages over the header. */
@Composable
internal fun AppFrame(messages: SnackbarHostState, header: @Composable () -> Unit, bottomBar: @Composable () -> Unit, content: @Composable () -> Unit) {
    Box {
        Scaffold(
            topBar = { if (!typingInAStrip()) header() },
            bottomBar = bottomBar,
            containerColor = siteColors.background,
            contentColor = siteColors.foreground,
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        ) { padding ->
            // The window does not become smaller for the keyboard (edge to edge), so every page makes room for it here
            Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().stopTypingOnTap()) { content() }
        }
        ToastHost(messages, Modifier.align(Alignment.TopCenter))
    }
}
