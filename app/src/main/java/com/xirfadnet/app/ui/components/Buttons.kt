package com.xirfadnet.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.ui.theme.siteColors

/** Looks of the website's button. [Accent] (orange) is for the one main action of a page only. */
enum class ButtonKind { Primary, Accent, Outline, Secondary, Ghost, Danger, Link }

enum class ButtonSize(internal val height: Dp, internal val padding: Dp) { Small(36.dp, 12.dp), Normal(44.dp, 20.dp), Large(48.dp, 24.dp) }

private const val DISABLED_ALPHA = 0.5f

@Composable
private fun buttonColors(kind: ButtonKind): Pair<Color, Color> {
    val c = siteColors
    return when (kind) {
        ButtonKind.Primary -> c.primary to c.onPrimary
        ButtonKind.Accent -> c.accent to c.onAccent
        ButtonKind.Outline -> c.card to c.foreground
        ButtonKind.Secondary -> c.secondary to c.onSecondary
        ButtonKind.Ghost -> Color.Transparent to c.foreground
        ButtonKind.Danger -> c.danger to c.onDanger
        ButtonKind.Link -> Color.Transparent to c.primary
    }
}

/**
 * The website's button: 6 dp corners, semibold text, an optional icon, and a spinner (and no more taps) while [loading].
 * It takes the room of its [size]; a finger may miss a small one by a little all the same. A tap also ends the typing on
 * the page, as in a browser: what comes of it could otherwise be behind the keyboard.
 */
@Composable
fun XnButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    size: ButtonSize = ButtonSize.Normal,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    val (container, defaultContent) = buttonColors(kind)
    val active = enabled && !loading
    val stopTyping = rememberStopTyping()
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides size.height) {
        Surface(
            onClick = {
                stopTyping()
                onClick()
            },
            enabled = active,
            modifier = modifier.alpha(if (active) 1f else DISABLED_ALPHA).semantics { role = Role.Button },
            shape = MaterialTheme.shapes.medium,
            color = container,
            contentColor = if (contentColor == Color.Unspecified) defaultContent else contentColor,
            border = if (kind == ButtonKind.Outline) BorderStroke(1.dp, siteColors.input) else null,
        ) {
            Row(
                Modifier.defaultMinSize(minHeight = size.height).padding(horizontal = if (kind == ButtonKind.Link) 0.dp else size.padding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val iconSize = if (size == ButtonSize.Large) 18.dp else 16.dp
                when {
                    loading -> Spinner(iconSize)
                    icon != null -> Icon(
                        icon,
                        contentDescription = null,
                        tint = if (iconTint == Color.Unspecified) LocalContentColor.current else iconTint,
                        modifier = Modifier.size(iconSize),
                    )
                }
                Text(text, style = size.textStyle(), textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                if (trailingIcon != null) Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(iconSize))
            }
        }
    }
}

@Composable
private fun ButtonSize.textStyle(): TextStyle = with(MaterialTheme.typography) {
    when (this@textStyle) {
        ButtonSize.Small -> labelLarge.copy(fontSize = bodySmall.fontSize)
        ButtonSize.Normal -> labelLarge
        ButtonSize.Large -> titleSmall
    }
}

/** A small ring in the colour of the text around it. */
@Composable
fun Spinner(size: Dp, modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier.size(size), color = LocalContentColor.current, strokeWidth = 2.dp)
}

/** Full-width submit button of a form. */
@Composable
fun LoadingButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    accent: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) = XnButton(
    text, onClick, modifier.fillMaxWidth(),
    kind = if (accent) ButtonKind.Accent else ButtonKind.Primary,
    size = ButtonSize.Large,
    icon = icon,
    loading = loading,
    enabled = enabled,
)

/** A square icon button; [label] is what screen readers say. A finger always has 48 dp, also when it takes less [room] than that. */
@Composable
fun XnIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Ghost,
    tint: Color = Color.Unspecified,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    loading: Boolean = false,
    size: Dp = 40.dp,
    room: Dp = 48.dp,
) {
    val (container, content) = buttonColors(kind)
    val active = enabled && !loading
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides room) {
        Surface(
            onClick = onClick,
            enabled = active,
            modifier = modifier.alpha(if (active) 1f else DISABLED_ALPHA).semantics {
                role = Role.Button
                contentDescription = label
            },
            shape = MaterialTheme.shapes.medium,
            color = container,
            contentColor = if (tint == Color.Unspecified) content else tint,
            border = if (kind == ButtonKind.Outline) BorderStroke(1.dp, siteColors.input) else null,
        ) {
            Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                if (loading) Spinner(iconSize) else Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
            }
        }
    }
}
