package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.Ltr
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.SearchField
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** All users (Users.tsx): one table, in which every user has two lines and their buttons on a phone. */
@Composable
fun AdminUsersScreen(nav: Navigator, viewModel: AdminUsersViewModel = hiltViewModel()) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val first = users.items.firstOrNull()?.id
    val last = users.items.lastOrNull()?.id
    PagedRows(
        users, AdminUser::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.admin_users_empty), icon = Lucide.Users) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") { Title(users.total, viewModel) }
            item("filters") { Filters(viewModel) }
        },
    ) { user ->
        Column(Modifier.gutter().tablePart(user.id == first, user.id == last, siteColors)) {
            if (user.id == first) TableHead()
            Hairline()
            UserRow(user) {
                val free = user.id !in busy
                if (user.role == Role.Worker) RowIcon(Lucide.ExternalLink, stringResource(R.string.common_view), { nav.open(WorkerDetailRoute(user.id)) })
                RowIcon(Lucide.Pencil, stringResource(R.string.common_edit), { viewModel.edit(user) }, enabled = free)
                if (user.role != Role.Admin) {
                    RowIcon(
                        Lucide.Ban, stringResource(if (user.isSuspended) R.string.admin_users_unsuspend else R.string.admin_users_suspend),
                        { viewModel.toggleSuspended(user) }, tint = if (user.isSuspended) siteColors.danger else Color.Unspecified, enabled = free,
                    )
                    RowIcon(Lucide.Trash, stringResource(R.string.common_delete), { deleting = user.id }, tint = siteColors.danger, enabled = free)
                }
            }
        }
    }
    users.items.firstOrNull { it.id == deleting }?.let { user ->
        ConfirmDelete(
            stringResource(R.string.admin_users_deleteTitle), stringResource(R.string.admin_users_deleteText, user.fullName.ifBlank { user.login }),
            onDelete = { viewModel.delete(user) }, onClose = { deleting = null },
        )
    }
    EditUserSheet(viewModel)
    NewWorkerSheet(viewModel)
}

@Composable
private fun Title(total: Long?, viewModel: AdminUsersViewModel) {
    val lang = currentLanguage()
    PageHeader(stringResource(R.string.admin_nav_users), Modifier.gutter(), counted(total, R.plurals.admin_users_subtitle)) {
        XnButton(
            stringResource(R.string.admin_users_createWorker), { viewModel.creating.open(NewWorker()) }, kind = ButtonKind.Accent, icon = Lucide.UserPlus,
        )
        ExportButton(viewModel.csv, { viewModel.export(lang) })
    }
}

@Composable
private fun Filters(viewModel: AdminUsersViewModel) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    Column(Modifier.gutter().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchField(query, viewModel::query, stringResource(R.string.admin_users_search), onSearch = viewModel::search)
        Picker(
            stringResource(R.string.account_role),
            listOf(PickerOption<Role?>(null, stringResource(R.string.admin_users_allRoles))) + Role.entries.map { PickerOption(it, stringResource(it.label)) },
            filter.role, viewModel::role, showLabel = false,
        )
    }
}

@Composable
private fun TableHead() {
    val c = siteColors
    Row(
        Modifier.fillMaxWidth().background(c.muted.copy(alpha = HEAD_ALPHA)).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val style = MaterialTheme.typography.labelMedium
        Text(stringResource(R.string.admin_users_user), style = style, color = c.mutedText)
        Text(stringResource(R.string.common_actions), style = style, color = c.mutedText)
    }
}

private const val HEAD_ALPHA = 0.6f
private const val SUSPENDED_ALPHA = 0.05f

@Composable
private fun UserRow(user: AdminUser, buttons: @Composable () -> Unit) {
    val c = siteColors
    val type = MaterialTheme.typography
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (user.isSuspended) c.danger.copy(alpha = SUSPENDED_ALPHA) else Color.Transparent)
            .padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(null, user.fullName.ifBlank { user.login }, 36.dp)
        Column(Modifier.weight(1f)) {
            Row(Modifier.padding(end = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                val name = user.fullName.ifBlank { stringResource(R.string.app_none) }
                UserText(name, type.bodyMedium.copy(fontWeight = FontWeight.Medium), Modifier.weight(1f, fill = false))
                if (user.isVerified) VerifiedIcon()
            }
            Box(Modifier.padding(end = 12.dp)) {
                Ltr { Text(user.login, color = c.mutedText, style = type.note, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlowRow(Modifier.weight(1f).padding(vertical = 4.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
                    Pill(stringResource(user.role.label), Tone.Muted)
                    if (user.isSuspended) Pill(stringResource(R.string.admin_users_suspendedBadge), Tone.Danger)
                }
                buttons()
            }
        }
    }
}
