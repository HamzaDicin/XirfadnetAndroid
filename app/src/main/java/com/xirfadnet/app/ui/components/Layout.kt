package com.xirfadnet.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** Space between the edge of the screen and the text, as the website's container. */
val PageGutter = 16.dp

/** Content padding of a scrolling page: rows bring their own [PageGutter], so a tap colours the full width. */
val PagePadding = PaddingValues(top = 32.dp, bottom = 40.dp)

fun Modifier.gutter(): Modifier = padding(horizontal = PageGutter)

@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = siteColors.border) = HorizontalDivider(modifier, thickness = 1.dp, color = color)

/** Title of a page with its description and main actions under it. */
@Composable
fun PageHeader(title: String, modifier: Modifier = Modifier, description: String? = null, actions: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(bottom = 28.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
        if (!description.isNullOrBlank()) {
            Text(description, style = MaterialTheme.typography.bodyLarge, color = siteColors.mutedText, modifier = Modifier.padding(top = 8.dp))
        }
        if (actions != null) {
            FlowRow(
                modifier = Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) { actions() }
        }
    }
}

/** Lets a button without an edge reach [by] past the [side] of its place, so that its text is in line with what is around it. */
fun Modifier.outdent(side: Alignment.Horizontal, by: Dp = 12.dp): Modifier = layout { measurable, constraints ->
    val more = by.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = more))
    layout((placeable.width - more).coerceAtLeast(0), placeable.height) { placeable.placeRelative(if (side == Alignment.Start) -more else 0, 0) }
}

/** The quiet "back" link above a detail page. */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier, text: String = stringResource(R.string.common_back)) {
    XnButton(
        text, onClick, modifier.outdent(Alignment.Start),
        kind = ButtonKind.Ghost, size = ButtonSize.Small, icon = Lucide.ArrowLeft, contentColor = siteColors.mutedText,
    )
}

/** Title of a section inside a page. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall) {
    Text(text, style = style, modifier = modifier.semantics { heading() })
}

/** Rows with a hairline above, between and below them: the website's list of jobs, workers and tenders. */
fun <T> LazyListScope.ruledItems(items: List<T>, key: (T) -> Any, row: @Composable LazyItemScope.(T) -> Unit) {
    itemsIndexed(items, key = { _, item -> key(item) }, contentType = { _, _ -> "row" }) { index, item ->
        Column(Modifier.animateItem()) {
            Hairline(Modifier.gutter())
            row(item)
            if (index == items.lastIndex) Hairline(Modifier.gutter())
        }
    }
}

/** The same ruled rows for a short list inside a page. */
@Composable
fun <T> RowList(items: List<T>, modifier: Modifier = Modifier, lineInset: Dp = PageGutter, row: @Composable (T) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        items.forEach {
            Hairline(Modifier.padding(horizontal = lineInset))
            row(it)
        }
        if (items.isNotEmpty()) Hairline(Modifier.padding(horizontal = lineInset))
    }
}

/** Rows inside a card, with hairlines only between them. */
@Composable
fun <T> DividedRows(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        items.forEachIndexed { i, item ->
            if (i > 0) Hairline()
            row(item)
        }
    }
}

