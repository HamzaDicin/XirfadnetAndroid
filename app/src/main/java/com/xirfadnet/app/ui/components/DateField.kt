package com.xirfadnet.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A day that may be left open, chosen in a calendar. It is kept as an ISO date ("2026-12-09"), like the website's date field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(value: String, @StringRes label: Int, modifier: Modifier = Modifier, @StringRes hint: Int? = null, onChange: (String) -> Unit) {
    val lang = currentLanguage()
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = if (value.isBlank()) "" else Formatters.date(value, lang)
    val labelText = stringResource(label)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(labelText, Modifier.clearAndSetSemantics { })
        Row(
            Modifier
                .fillMaxWidth()
                .fieldBox(open, invalid = false)
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Button) { open = true }
                .semantics { contentDescription = "$labelText, $shown" }
                .heightIn(min = FieldHeight)
                .padding(start = 14.dp, end = if (value.isBlank()) 12.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(shown, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).clearAndSetSemantics { })
            if (value.isBlank()) {
                Icon(Lucide.Calendar, contentDescription = null, tint = siteColors.mutedText, modifier = Modifier.size(16.dp))
            } else {
                XnIconButton(Lucide.Close, stringResource(R.string.app_clearField), { onChange("") }, tint = siteColors.mutedText, iconSize = 16.dp)
            }
        }
        FieldNote(null, hint?.let { stringResource(it) })
    }
    if (open) {
        StopTyping()
        val before = value.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val picker = rememberDatePickerState(initialSelectedDateMillis = before?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                XnButton(
                    stringResource(R.string.common_confirm),
                    {
                        picker.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                        open = false
                    },
                    Modifier.padding(end = 12.dp, bottom = 12.dp), size = ButtonSize.Small,
                )
            },
            dismissButton = {
                XnButton(
                    stringResource(R.string.common_cancel), { open = false }, Modifier.padding(bottom = 12.dp),
                    kind = ButtonKind.Outline, size = ButtonSize.Small,
                )
            },
            shape = MaterialTheme.shapes.large,
            colors = DatePickerDefaults.colors(containerColor = siteColors.card),
        ) { DatePicker(picker, colors = DatePickerDefaults.colors(containerColor = siteColors.card)) }
    }
}
