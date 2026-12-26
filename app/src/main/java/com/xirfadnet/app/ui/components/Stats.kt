package com.xirfadnet.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** One figure of a [StatPanel]. */
data class Stat(val label: String, val value: String?, val icon: ImageVector? = null, val sub: String? = null, val onClick: (() -> Unit)? = null)

/**
 * Figures two by two in one ruled panel; a missing [Stat.value] shows a placeholder. The dashboards ([compact]) name a
 * figure before they show it, the overview of the site begins with the figure.
 */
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
    Column(
        modifier.background(c.card).then(click).semantics(mergeDescendants = true) { }.padding(padding),
        verticalArrangement = if (compact) Arrangement.SpaceBetween else Arrangement.Top,
    ) {
        if (compact) {
            StatName(stat)
            val style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 28.sp)
            if (stat.value == null) {
                SkeletonBox(Modifier.padding(top = 6.dp).fillMaxWidth(SKELETON_FIGURE).height(31.dp))
            } else {
                Text(stat.value, Modifier.padding(top = 3.dp), style = style.merge(TabularFigures))
            }
        } else {
            val style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium)
            if (stat.value == null) SkeletonBox(Modifier.size(56.dp, 36.dp)) else Text(stat.value, style = style.merge(TabularFigures))
            StatName(stat, Modifier.padding(top = 4.dp))
        }
        stat.sub?.let { Text(it, style = MaterialTheme.typography.note, color = c.mutedText, modifier = Modifier.padding(top = 4.dp)) }
    }
}

private const val SKELETON_FIGURE = 0.4f

@Composable
private fun StatName(stat: Stat, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stat.icon?.let { Icon(it, contentDescription = null, tint = siteColors.mutedText, modifier = Modifier.size(16.dp)) }
        Text(stat.label, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
    }
}
