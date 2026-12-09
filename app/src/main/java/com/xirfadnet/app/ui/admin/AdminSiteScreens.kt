package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.ContactMessage
import com.xirfadnet.app.data.model.NamedEdit
import com.xirfadnet.app.data.model.NamedRow
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TRADE_ICONS
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.tradeIcon
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.navigation.AdminNamedRoute
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** NamedManager.tsx save(): every shown name is required (Somali is kept as it is, see README). */
object NamedRules {
    fun valid(e: NamedEdit): Boolean = listOf(e.nameFr, e.nameEn, e.nameAr).all { it.isNotBlank() }

    /** A new row starts active, last in the list, with the website's default icon / region. */
    fun new(count: Int) = NamedEdit(sortOrder = (count + 1).toString())
}

@HiltViewModel
class AdminNamedViewModel @Inject constructor(
    auth: AuthRepository,
    savedState: SavedStateHandle,
    private val repository: AdminRepository,
    private val reference: ReferenceRepository,
) : AdminViewModel(auth) {
    val table: NamedTable = savedState.toRoute<AdminNamedRoute>().table
    private val _rows = MutableStateFlow<Loadable<List<NamedRow>>>(Loadable.Loading)
    val rows: StateFlow<Loadable<List<NamedRow>>> = _rows.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { _rows.value = repository.named(table).toLoadable() }
    }

    /** After a change the app's own trade / location lists are refreshed too (the website invalidates them). */
    private fun changed() {
        load()
        viewModelScope.launch { reference.refresh() }
    }

    fun save(e: NamedEdit, done: () -> Unit) {
        if (!NamedRules.valid(e)) {
            show(UiText.Res(R.string.app_adminNamesRequired))
            return
        }
        act(UiText.Res(R.string.common_saved), { done(); changed() }) { repository.saveNamed(table, e) }
    }

    fun toggle(r: NamedRow) = act(null, ::changed) { repository.setNamedActive(table, r.id, !r.isActive) }
}

/** NamedManager.tsx (trades and locations) */
@Composable
fun AdminNamedScreen(message: (String) -> Unit, viewModel: AdminNamedViewModel = hiltViewModel()) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val isTrade = viewModel.table == NamedTable.Trades
    val extra = LocalExtraColors.current
    var editing by remember { mutableStateOf<NamedEdit?>(null) }
    AdminEvents(viewModel, message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(
            stringResource(if (isTrade) R.string.admin_nav_trades else R.string.admin_nav_locations),
            stringResource(if (isTrade) R.string.admin_named_tradesSubtitle else R.string.admin_named_locationsSubtitle),
        )
        Button(
            onClick = { editing = NamedRules.new((rows as? Loadable.Ready)?.value?.size ?: 0) },
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Text(stringResource(R.string.admin_named_add))
        }
        when (val r = rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::load, error = r.error)
            is Loadable.Ready -> if (r.value.isEmpty()) {
                EmptyState(stringResource(R.string.admin_noData), icon = Icons.Outlined.Place)
            } else {
                r.value.forEach { row -> NamedRowCard(row, isTrade, onToggle = { viewModel.toggle(row) }, onEdit = { editing = NamedEdit.of(row) }) }
            }
        }
    }
    editing?.let { e ->
        NamedDialog(e, isTrade, busy, onChange = { editing = it }, onSave = { viewModel.save(e) { editing = null } }, onClose = { editing = null })
    }
}

private val Rtl = TextStyle(textDirection = TextDirection.Rtl)

@Composable
private fun NamedRowCard(row: NamedRow, isTrade: Boolean, onToggle: () -> Unit, onEdit: () -> Unit) {
    val lang = currentLanguage()
    XnCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(if (isTrade) tradeIcon(row.icon) else Icons.Outlined.Place, accent = false, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.localName(lang), fontWeight = FontWeight.Medium)
                    if (!row.isActive) Pill(stringResource(R.string.admin_named_disabled), Tone.Muted, Modifier.padding(start = 6.dp))
                }
                Text("FR: ${row.nameFr} · EN: ${row.nameEn} · SO: ${row.nameSo}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("AR: ${row.nameAr}", style = MaterialTheme.typography.bodySmall.merge(Rtl), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val active = stringResource(R.string.admin_named_active)
            Switch(checked = row.isActive, onCheckedChange = { onToggle() }, modifier = Modifier.semantics { contentDescription = active })
            AdminIconAction(Icons.Outlined.Edit, stringResource(R.string.common_edit), onEdit)
        }
    }
}

