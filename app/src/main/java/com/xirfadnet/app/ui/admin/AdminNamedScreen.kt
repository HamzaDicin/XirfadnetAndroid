package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.NamedRow
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.DialogButtons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FieldHeight
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.LoadedRows
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.SwitchBox
import com.xirfadnet.app.ui.components.TRADE_ICONS
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.components.XnSwitch
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.tradeIcon
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** The trades or the places that can be chosen all over the site (NamedManager.tsx). */
@Composable
fun AdminNamedScreen(nav: Navigator, viewModel: AdminNamedViewModel = hiltViewModel()) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val trades = viewModel.table == NamedTable.Trades
    ShowToasts(viewModel.messages, nav::say)
    val first = rows.value?.firstOrNull()?.id
    val last = rows.value?.lastOrNull()?.id
    LoadedRows(
        rows, NamedRow::id, viewModel::refresh,
        empty = { EmptyState(stringResource(R.string.admin_noData), icon = if (trades) Lucide.Wrench else Lucide.MapPin) },
        padding = AdminPadding,
        ruled = false,
        header = {
            item("title") {
                PageHeader(
                    stringResource(if (trades) R.string.admin_nav_trades else R.string.admin_nav_locations), Modifier.gutter(),
                    stringResource(if (trades) R.string.admin_named_tradesSubtitle else R.string.admin_named_locationsSubtitle),
                ) {
                    // Without the list it is not known which place a new entry gets in it
                    val known = rows.value != null
                    XnButton(stringResource(R.string.admin_named_add), viewModel::add, kind = ButtonKind.Accent, icon = Lucide.Plus, enabled = known)
                }
            }
        },
    ) { row ->
        Column(Modifier.gutter().tablePart(row.id == first, row.id == last, siteColors)) {
            if (row.id != first) Hairline()
            NamedLine(row, if (trades) tradeIcon(row.icon) else Lucide.MapPin) {
                val active = stringResource(R.string.admin_named_active)
                XnSwitch(row.isActive, { viewModel.toggle(row) }, active, enabled = row.id.toString() !in busy)
                RowIcon(Lucide.Pencil, stringResource(R.string.common_edit), { viewModel.edit(row) })
            }
        }
    }
    NamedSheet(viewModel, trades)
}

@Composable
private fun NamedLine(row: NamedRow, icon: ImageVector, controls: @Composable () -> Unit) {
    val type = MaterialTheme.typography
    // The switch takes a little more room than it shows, for the finger
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconTile(icon)
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            BadgeRow {
                Text(row.localName(currentLanguage()), style = type.bodyLarge.copy(fontWeight = FontWeight.Medium))
                if (!row.isActive) Pill(stringResource(R.string.admin_named_disabled), Tone.Muted)
            }
            val names = "FR: ${row.nameFr} · EN: ${row.nameEn} · AR: ${row.nameAr} · SO: ${row.nameSo}"
            Text(names, style = type.note, color = siteColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        controls()
    }
}

/** A new entry of the list, or one that is changed. */
@Composable
private fun NamedSheet(viewModel: AdminNamedViewModel, trades: Boolean) {
    val state by viewModel.editing.state.collectAsStateWithLifecycle()
    val form = state.form ?: return
    val edit = viewModel.editing::edit
    XnSheet(
        stringResource(if (form.id == null) R.string.admin_named_add else R.string.admin_named_edit), viewModel.editing::close, busy = state.sending,
        footer = { close -> DialogButtons(stringResource(R.string.common_save), viewModel::save, close, busy = state.sending) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(form.nameFr, { v -> edit { it.copy(nameFr = v) } }, R.string.admin_named_nameFr)
            FormField(form.nameEn, { v -> edit { it.copy(nameEn = v) } }, R.string.admin_named_nameEn)
            FormField(form.nameAr, { v -> edit { it.copy(nameAr = v) } }, R.string.admin_named_nameAr)
            if (trades) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val icons = remember { TRADE_ICONS.keys.map { PickerOption(it, it) } }
                    Picker(stringResource(R.string.admin_named_icon), icons, form.icon, { v -> edit { it.copy(icon = v) } }, Modifier.weight(1f))
                    Box(Modifier.height(FieldHeight), Alignment.Center) {
                        Icon(tradeIcon(form.icon), contentDescription = null, Modifier.size(24.dp), tint = siteColors.primary)
                    }
                }
            } else {
                val regions = AdminLabels.REGIONS.map { PickerOption(it, stringResource(AdminLabels.region(it))) }
                Picker(stringResource(R.string.admin_named_region), regions, form.region, { v -> edit { it.copy(region = v) } })
            }
            FormField(
                form.sortOrder, { v -> edit { it.copy(sortOrder = v) } }, R.string.admin_named_order, ltr = true, keyboardType = KeyboardType.Number,
                last = true,
            )
            SwitchBox(stringResource(R.string.admin_named_active), form.isActive, { v -> edit { it.copy(isActive = v) } })
            if (form.id != null) {
                Text(stringResource(R.string.app_adminSomaliNote), style = MaterialTheme.typography.bodySmall, color = siteColors.mutedText)
            }
            state.error?.let { ErrorBanner(it.asString()) }
        }
    }
}
