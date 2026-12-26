package com.xirfadnet.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.data.model.Location
import com.xirfadnet.app.data.model.Trade
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

data class PickerOption<out T>(val value: T, val label: String)

/** Seven lines and a half, so that one sees that a longer list goes on. */
private val MenuHeight = 376.dp

/**
 * A select (the website's NativeSelect): the chosen value in a box that opens a menu. In filter
 * bars the label is left out of the page ([showLabel] = false) but still read by screen readers.
 */
@Composable
fun <T> Picker(
    label: String,
    options: List<PickerOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
    showLabel: Boolean = true,
    required: Boolean = false,
    hint: String? = null,
    minHeight: Dp = FieldHeight,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val current = options.firstOrNull { it.value == selected }?.label.orEmpty()
    Column(modifier.errorTarget(error != null).alpha(if (enabled) 1f else DISABLED), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showLabel) FieldLabel(label, Modifier.clearAndSetSemantics { }, required)
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { width = it.width }
                    .fieldBox(open, error != null)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(enabled = enabled, role = Role.DropdownList) { open = true }
                    .semantics { contentDescription = "$label, $current" }
                    .heightIn(min = minHeight)
                    .padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    current, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clearAndSetSemantics { },
                )
                Icon(Lucide.ChevronDown, contentDescription = null, tint = siteColors.mutedText, modifier = Modifier.size(16.dp))
            }
            XnMenu(open, { open = false }, Modifier.widthIn(min = with(LocalDensity.current) { width.toDp() }).heightIn(max = MenuHeight)) {
                options.forEach { option ->
                    XnMenuItem(
                        option.label,
                        onClick = {
                            open = false
                            onSelect(option.value)
                        },
                        selected = option.value == selected,
                        style = MaterialTheme.typography.bodyLarge, // as the field itself
                    )
                }
            }
        }
        FieldNote(error, hint)
    }
}

private const val DISABLED = 0.5f

/** Trade select with an "all trades" (or [emptyLabel]) first entry, as TradeSelect. */
@Composable
fun TradePicker(
    trades: List<Trade>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    lang: AppLanguage,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.filters_trade),
    emptyLabel: String = stringResource(R.string.filters_allTrades),
    error: String? = null,
    showLabel: Boolean = true,
    required: Boolean = false,
) {
    val options = remember(trades, lang, emptyLabel) {
        listOf(PickerOption<Int?>(null, emptyLabel)) + trades.map { PickerOption<Int?>(it.id, it.localName(lang)) }
    }
    Picker(label, options, selected, onSelect, modifier, error, showLabel = showLabel, required = required)
}

@Composable
fun LocationPicker(
    locations: List<Location>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    lang: AppLanguage,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.filters_location),
    emptyLabel: String = stringResource(R.string.filters_allLocations),
    error: String? = null,
    showLabel: Boolean = true,
    required: Boolean = false,
) {
    val options = remember(locations, lang, emptyLabel) {
        listOf(PickerOption<Int?>(null, emptyLabel)) + locations.map { PickerOption<Int?>(it.id, it.localName(lang)) }
    }
    Picker(label, options, selected, onSelect, modifier, error, showLabel = showLabel, required = required)
}
