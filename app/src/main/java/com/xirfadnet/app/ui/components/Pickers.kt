package com.xirfadnet.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.data.model.Location
import com.xirfadnet.app.data.model.Trade

data class PickerOption<T>(val value: T, val label: String)

/** A select field (the website's NativeSelect): a read-only text field that opens a menu. */
@Composable
fun <T> Picker(
    label: String,
    options: List<PickerOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = options.firstOrNull { it.value == selected }?.label.orEmpty()
    Box(modifier) {
        OutlinedTextField(
            value = current,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            singleLine = true,
            label = { Text(label) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            trailingIcon = { Icon(if (open) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown, contentDescription = null) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        // Transparent layer over the field so a tap anywhere opens the menu; TalkBack reads "label, value, button"
        Box(
            Modifier
                .matchParentSize()
                .clickable(enabled = enabled, role = Role.DropdownList) { open = true }
                .semantics(mergeDescendants = true) { contentDescription = "$label, $current" },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        open = false
                        onSelect(option.value)
                    },
                    trailingIcon = if (option.value == selected) { { Icon(Icons.Filled.Check, contentDescription = null) } } else null,
                )
            }
        }
    }
}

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
) {
    val options = listOf(PickerOption<Int?>(null, emptyLabel)) + trades.map { PickerOption<Int?>(it.id, it.localName(lang)) }
    Picker(label, options, selected, onSelect, modifier, error)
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
) {
    val options = listOf(PickerOption<Int?>(null, emptyLabel)) + locations.map { PickerOption<Int?>(it.id, it.localName(lang)) }
    Picker(label, options, selected, onSelect, modifier, error)
}