@Composable
private fun NamedDialog(e: NamedEdit, isTrade: Boolean, busy: Boolean, onChange: (NamedEdit) -> Unit, onSave: () -> Unit, onClose: () -> Unit) {
    AdminDialog(
        title = stringResource(if (e.id != null) R.string.admin_named_edit else R.string.admin_named_add),
        confirmLabel = stringResource(R.string.common_save),
        onConfirm = onSave,
        onDismiss = onClose,
        busy = busy,
    ) {
        FormField(e.nameFr, { onChange(e.copy(nameFr = it)) }, R.string.admin_named_nameFr)
        FormField(e.nameEn, { onChange(e.copy(nameEn = it)) }, R.string.admin_named_nameEn)
        FormField(e.nameAr, { onChange(e.copy(nameAr = it)) }, R.string.admin_named_nameAr)
        Text(stringResource(R.string.app_adminSomaliNote), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (isTrade) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker(
                    stringResource(R.string.admin_named_icon),
                    TRADE_ICONS.keys.map { PickerOption(it, it) },
                    e.icon,
                    { onChange(e.copy(icon = it)) },
                    Modifier.weight(1f),
                )
                Icon(
                    tradeIcon(e.icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp).size(28.dp),
                )
            }
        } else {
            Picker(
                stringResource(R.string.admin_named_region),
                AdminLabels.REGIONS.map { PickerOption(it, stringResource(AdminLabels.region(it))) },
                e.region,
                { onChange(e.copy(region = it)) },
            )
        }
        FormField(
            e.sortOrder,
            { v -> onChange(e.copy(sortOrder = v.filter { it.isDigit() || it == '-' })) },
            R.string.admin_named_order,
            keyboardType = KeyboardType.Number,
        )
        SwitchRow(stringResource(R.string.admin_named_active), e.isActive, { onChange(e.copy(isActive = it)) })
    }
}

@HiltViewModel
class AdminInboxViewModel @Inject constructor(auth: AuthRepository, private val repository: AdminRepository) : AdminViewModel(auth) {
    private val _rows = MutableStateFlow<Loadable<List<ContactMessage>>>(Loadable.Loading)
    val rows: StateFlow<Loadable<List<ContactMessage>>> = _rows.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { _rows.value = repository.inbox().toLoadable() }
    }

    fun toggleRead(m: ContactMessage) = act(null, ::load) { repository.setMessageRead(m.id, !m.isRead) }

    fun delete(m: ContactMessage) = act(null, ::load) { repository.deleteMessage(m.id) }
}

/** Inbox.tsx */
@Composable
fun AdminInboxScreen(message: (String) -> Unit, viewModel: AdminInboxViewModel = hiltViewModel()) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    AdminEvents(viewModel, message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_inbox), stringResource(R.string.admin_inbox_subtitle))
        when (val r = rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::load, error = r.error)
            is Loadable.Ready -> if (r.value.isEmpty()) {
                EmptyState(stringResource(R.string.admin_inbox_empty), icon = Icons.Outlined.Inbox)
            } else {
                r.value.forEach { m -> MessageCard(m, onRead = { viewModel.toggleRead(m) }, onDelete = { viewModel.delete(m) }) }
            }
        }
    }
}

