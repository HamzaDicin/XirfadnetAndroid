package com.xirfadnet.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

private const val OFF_ALPHA = 0.5f

/** Track and thumb of the switch, without its behaviour: the row around it takes the tap. */
@Composable
private fun SwitchMark(checked: Boolean) {
    val c = siteColors
    val x by animateFloatAsState(if (checked) 1f else -1f, label = "switch")
    Box(
        Modifier.size(width = 44.dp, height = 24.dp).background(if (checked) c.success else c.input, CircleShape).padding(2.dp),
        contentAlignment = BiasAlignment(x, 0f),
    ) { Box(Modifier.size(20.dp).background(Color.White, CircleShape)) }
}

/** The website's green switch. [label] is what screen readers say. */
@Composable
fun XnSwitch(checked: Boolean, onChange: (Boolean) -> Unit, label: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label }
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else OFF_ALPHA),
        contentAlignment = Alignment.Center,
    ) { SwitchMark(checked) }
}

/** A text (and a quieter line) with the switch at its end; the whole row can be tapped. */
@Composable
fun SwitchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    strong: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else OFF_ALPHA),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge)
            description?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText) }
        }
        SwitchMark(checked)
    }
}

/** The same in a box of its own, among the fields of a form. */
@Composable
fun SwitchBox(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, siteColors.border, shape)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(12.dp)
            .alpha(if (enabled) 1f else OFF_ALPHA),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val type = MaterialTheme.typography.bodyMedium
        Column(Modifier.weight(1f)) {
            Text(text, style = if (description == null) type else type.copy(fontWeight = FontWeight.Medium))
            description?.let { Text(it, style = type, color = siteColors.mutedText) }
        }
        SwitchMark(checked)
    }
}

/** A small box with a tick, before a sentence the user agrees to or a filter to switch on. */
@Composable
fun CheckRow(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    invalid: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val c = siteColors
    val shape = MaterialTheme.shapes.extraSmall
    Row(
        modifier
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .errorTarget(invalid)
            .heightIn(min = 48.dp)
            .wrapContentHeight() // in the middle when it is one line; the box stays at the first line of a longer sentence
            .alpha(if (enabled) 1f else OFF_ALPHA),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(20.dp)
                .background(if (checked) c.primary else c.card, shape)
                .border(1.dp, if (checked) c.primary else if (invalid) c.danger else c.input, shape),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Lucide.Check, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(14.dp)) }
        content()
    }
}

/** A few choices next to each other in a grey bar; the current one lies on a small card. */
@Composable
fun <T> Segments(options: List<PickerOption<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = siteColors
    val shape = MaterialTheme.shapes.medium
    val raised = Modifier.dropShadow(shape, Shadow(radius = 2.dp, color = Color.Black.copy(alpha = 0.05f), offset = DpOffset(0.dp, 1.dp)))
    Row(
        modifier.background(c.muted, MaterialTheme.shapes.large).padding(4.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val active = option.value == selected
            Text(
                option.label,
                Modifier
                    .then(if (active) raised else Modifier)
                    .clip(shape)
                    .background(if (active) c.card else Color.Transparent)
                    .selectable(active, role = Role.RadioButton, onClick = { onSelect(option.value) })
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodyMedium.let { if (active) it.copy(fontWeight = FontWeight.Medium) else it },
                color = if (active) c.foreground else c.mutedText,
            )
        }
    }
}

/** The dot of a choice in a group. */
@Composable
fun RadioMark(selected: Boolean, modifier: Modifier = Modifier) {
    val c = siteColors
    Box(
        modifier.size(16.dp).background(c.card, CircleShape).border(if (selected) 5.dp else 1.dp, if (selected) c.primary else c.input, CircleShape),
    )
}

/** A menu in the website's look: a bordered panel with a soft shadow. */
@Composable
fun XnMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = siteColors
    if (expanded) StopTyping()
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = modifier.widthIn(min = 192.dp),
        offset = DpOffset(0.dp, 6.dp),
        shape = MaterialTheme.shapes.large,
        containerColor = c.popover,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, c.border),
        content = content,
    )
}

/** One line of a [XnMenu]. Where one of several is chosen, [selected] says whether it is this one and adds a tick at the end. */
@Composable
fun XnMenuItem(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    selected: Boolean? = null,
    danger: Boolean = false,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    val c = siteColors
    Row(
        Modifier
            .fillMaxWidth()
            .let { if (selected == null) it.clickable(onClick = onClick) else it.selectable(selected, role = Role.RadioButton, onClick = onClick) }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = c.mutedText, modifier = Modifier.size(16.dp)) }
        Text(text, style = style, color = if (danger) c.danger else c.foreground, modifier = Modifier.weight(1f))
        if (selected == true) Icon(Lucide.Check, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
    }
}

/** Quiet heading inside a menu. */
@Composable
fun XnMenuLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = siteColors.mutedText, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

/** The line between two parts of a menu. */
@Composable
fun XnMenuLine() = Hairline(Modifier.padding(vertical = 6.dp))
