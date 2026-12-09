package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.admin.ADMIN_PAGE
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.AdminUserEdit
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.LocationPicker
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UsersQuery(val search: String = "", val role: Role? = null, val page: Int = 1)

data class UsersState(val query: UsersQuery = UsersQuery(), val rows: Loadable<List<AdminUser>> = Loadable.Loading) {
    /** total_count of the first row, as the website reads it. */
    val total: Long get() = (rows as? Loadable.Ready)?.value?.firstOrNull()?.totalCount ?: 0
}

/** Rules of CreateWorkerDialog, in its order. */
object CreateWorkerRules {
    private const val MIN_NAME = 2
    const val MIN_PASSWORD = 8

    fun error(fullName: String, phone: String, password: String): UiText? = when {
        fullName.trim().length < MIN_NAME -> UiText.Res(R.string.validation_required)
        PhoneAccount.normalize(phone) == null -> UiText.Res(R.string.validation_phone)
        password.length < MIN_PASSWORD -> UiText.Res(R.string.validation_passwordMin)
        else -> null
    }
}

@OptIn(FlowPreview::class)
@HiltViewModel
class AdminUsersViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: AdminRepository,
    reference: ReferenceRepository,
) : AdminViewModel(auth) {
    private val _state = MutableStateFlow(UsersState())
    val state: StateFlow<UsersState> = _state.asStateFlow()
    private val _searchText = MutableStateFlow("")
    val searchText: StateFlow<String> = _searchText.asStateFlow()
    private val _createError = MutableStateFlow<UiText?>(null)
    val createError: StateFlow<UiText?> = _createError.asStateFlow()
    val names: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.Eagerly, ReferenceData())

    init {
        viewModelScope.launch {
            // Search waits 350 ms after the last key, then starts again from page 1
            _searchText.drop(1).debounce(SEARCH_DEBOUNCE_MS).distinctUntilChanged().collect { text ->
                _state.update { it.copy(query = it.query.copy(search = text.trim(), page = 1)) }
            }
        }
        viewModelScope.launch {
            // keepPreviousData: the current rows stay on screen while the next page loads
            _state.map { it.query }.distinctUntilChanged().collectLatest { q ->
                val rows = repository.users(q.search, q.role, (q.page - 1) * ADMIN_PAGE).toLoadable()
                _state.update { it.copy(rows = rows) }
            }
        }
    }

    fun search(text: String) {
        _searchText.value = text
    }

    fun role(role: Role?) = _state.update { it.copy(query = it.query.copy(role = role, page = 1)) }

    fun page(page: Int) = _state.update { it.copy(query = it.query.copy(page = page)) }

    /** Reloads the current page (the website's refetch). */
    fun reload() {
        val q = _state.value.query
        viewModelScope.launch {
            _state.update { it.copy(rows = repository.users(q.search, q.role, (q.page - 1) * ADMIN_PAGE).toLoadable()) }
        }
    }

    fun toggleSuspend(u: AdminUser) = act(
        UiText.Res(if (u.isSuspended) R.string.admin_users_unsuspended else R.string.admin_users_suspended),
        ::reload,
    ) { repository.setSuspended(u.id, !u.isSuspended) }

    fun delete(u: AdminUser, done: () -> Unit) = act(UiText.Res(R.string.admin_users_deleted), { done(); reload() }) { repository.deleteUser(u.id) }

    fun save(u: AdminUser, edit: AdminUserEdit, done: () -> Unit) =
        act(UiText.Res(R.string.common_saved), { done(); reload() }) { repository.saveUser(u, edit) }

    fun setPassword(userId: String, password: String, done: () -> Unit) {
        if (password.length < CreateWorkerRules.MIN_PASSWORD) {
            show(UiText.Res(R.string.validation_passwordMin))
            return
        }
        act(UiText.Res(R.string.admin_users_passwordSet), done) { repository.setPassword(userId, password) }
    }

    fun createWorker(fullName: String, phone: String, password: String, lang: AppLanguage, done: () -> Unit) {
        val error = CreateWorkerRules.error(fullName, phone, password)
        _createError.value = error
        if (error != null) return
        viewModelScope.launch {
            when (val r = repository.createWorker(fullName.trim(), phone, password, lang.code)) {
                is AppResult.Success -> {
                    show(UiText.Res(R.string.admin_users_workerCreated))
                    done()
                    reload()
                }
                is AppResult.Failure -> _createError.value = r.error.message
            }
        }
    }

    fun clearCreateError() {
        _createError.value = null
    }

    fun export(lang: AppLanguage) = export {
        val q = _state.value.query
        val names = names.value
        when (val r = repository.allUsers(q.search, q.role)) {
            is AppResult.Failure -> r
            is AppResult.Success -> AppResult.Success(
                CsvTable(
                    "users",
                    listOf(
                        R.string.admin_csv_id, R.string.admin_csv_name, R.string.admin_csv_email, R.string.admin_csv_role, R.string.admin_csv_phone,
                        R.string.admin_csv_whatsapp, R.string.admin_csv_location, R.string.admin_csv_verified, R.string.admin_csv_suspended,
                        R.string.admin_csv_joined, R.string.admin_csv_lastLogin,
                    ).map { UiText.Res(it) },
                    r.value.map { u ->
                        listOf(
                            u.id, u.fullName, u.login, UiText.Res(AdminLabels.role(u.role)), u.phone, u.whatsapp,
                            names.locationName(u.locationId, lang), yesNo(u.isVerified), yesNo(u.isSuspended), u.createdAt, u.lastSignInAt,
                        )
                    },
                ),
            )
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 350L
    }
}

