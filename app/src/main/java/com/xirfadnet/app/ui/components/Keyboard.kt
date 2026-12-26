package com.xirfadnet.app.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

private val Strip = 240.dp

/**
 * Whether the keyboard leaves only a strip of the screen, as on a phone that lies on its side. The bars around a page
 * then make room for the field that is typed in, which would otherwise not be seen.
 */
@Composable
fun typingInAStrip(): Boolean {
    val keyboard = WindowInsets.ime
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    val strip by remember(keyboard, window, density) {
        derivedStateOf {
            val height = keyboard.getBottom(density)
            height > 0 && window.containerSize.height - height < with(density) { Strip.roundToPx() }
        }
    }
    return strip
}

/**
 * Belongs to whatever opens over a page: typing there is over, as in a browser. Otherwise the keyboard comes back, and
 * covers half of the page, as soon as what was opened is closed.
 */
@Composable
internal fun StopTyping() {
    val stop = rememberStopTyping()
    LaunchedEffect(Unit) { stop() }
}

/** Ends the typing on this page. With real keys the focus stays where they brought it. */
@Composable
internal fun rememberStopTyping(): () -> Unit {
    val focus = LocalFocusManager.current
    val input = LocalInputModeManager.current
    return { if (input.inputMode == InputMode.Touch) focus.clearFocus() }
}

/** A tap on an empty place ends the typing, as in a browser. Fields, buttons and links keep their taps to themselves. */
@Composable
internal fun Modifier.stopTypingOnTap(): Modifier {
    val stop by rememberUpdatedState(rememberStopTyping())
    return pointerInput(Unit) { detectTapGestures { stop() } }
}
