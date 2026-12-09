package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.work.SignedInViewModel
import kotlin.math.max
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Base of the admin pages: the website's "write, toast, refetch" handlers and CSV exports. */
abstract class AdminViewModel(auth: AuthRepository) : SignedInViewModel(auth) {
    private val _exports = MutableSharedFlow<CsvTable>(extraBufferCapacity = 1)
    val exports: SharedFlow<CsvTable> = _exports.asSharedFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Runs a write; on success shows [success] and calls [after], on failure shows the error. */
    protected fun act(success: UiText?, after: () -> Unit = {}, block: suspend () -> AppResult<*>) {
        viewModelScope.launch {
            _busy.value = true
            val r = block()
            _busy.value = false
            when (r) {
                is AppResult.Success -> {
                    success?.let(::show)
                    after()
                }
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    protected fun export(block: suspend () -> AppResult<CsvTable>) {
        viewModelScope.launch {
            when (val r = block()) {
                is AppResult.Success -> _exports.tryEmit(r.value)
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    protected fun yesNo(value: Boolean): UiText = UiText.Res(if (value) R.string.common_yes else R.string.common_no)
}

/** Toasts become snackbars; CSV exports open the share sheet. */
@Composable
fun AdminEvents(viewModel: AdminViewModel, message: (String) -> Unit) {
    val context = LocalContext.current
    val chooser = stringResource(R.string.app_adminExportReady)
    LaunchedEffect(viewModel) { viewModel.messages.collect { message(it.resolve(context)) } }
    LaunchedEffect(viewModel) {
        viewModel.exports.collect { Csv.share(context, Csv.fileName(it.kind), it.content(context), chooser) }
    }
}

@Composable
fun ExportButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.admin_exportCsv), modifier = Modifier.padding(start = 6.dp))
    }
}

/** The website's Tabs: one chip per value, horizontally scrollable on narrow screens. */
@Composable
fun <T> AdminTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}

/** Pagination.tsx: previous, "Page x of y", next; hidden when everything fits on one page. */
@Composable
fun AdminPager(page: Int, pageSize: Int, total: Long, onPage: (Int) -> Unit) {
    val pages = max(1, ((total + pageSize - 1) / pageSize).toInt())
    if (pages <= 1) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onPage(page - 1) }, enabled = page > 1, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.common_previous))
        }
        Text(stringResource(R.string.common_pageOf, page.toString(), pages.toString()), style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { onPage(page + 1) }, enabled = page < pages, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.common_next))
        }
    }
}

@Composable
fun AdminSearch(value: String, onChange: (String) -> Unit, placeholder: String) {
    val label = stringResource(R.string.common_search)
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        placeholder = { Text(placeholder) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions.Default,
        shape = MaterialTheme.shapes.medium,
    )
}

/** A bordered row with a switch; the whole row toggles it (the website's label + Switch). */
@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = if (description != null) FontWeight.Medium else FontWeight.Normal)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

enum class ActionTone { Success, Outline, Danger }

/** The small buttons of the admin cards (Approve, Close, Suspend…). */
@Composable
fun AdminAction(text: String, onClick: () -> Unit, tone: ActionTone = ActionTone.Outline, icon: ImageVector? = null, enabled: Boolean = true) {
    val extra = LocalExtraColors.current
    val content: @Composable () -> Unit = {
        icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) }
        Text(text, modifier = Modifier.padding(start = if (icon != null) 6.dp else 0.dp))
    }
    when (tone) {
        ActionTone.Outline -> OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { content() }
        ActionTone.Success -> Button(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = Color.White),
        ) { content() }
        ActionTone.Danger -> Button(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
        ) { content() }
    }
}

/** An icon-only action with its TalkBack label (View, Edit, Delete). */
@Composable
fun AdminIconAction(icon: ImageVector, label: String, onClick: () -> Unit, danger: Boolean = false) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label, tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The website's Dialog with a scrolling form and Cancel / confirm buttons. */
@Composable
fun AdminDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled && !busy) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_cancel)) } },
    )
}