data class AdminUsersActions(val worker: (String) -> Unit, val message: (String) -> Unit)

/** Users.tsx */
@Composable
fun AdminUsersScreen(actions: AdminUsersActions, viewModel: AdminUsersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchText by viewModel.searchText.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    var editing by remember { mutableStateOf<AdminUser?>(null) }
    var deleting by remember { mutableStateOf<AdminUser?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    AdminEvents(viewModel, actions.message)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_users), pluralStringResource(R.plurals.admin_users_subtitle, state.total.toInt(), state.total.toInt()))
        UsersToolbar(onCreate = { creating = true }, onExport = { viewModel.export(lang) })
        AdminSearch(searchText, viewModel::search, stringResource(R.string.admin_users_search))
        Picker(
            stringResource(R.string.account_role),
            listOf(PickerOption<Role?>(null, stringResource(R.string.admin_users_allRoles))) +
                Role.entries.map { PickerOption<Role?>(it, stringResource(AdminLabels.role(it))) },
            state.query.role,
            viewModel::role,
        )
        when (val rows = state.rows) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::reload, error = rows.error)
            is Loadable.Ready -> if (rows.value.isEmpty()) {
                EmptyState(stringResource(R.string.admin_users_empty), icon = Icons.Outlined.People)
            } else {
                rows.value.forEach { u ->
                    UserRow(
                        u,
                        lang,
                        onView = { actions.worker(u.id) },
                        onEdit = { editing = u },
                        onSuspend = { viewModel.toggleSuspend(u) },
                        onDelete = { deleting = u },
                    )
                }
            }
        }
        AdminPager(state.query.page, ADMIN_PAGE, state.total, viewModel::page)
    }
    editing?.let { u -> EditUserDialog(u, viewModel, busy, onClose = { editing = null }) }
    if (creating) CreateWorkerDialog(viewModel, lang, onClose = { creating = false; viewModel.clearCreateError() })
    deleting?.let { u ->
        ConfirmDialog(
            title = stringResource(R.string.admin_users_deleteTitle),
            text = stringResource(R.string.admin_users_deleteText, u.fullName.ifBlank { u.login }),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = { viewModel.delete(u) { deleting = null } },
            onDismiss = { deleting = null },
            destructive = true,
            busy = busy,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UsersToolbar(onCreate: () -> Unit, onExport: () -> Unit) {
    val extra = LocalExtraColors.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onCreate,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
        ) {
            Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.admin_users_createWorker), modifier = Modifier.padding(start = 6.dp))
        }
        ExportButton(onExport)
    }
}

private val LtrStyle = TextStyle(textDirection = TextDirection.Ltr)

@Composable
private fun UserRow(u: AdminUser, lang: AppLanguage, onView: () -> Unit, onEdit: () -> Unit, onSuspend: () -> Unit, onDelete: () -> Unit) {
    val suspendedBg = if (u.isSuspended) Modifier.background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)) else Modifier
    XnCard(modifier = suspendedBg, padding = 12.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(null, u.fullName.ifBlank { u.login }, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(u.fullName.ifBlank { "—" }, fontWeight = FontWeight.Medium)
                        if (u.isVerified) VerifiedIcon(Modifier.padding(start = 4.dp))
                    }
                    Text(u.login, style = MaterialTheme.typography.bodySmall.merge(LtrStyle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.admin_users_joined) + " " + Formatters.date(u.createdAt, lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Pill(stringResource(AdminLabels.role(u.role)), if (u.role == Role.Admin) Tone.Accent else Tone.Muted)
                if (u.isSuspended) Pill(stringResource(R.string.admin_users_suspendedBadge), Tone.Danger, Modifier.padding(start = 6.dp))
                Spacer(Modifier.weight(1f))
                if (u.role == Role.Worker) AdminIconAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.common_view), onView)
                AdminIconAction(Icons.Outlined.Edit, stringResource(R.string.common_edit), onEdit)
                // The website never offers to suspend or delete an administrator
                if (u.role != Role.Admin) {
                    AdminIconAction(
                        Icons.Outlined.Block,
                        stringResource(if (u.isSuspended) R.string.admin_users_unsuspend else R.string.admin_users_suspend),
                        onSuspend,
                        danger = u.isSuspended,
                    )
                    AdminIconAction(Icons.Outlined.Delete, stringResource(R.string.common_delete), onDelete, danger = true)
                }
            }
        }
    }
}

