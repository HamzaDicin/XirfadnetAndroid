package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.ui.components.lift
import com.xirfadnet.app.ui.theme.siteColors
import kotlinx.coroutines.launch

/** What is around the pages: the header, the bar at the bottom and the short messages above it. */
@Composable
internal fun AppFrame(messages: SnackbarHostState, header: @Composable () -> Unit, bottomBar: @Composable () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = header,
        bottomBar = bottomBar,
        containerColor = siteColors.background,
        contentColor = siteColors.foreground,
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
    ) { padding ->
        // The window does not become smaller for the keyboard (edge to edge), so every page makes room for it here
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding()) {
            content()
            SnackbarHost(messages, Modifier.align(Alignment.BottomCenter)) { Message(it.visuals.message) }
        }
    }
}

@Composable
private fun Message(text: String) {
    val shape = MaterialTheme.shapes.large
    Surface(
        Modifier.padding(16.dp).widthIn(max = 480.dp).lift(shape),
        shape = shape, color = siteColors.popover, contentColor = siteColors.foreground, border = BorderStroke(1.dp, siteColors.border),
    ) { Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) }
}

/** Shows a message at once, in the place of the one that is still there. */
@Composable
internal fun rememberSay(messages: SnackbarHostState): (String) -> Unit {
    val scope = rememberCoroutineScope()
    return remember(messages, scope) {
        { text ->
            messages.currentSnackbarData?.dismiss()
            scope.launch { messages.showSnackbar(text) }
        }
    }
}
