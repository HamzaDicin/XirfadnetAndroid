package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.ToastColors
import com.xirfadnet.app.ui.theme.siteColors
import com.xirfadnet.app.ui.theme.toast
import kotlinx.coroutines.launch

private const val SHADOW = 0.1f

/** What the website's messages have as well: a mark for [done] or refused, a cross to put them away, and four seconds. */
private class ToastVisuals(override val message: String, val done: Boolean) : SnackbarVisuals {
    override val actionLabel: String? = null
    override val withDismissAction = true
    override val duration = SnackbarDuration.Short
}

/** Shows a message at once, in the place of the one that is still there. */
@Composable
internal fun rememberSay(messages: SnackbarHostState): (message: String, done: Boolean) -> Unit {
    val scope = rememberCoroutineScope()
    return remember(messages, scope) {
        { message, done ->
            messages.currentSnackbarData?.dismiss()
            scope.launch { messages.showSnackbar(ToastVisuals(message, done)) }
        }
    }
}

/** The place of the short messages: over the header, where they cover neither the page nor its buttons. */
@Composable
internal fun ToastHost(messages: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(messages, modifier.safeDrawingPadding().padding(16.dp)) {
        ToastCard(it.visuals.message, siteColors.toast((it.visuals as ToastVisuals).done), (it.visuals as ToastVisuals).done, it::dismiss)
    }
}

@Composable
private fun ToastCard(message: String, colors: ToastColors, done: Boolean, onClose: () -> Unit) {
    val shape = MaterialTheme.shapes.large
    Box(Modifier.widthIn(max = 480.dp)) {
        Surface(
            Modifier.fillMaxWidth().dropShadow(shape, Shadow(12.dp, Color.Black, offset = DpOffset(0.dp, 4.dp), alpha = SHADOW)),
            shape = shape, color = colors.paper, contentColor = colors.ink, border = BorderStroke(1.dp, colors.border),
        ) {
            Row(
                Modifier.padding(start = 14.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Mark(done, colors)
                Text(message, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            }
        }
        Box(
            Modifier.align(Alignment.TopStart).offset((-7).dp, (-7).dp).size(20.dp).clip(CircleShape).background(colors.paper)
                .border(1.dp, colors.border, CircleShape).clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Close, stringResource(R.string.common_close), Modifier.size(12.dp), tint = colors.ink) }
    }
}

/** A tick or an exclamation mark cut out of a disc. */
@Composable
private fun Mark(done: Boolean, colors: ToastColors) {
    Box(Modifier.size(16.dp).background(colors.ink, CircleShape), contentAlignment = Alignment.Center) {
        Icon(if (done) Lucide.Check else Lucide.Exclamation, contentDescription = null, Modifier.size(12.dp), tint = colors.paper)
    }
}