private val Ltr = TextStyle(textDirection = TextDirection.Ltr)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageCard(m: ContactMessage, onRead: () -> Unit, onDelete: () -> Unit) {
    val lang = currentLanguage()
    val context = LocalContext.current
    val unread = if (m.isRead) Modifier else Modifier.background(LocalExtraColors.current.accent.copy(alpha = UNREAD_ALPHA), MaterialTheme.shapes.large)
    XnCard(modifier = unread, padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(m.name, fontWeight = FontWeight.SemiBold)
                if (!m.isRead) Pill(stringResource(R.string.admin_inbox_new), Tone.Accent)
                Text(Formatters.date(m.createdAt, lang) + " " + Formatters.time(m.createdAt, lang), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Account-deletion requests of phone accounts carry the internal login address: show the phone only.
            val phoneAccount = PhoneAccount.phoneOfAccount(m.email)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (phoneAccount == null) {
                    TextButton(onClick = { Intents.email(context, m.email) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(m.email, style = MaterialTheme.typography.bodySmall.merge(Ltr), modifier = Modifier.padding(start = 4.dp))
                    }
                }
                (m.phone?.takeIf { it.isNotBlank() } ?: phoneAccount)?.let { phone ->
                    TextButton(onClick = { Intents.dial(context, phone) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(phone, style = MaterialTheme.typography.bodySmall.merge(Ltr), modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
            Text(m.message, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AdminAction(stringResource(if (m.isRead) R.string.admin_inbox_markUnread else R.string.admin_inbox_markRead), onRead)
                TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

private const val UNREAD_ALPHA = 0.08f

@HiltViewModel
class AdminSettingsViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: AdminRepository,
    private val reference: ReferenceRepository,
) : AdminViewModel(auth) {
    private val _form = MutableStateFlow<Loadable<SiteSettings>>(Loadable.Loading)
    val form: StateFlow<Loadable<SiteSettings>> = _form.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch { _form.value = repository.settings().toLoadable() }
    }

    fun edit(change: (SiteSettings) -> SiteSettings) {
        (_form.value as? Loadable.Ready)?.let { _form.value = Loadable.Ready(change(it.value)) }
    }

    /** Saves, then refreshes the cached settings so the banner and contact page follow at once. */
    fun save() {
        val s = (_form.value as? Loadable.Ready)?.value ?: return
        act(UiText.Res(R.string.common_saved), { viewModelScope.launch { reference.refresh() } }) { repository.saveSettings(s) }
    }
}

/** SiteSettingsPage.tsx */
@Composable
fun AdminSettingsScreen(message: (String) -> Unit, viewModel: AdminSettingsViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    AdminEvents(viewModel, message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.admin_nav_settings), stringResource(R.string.admin_settings_subtitle))
        when (val f = form) {
            Loadable.Loading -> SkeletonBox(Modifier.fillMaxWidth().heightIn(min = 384.dp))
            is Loadable.Failed -> ErrorState(viewModel::load, error = f.error)
            is Loadable.Ready -> SettingsForm(f.value, viewModel::edit)
        }
        if (form is Loadable.Ready) LoadingButton(stringResource(R.string.common_saveChanges), viewModel::save, loading = busy, accent = true)
    }
}

@Composable
private fun SettingsSection(title: String, description: String? = null, content: @Composable () -> Unit) {
    XnCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            content()
        }
    }
}

/** Every setting except the Somali announcement, which the app leaves untouched (see README). */
@Composable
private fun SettingsForm(s: SiteSettings, edit: ((SiteSettings) -> SiteSettings) -> Unit) {
    SettingsSection(stringResource(R.string.admin_settings_contact)) {
        FormField(s.contactEmail, { v -> edit { it.copy(contactEmail = v) } }, R.string.fields_email, ltr = true, keyboardType = KeyboardType.Email)
        FormField(s.contactPhone, { v -> edit { it.copy(contactPhone = v) } }, R.string.fields_phone, ltr = true, keyboardType = KeyboardType.Phone)
        FormField(s.contactWhatsapp, { v -> edit { it.copy(contactWhatsapp = v) } }, R.string.fields_whatsapp, ltr = true, keyboardType = KeyboardType.Phone)
        FormField(s.address, { v -> edit { it.copy(address = v) } }, R.string.admin_settings_address)
    }
    SettingsSection(stringResource(R.string.admin_settings_announcement), stringResource(R.string.admin_settings_announcementDesc)) {
        SwitchRow(stringResource(R.string.admin_settings_showBanner), s.announcementEnabled, { v -> edit { it.copy(announcementEnabled = v) } })
        FormField(s.announcementFr, { v -> edit { it.copy(announcementFr = v) } }, R.string.admin_named_nameFr, singleLine = false)
        FormField(s.announcementEn, { v -> edit { it.copy(announcementEn = v) } }, R.string.admin_named_nameEn, singleLine = false)
        FormField(s.announcementAr, { v -> edit { it.copy(announcementAr = v) } }, R.string.admin_named_nameAr, singleLine = false)
    }
    SettingsSection(stringResource(R.string.admin_settings_moderation)) {
        SwitchRow(
            stringResource(R.string.admin_settings_requireApproval),
            s.requireJobApproval,
            { v -> edit { it.copy(requireJobApproval = v) } },
            stringResource(R.string.admin_settings_requireApprovalDesc),
        )
        SwitchRow(
            stringResource(R.string.admin_settings_requireTenderApproval),
            s.requireTenderApproval,
            { v -> edit { it.copy(requireTenderApproval = v) } },
            stringResource(R.string.admin_settings_requireTenderApprovalDesc),
        )
    }
}