@Composable
private fun EditUserDialog(user: AdminUser, viewModel: AdminUsersViewModel, busy: Boolean, onClose: () -> Unit) {
    val names by viewModel.names.collectAsStateWithLifecycle()
    val lang = currentLanguage()
    var fullName by rememberSaveable(user.id) { mutableStateOf(user.fullName) }
    var phone by rememberSaveable(user.id) { mutableStateOf(user.phone.orEmpty()) }
    var whatsapp by rememberSaveable(user.id) { mutableStateOf(user.whatsapp.orEmpty()) }
    var location by rememberSaveable(user.id) { mutableStateOf(user.locationId) }
    var role by rememberSaveable(user.id) { mutableStateOf(user.role) }
    var suspended by rememberSaveable(user.id) { mutableStateOf(user.isSuspended) }
    var verified by rememberSaveable(user.id) { mutableStateOf(user.isVerified) }
    val isAdmin = user.role == Role.Admin
    AdminDialog(
        title = stringResource(R.string.admin_users_editTitle),
        confirmLabel = stringResource(R.string.common_saveChanges),
        onConfirm = { viewModel.save(user, AdminUserEdit(fullName, phone, whatsapp, location, role, suspended, verified), onClose) },
        onDismiss = onClose,
        busy = busy,
    ) {
        Text(user.login, style = MaterialTheme.typography.bodySmall.merge(LtrStyle), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FormField(fullName, { fullName = it }, R.string.fields_fullName)
        FormField(phone, { phone = it }, R.string.fields_phone, ltr = true, keyboardType = KeyboardType.Phone)
        FormField(whatsapp, { whatsapp = it }, R.string.fields_whatsapp, ltr = true, keyboardType = KeyboardType.Phone)
        LocationPicker(names.locations, location, { location = it }, lang, emptyLabel = stringResource(R.string.fields_chooseLocation))
        // An administrator's role is fixed: the app never grants or removes admin rights
        val roles = if (isAdmin) listOf(Role.Admin) else listOf(Role.Worker, Role.Employer)
        Picker(
            stringResource(R.string.account_role),
            roles.map { PickerOption(it, stringResource(AdminLabels.role(it))) },
            role,
            { role = it },
            enabled = !isAdmin,
        )
        if (isAdmin) Text(
            stringResource(R.string.admin_users_ownerRole),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (role != Role.Admin) SwitchRow(stringResource(R.string.common_verified), verified, { verified = it })
        if (!isAdmin) {
            SwitchRow(stringResource(R.string.admin_users_suspendedBadge), suspended, { suspended = it })
            SetPasswordBox(user.id, viewModel, busy)
        }
    }
}

@Composable
private fun SetPasswordBox(userId: String, viewModel: AdminUsersViewModel, busy: Boolean) {
    var password by rememberSaveable(userId) { mutableStateOf("") }
    XnCard(padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.admin_users_setPassword), fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
            }
            Text(
                stringResource(R.string.admin_users_setPasswordHint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FormField(
                password,
                { password = it },
                R.string.fields_newPassword,
                ltr = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            )
            OutlinedButton(
                onClick = { viewModel.setPassword(userId, password) { password = "" } },
                enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.common_save))
            }
        }
    }
}

@Composable
private fun CreateWorkerDialog(viewModel: AdminUsersViewModel, lang: AppLanguage, onClose: () -> Unit) {
    val error by viewModel.createError.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var fullName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    AdminDialog(
        title = stringResource(R.string.admin_users_createWorker),
        confirmLabel = stringResource(R.string.admin_users_createWorker),
        onConfirm = { viewModel.createWorker(fullName, phone, password, lang, onClose) },
        onDismiss = onClose,
        busy = busy,
    ) {
        Text(
            stringResource(R.string.admin_users_createWorkerHint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { ErrorBanner(it.asString()) }
        FormField(fullName, { fullName = it }, R.string.fields_fullName, required = true)
        FormField(phone, { phone = it }, R.string.fields_phone, required = true, ltr = true, placeholder = "77 12 34 56", keyboardType = KeyboardType.Phone)
        FormField(
            password,
            { password = it },
            R.string.fields_password,
            required = true,
            ltr = true,
            hint = R.string.fields_passwordHint,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
    }
}
