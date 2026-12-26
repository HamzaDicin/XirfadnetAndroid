package com.xirfadnet.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import kotlinx.coroutines.launch

private const val SCRIM_ALPHA = 0.5f

/**
 * ConfirmDialog of the website, asked before an action that cannot be undone: title, text,
 * the (possibly red) confirm button on top and Cancel under it. While [busy] it stays open.
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    busy: Boolean = false,
    confirmTag: String? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    StopTyping()
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            Modifier.padding(16.dp).widthIn(max = 448.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = siteColors.card,
            border = BorderStroke(1.dp, siteColors.border),
            shadowElevation = 8.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                if (text.isNotBlank()) {
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, modifier = Modifier.padding(top = 8.dp))
                }
                extra?.let { Box(Modifier.padding(top = 16.dp)) { it() } }
                DialogButtons(
                    confirmLabel, onConfirm, onDismiss, Modifier.padding(top = 24.dp),
                    kind = if (destructive) ButtonKind.Danger else ButtonKind.Primary, busy = busy, confirmTag = confirmTag,
                )
            }
        }
    }
}

/** The two buttons under a dialog, full width, the main one on top. */
@Composable
fun DialogButtons(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    busy: Boolean = false,
    enabled: Boolean = true,
    confirmTag: String? = null,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val tag = if (confirmTag == null) Modifier else Modifier.testTag(confirmTag)
        XnButton(confirmLabel, onConfirm, tag.fillMaxWidth(), kind = kind, loading = busy, enabled = enabled)
        XnButton(stringResource(R.string.common_cancel), onCancel, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, enabled = !busy)
    }
}

/**
 * A form in a sheet from the bottom of the screen (the website's dialogs on phones): title,
 * description, content that scrolls above the keyboard, and [footer] (usually [DialogButtons]).
 * [content] and [footer] get a `close` that slides the sheet away before [onDismiss].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XnSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    busy: Boolean = false,
    footer: (@Composable (close: () -> Unit) -> Unit)? = null,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val locked by rememberUpdatedState(busy)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || !locked })
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val close: () -> Unit = { if (!locked) scope.launch { state.hide() }.invokeOnCompletion { dismiss() } }
    StopTyping()
    ModalBottomSheet(
        onDismissRequest = { dismiss() },
        sheetState = state,
        shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
        containerColor = siteColors.card,
        contentColor = siteColors.foreground,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = SCRIM_ALPHA),
        dragHandle = null,
        contentWindowInsets = { WindowInsets.safeDrawing },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !busy),
    ) {
        Box(Modifier.verticalScroll(rememberScrollState()).stopTypingOnTap()) {
            Column(modifier.fillMaxWidth().padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(end = 40.dp).semantics { heading() })
                if (!description.isNullOrBlank()) {
                    Text(description, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, modifier = Modifier.padding(top = 6.dp))
                }
                Column(Modifier.padding(top = 16.dp)) { content(close) }
                footer?.let { Box(Modifier.padding(top = 20.dp)) { it(close) } }
            }
            // Goes up with the content, as on the website: above it, it would take the taps meant for a field
            XnIconButton(
                Lucide.Close, stringResource(R.string.common_close), close,
                Modifier.align(Alignment.TopEnd).offset(x = (-8).dp).padding(top = 8.dp), tint = siteColors.mutedText, iconSize = 16.dp, enabled = !busy,
            )
        }
    }
}
