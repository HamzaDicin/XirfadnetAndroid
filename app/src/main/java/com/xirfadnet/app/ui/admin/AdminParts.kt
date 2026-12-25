package com.xirfadnet.app.ui.admin

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.TabItem
import com.xirfadnet.app.ui.components.UnderlineTabs
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.SiteColors
import com.xirfadnet.app.ui.theme.siteColors

/** Around a page of the admin area: it begins closer to its header than the other pages of the app. */
internal val AdminPadding = PaddingValues(top = 16.dp, bottom = 40.dp)

/** Makes a file of the whole list, and hands it over when it is there. */
@Composable
internal fun ExportButton(csv: CsvExport, onExport: () -> Unit, icon: ImageVector? = Lucide.Download) {
    val running by csv.running.collectAsStateWithLifecycle()
    XnButton(stringResource(R.string.admin_exportCsv), onExport, kind = ButtonKind.Outline, icon = icon, loading = running)
    ShareCsv(csv)
}

/** One of several buttons without words next to each other. */
@Composable
internal fun RowIcon(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = Color.Unspecified, enabled: Boolean = true) =
    XnIconButton(icon, label, onClick, tint = tint, iconSize = 16.dp, enabled = enabled, room = 40.dp)

/** An icon before a line of text. */
@Composable
internal fun IconLine(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Color.Unspecified, content: @Composable () -> Unit) {
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = if (tint == Color.Unspecified) LocalContentColor.current else tint)
        content()
    }
}

/** One thing of a list, in a box of its own; what nobody has looked at yet is [marked] with an orange edge. */
@Composable
internal fun RowCard(marked: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val place = Modifier.gutter().padding(bottom = 12.dp)
    XnCard(if (marked) place.startEdge(siteColors.accent, MaterialTheme.shapes.large) else place, padding = 16.dp, content = content)
}

/** A thick line along the side where a box begins, within its corners. */
private fun Modifier.startEdge(color: Color, shape: Shape): Modifier = clip(shape).drawWithContent {
    drawContent()
    val width = 3.dp.toPx()
    drawRect(color, Offset(if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width, 0f), Size(width, size.height))
}

/** The part of the frame of a table around one of its rows, so that the rows of a long list look like one table. */
internal fun Modifier.tablePart(first: Boolean, last: Boolean, colors: SiteColors): Modifier {
    val corner = 8.dp
    val top = if (first) corner else 0.dp
    val bottom = if (last) corner else 0.dp
    return clip(RoundedCornerShape(top, top, bottom, bottom)).background(colors.card).drawWithContent {
        drawContent()
        val width = 1.dp.toPx()
        val round = corner.toPx()
        // Where the table goes on, the frame reaches out of the row, and only its sides are seen
        val beyond = round * 2
        val start = if (first) width / 2 else -beyond
        val end = if (last) size.height - width / 2 else size.height + beyond
        drawRoundRect(colors.border, Offset(width / 2, start), Size(size.width - width, end - start), CornerRadius(round), Stroke(width))
    }
}

/** What somebody has written, on grey. */
@Composable
internal fun Quote(text: String) = Box(
    Modifier.padding(top = 8.dp).fillMaxWidth().background(siteColors.muted.copy(alpha = QUOTE_ALPHA), MaterialTheme.shapes.large).padding(12.dp),
) { UserText(text, MaterialTheme.typography.bodyMedium) }

private const val QUOTE_ALPHA = 0.6f

/** The buttons of a row, on as many lines as they need. */
@Composable
internal fun ButtonsRow(modifier: Modifier = Modifier, gap: Dp = 4.dp, content: @Composable FlowRowScope.() -> Unit) = FlowRow(
    modifier, Arrangement.spacedBy(gap), Arrangement.spacedBy(gap), Alignment.CenterVertically, content = content,
)

/** The website's small navy button for what is good news. */
@Composable
internal fun ApproveButton(onClick: () -> Unit, enabled: Boolean, @StringRes text: Int = R.string.admin_jobs_approve) =
    XnButton(stringResource(text), onClick, size = ButtonSize.Small, icon = Lucide.Check, enabled = enabled)

@Composable
internal fun SmallButton(text: String, onClick: () -> Unit, icon: ImageVector? = null, color: Color = Color.Unspecified, enabled: Boolean = true) =
    XnButton(text, onClick, kind = ButtonKind.Outline, size = ButtonSize.Small, icon = icon, contentColor = color, enabled = enabled)

/** Tabs that each show another part of a list. */
@Composable
internal fun <T> ListTabs(tabs: List<PickerOption<T>>, selected: T, onSelect: (T) -> Unit) = UnderlineTabs(
    tabs.map { TabItem(it.label) }, tabs.indexOfFirst { it.value == selected }, { onSelect(tabs[it].value) }, Modifier.padding(bottom = 16.dp),
)

/** Asks once more before something is deleted for good. */
@Composable
internal fun ConfirmDelete(title: String, text: String, onDelete: () -> Unit, onClose: () -> Unit) = ConfirmDialog(
    title, text, stringResource(R.string.common_delete),
    onConfirm = {
        onDelete()
        onClose()
    },
    onDismiss = onClose, destructive = true,
)

/** The name of somebody or something, which leads to its [page] if there is one. */
@Composable
internal fun NameLink(name: String, style: TextStyle, page: Any?, nav: Navigator, modifier: Modifier = Modifier) = UserText(
    name.ifBlank { stringResource(R.string.app_none) }, style,
    if (page == null) modifier else modifier.clickable(role = Role.Button) { nav.open(page) },
)

/** "24 users" under the title. The line has its place before the number is known: the page does not jump. */
@Composable
internal fun counted(total: Long?, @PluralsRes text: Int): String {
    val count = total?.toInt() ?: return NO_NUMBER
    return pluralStringResource(text, count, count)
}

/** A space that is not taken for an empty text. */
private const val NO_NUMBER = "\u00A0"