/** Label over value, two by two with hairlines between them: the facts about a job or a tender. */
@Composable
fun FactList(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val c = siteColors
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.border).border(1.dp, c.border, shape).padding(1.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        facts.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f).fillMaxHeight().background(c.card).semantics(mergeDescendants = true) { }.padding(16.dp)) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = c.mutedText)
                        Text(value, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

/** One figure of a [StatPanel]. */
data class Stat(val label: String, val value: String?, val icon: ImageVector? = null, val sub: String? = null, val onClick: (() -> Unit)? = null)

/** Figures two by two in one ruled panel; a missing [Stat.value] shows a placeholder. [compact] is for the dashboards. */
@Composable
fun StatPanel(stats: List<Stat>, modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = siteColors
    val shape = MaterialTheme.shapes.large
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.border).border(1.dp, c.border, shape).padding(1.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        stats.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                pair.forEach { StatCell(it, compact, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun StatCell(stat: Stat, compact: Boolean, modifier: Modifier) {
    val c = siteColors
    val click = stat.onClick?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier
    // A line of text is never less high than its letters need: that is taken from the space around the figure
    val padding = if (compact) PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 13.dp) else PaddingValues(20.dp)
    Column(modifier.background(c.card).then(click).semantics(mergeDescendants = true) { }.padding(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stat.icon?.let { Icon(it, contentDescription = null, tint = c.mutedText, modifier = Modifier.height(16.dp)) }
            Text(stat.label, style = MaterialTheme.typography.bodyMedium, color = c.mutedText)
        }
        if (stat.value == null) {
            SkeletonBox(Modifier.padding(top = 6.dp).fillMaxWidth(SKELETON_FIGURE).height(if (compact) 31.dp else 36.dp))
        } else {
            Text(
                stat.value,
                style = MaterialTheme.typography.headlineLarge.merge(TabularFigures)
                    .copy(fontWeight = FontWeight.SemiBold)
                    .let { if (compact) it.copy(fontSize = COMPACT_FIGURE, lineHeight = COMPACT_FIGURE) else it },
                modifier = Modifier.padding(top = if (compact) 3.dp else 6.dp),
            )
        }
        stat.sub?.let { Text(it, style = MaterialTheme.typography.note, color = c.mutedText, modifier = Modifier.padding(top = 4.dp)) }
    }
}

private const val SKELETON_FIGURE = 0.4f
private val COMPACT_FIGURE = 28.sp

/** One tab of [UnderlineTabs]; [count] is shown in small muted figures after the name. */
data class TabItem(val label: String, val count: Int? = null)

/** The website's tabs: plain words on a hairline, the current one underlined. Scrolls sideways when they don't fit. */
@Composable
fun UnderlineTabs(tabs: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, inset: Dp = PageGutter) {
    val c = siteColors
    Box(modifier.fillMaxWidth()) {
        Hairline(Modifier.align(Alignment.BottomCenter).padding(horizontal = inset))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = inset).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            tabs.forEachIndexed { i, tab ->
                val active = i == selected
                Row(
                    Modifier
                        .height(48.dp)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(i) })
                        .drawBehind { if (active) drawRect(c.foreground, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        tab.label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (active) c.foreground else c.mutedText,
                        maxLines = 1,
                    )
                    tab.count?.let { Text(it.toString(), style = MaterialTheme.typography.labelMedium, color = c.mutedText, maxLines = 1) }
                }
            }
        }
    }
}

/** A bordered panel with 8 dp corners: white, or the colour of the page when it is not [filled]. */
@Composable
fun XnCard(
    modifier: Modifier = Modifier,
    padding: Dp = 20.dp,
    filled: Boolean = true,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val color = if (filled) siteColors.card else siteColors.background
    val border = BorderStroke(1.dp, siteColors.border)
    val inner: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(padding), content = content) }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = color, border = border, content = inner)
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = color, border = border, content = inner)
    }
}

/** A card with a title above its content; see [SectionHeader]. */
@Composable
fun TitledCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: CharSequence? = null,
    note: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = siteColors.primary,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = XnCard(modifier) {
    SectionHeader(title, Modifier.padding(bottom = 20.dp), subtitle, note, icon, iconTint, action)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

/** Card title with an [icon] before and a quiet [note] after it, a [subtitle] (with links or without) under it and an [action] at its end. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: CharSequence? = null,
    note: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = siteColors.primary,
    action: (@Composable () -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            val quiet = MaterialTheme.typography.bodyMedium.toSpanStyle().copy(
                color = siteColors.mutedText, letterSpacing = MaterialTheme.typography.titleMedium.letterSpacing,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon?.let { Icon(it, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp)) }
                Text(
                    buildAnnotatedString {
                        append(title)
                        if (note != null) withStyle(quiet) { append(" $note") }
                    },
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() },
                )
            }
            subtitle?.let {
                Text(
                    it as? AnnotatedString ?: AnnotatedString(it.toString()), Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
                )
            }
        }
        action?.invoke()
    }
}

private const val NEAR = 0.06f
private const val FAR = 0.18f

/** The website's soft shadow under the few things that lie above the page: the search of the home page, the save bar. */
fun Modifier.lift(shape: Shape): Modifier = this
    .dropShadow(shape, Shadow(radius = 32.dp, color = Color.Black.copy(alpha = FAR), spread = (-8).dp, offset = DpOffset(0.dp, 12.dp)))
    .dropShadow(shape, Shadow(radius = 2.dp, color = Color.Black.copy(alpha = NEAR), offset = DpOffset(0.dp, 1.dp)))

/** Filters in a quiet grey panel above a list. */
@Composable
fun FilterBar(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().background(siteColors.muted, MaterialTheme.shapes.medium).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}
