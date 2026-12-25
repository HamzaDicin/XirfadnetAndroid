package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.ContactMessage
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.Ltr
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** What was written to the contact form (Inbox.tsx). */
@Composable
fun AdminInboxScreen(nav: Navigator, viewModel: AdminInboxViewModel = hiltViewModel()) {
    val inbox by viewModel.inbox.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    PagedRows(
        inbox, ContactMessage::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.admin_inbox_empty), icon = Lucide.Inbox) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") {
                PageHeader(stringResource(R.string.admin_nav_inbox), Modifier.gutter(), stringResource(R.string.admin_inbox_subtitle))
            }
        },
    ) { message ->
        RowCard(marked = !message.isRead) {
            MessageFacts(message)
            ButtonsRow(Modifier.padding(top = 12.dp), gap = 8.dp) {
                val free = message.id !in busy
                SmallButton(
                    stringResource(if (message.isRead) R.string.admin_inbox_markUnread else R.string.admin_inbox_markRead),
                    { viewModel.toggleRead(message) }, enabled = free,
                )
                XnButton(
                    stringResource(R.string.common_delete), { deleting = message.id }, kind = ButtonKind.Ghost, size = ButtonSize.Small,
                    icon = Lucide.Trash, iconTint = siteColors.danger, enabled = free,
                )
            }
        }
    }
    inbox.items.firstOrNull { it.id == deleting }?.let { message ->
        ConfirmDelete(
            stringResource(R.string.app_adminDeleteMessageTitle), stringResource(R.string.app_adminDeleteMessageText, message.name),
            onDelete = { viewModel.delete(message) }, onClose = { deleting = null },
        )
    }
}

@Composable
private fun MessageFacts(message: ContactMessage) {
    val context = LocalContext.current
    BadgeRow {
        UserText(message.name, MaterialTheme.typography.titleSmall)
        if (!message.isRead) Pill(stringResource(R.string.admin_inbox_new), Tone.Accent)
        TimeText(Formatters.dateTime(message.createdAt, currentLanguage()))
    }
    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(4.dp)) {
        // Who signed up with a phone number has an address that nobody reads
        val account = PhoneAccount.phoneOfAccount(message.email)
        val phone = message.phone?.takeIf { it.isNotBlank() } ?: account
        if (account == null && message.email.isNotBlank()) ContactLink(Lucide.Mail, message.email) { Intents.email(context, message.email) }
        if (phone != null) ContactLink(Lucide.Phone, phone) { Intents.dial(context, phone) }
    }
    UserText(message.message, MaterialTheme.typography.bodyMedium, Modifier.padding(top = 8.dp))
}

@Composable
private fun ContactLink(icon: ImageVector, text: String, onClick: () -> Unit) = Ltr {
    Row(
        Modifier.clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(16.dp), tint = siteColors.mutedText)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText)
    }
}
