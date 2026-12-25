package com.xirfadnet.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.navigation.ApplicantsRoute
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.navigation.DashboardRoute
import com.xirfadnet.app.ui.navigation.MyApplicationsRoute
import com.xirfadnet.app.ui.navigation.MyTendersRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.ProfileEditRoute
import com.xirfadnet.app.ui.navigation.VerificationRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** Where tapping a notification leads (lib/notifications.ts notificationLink). */
sealed interface NotificationTarget {
    data class Applicants(val jobId: String) : NotificationTarget
    data object MyApplications : NotificationTarget
    data class Chat(val conversationId: String) : NotificationTarget
    data object ProfileEdit : NotificationTarget
    data object Dashboard : NotificationTarget
    data object Verification : NotificationTarget
    data object MyTenders : NotificationTarget
    data object Notifications : NotificationTarget
}

fun notificationTarget(n: AppNotification, role: Role?): NotificationTarget = when (n.type) {
    "application_new" -> n.value("job_id")?.let { NotificationTarget.Applicants(it) } ?: NotificationTarget.Notifications
    "application_status" -> NotificationTarget.MyApplications
    "message_new" -> n.value("conversation_id")?.let { NotificationTarget.Chat(it) } ?: NotificationTarget.Notifications
    "review_new" -> if (role == Role.Worker) NotificationTarget.ProfileEdit else NotificationTarget.Dashboard
    "verification_approved", "verification_rejected" -> NotificationTarget.Verification
    "tender_bid" -> NotificationTarget.MyTenders
    else -> NotificationTarget.Notifications
}

private fun Navigator.follow(target: NotificationTarget) = when (target) {
    is NotificationTarget.Applicants -> open(ApplicantsRoute(target.jobId))
    NotificationTarget.MyApplications -> open(MyApplicationsRoute)
    is NotificationTarget.Chat -> open(ChatRoute(target.conversationId))
    NotificationTarget.ProfileEdit -> open(ProfileEditRoute)
    NotificationTarget.Dashboard -> openTab(DashboardRoute)
    NotificationTarget.Verification -> open(VerificationRoute)
    NotificationTarget.MyTenders -> open(MyTendersRoute)
    NotificationTarget.Notifications -> Unit
}

/** The sentence for a notification (lib/notifications.ts notificationText). */
@Composable
fun notificationText(n: AppNotification): String {
    val someone = stringResource(R.string.common_someone)
    return when (n.type) {
        "application_new" -> stringResource(R.string.notif_applicationNew, n.value("job_title").orEmpty(), n.value("worker_name") ?: someone)
        "application_status" -> stringResource(R.string.notif_applicationStatus, n.value("job_title").orEmpty(), applicationStatusLabel(n.value("status")))
        "message_new" -> stringResource(R.string.notif_messageNew, n.value("sender_name") ?: someone)
        "review_new" -> stringResource(R.string.notif_reviewNew, n.value("job_title").orEmpty(), n.value("rating").orEmpty())
        "verification_approved" -> stringResource(R.string.notif_verificationApproved)
        "verification_rejected" -> n.value("reason")?.let { stringResource(R.string.notif_verificationRejectedReason, it) }
            ?: stringResource(R.string.notif_verificationRejected)
        "tender_bid" -> stringResource(R.string.notif_tenderBid, n.value("bidder_name") ?: someone, n.value("tender_title").orEmpty())
        else -> stringResource(R.string.notif_generic)
    }
}

@Composable
private fun applicationStatusLabel(status: String?): String =
    ApplicationStatus.entries.firstOrNull { it.name.equals(status, ignoreCase = true) }?.let { stringResource(it.label) } ?: status.orEmpty()

/** What happened for the user (Notifications.tsx): new ones stand out, and a tap opens what they are about. */
@Composable
fun NotificationsScreen(user: AuthState.SignedIn, nav: Navigator, viewModel: NotificationsViewModel = hiltViewModel()) {
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unread by viewModel.unread.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    PagedRows(
        notifications,
        key = { it.id },
        onRefresh = viewModel::refresh,
        onMore = viewModel::more,
        ruled = false,
        empty = { EmptyState(stringResource(R.string.notif_empty), icon = Lucide.BellOff, description = stringResource(R.string.notif_emptyText)) },
        header = {
            item("title") {
                PageHeader(stringResource(R.string.nav_notifications), Modifier.gutter()) {
                    if (unread) XnButton(stringResource(R.string.notif_markAllRead), viewModel::readAll, kind = ButtonKind.Outline, icon = Lucide.CheckCheck)
                }
            }
        },
    ) { n ->
        NotificationRow(
            n,
            onOpen = {
                viewModel.read(n)
                nav.follow(notificationTarget(n, user.profile?.role))
            },
            onDelete = { viewModel.delete(n) },
        )
    }
}

@Composable
private fun NotificationRow(n: AppNotification, onOpen: () -> Unit, onDelete: () -> Unit) {
    val c = siteColors
    val type = MaterialTheme.typography
    val unread = n.readAt == null
    Row(
        Modifier
            .padding(start = PageGutter, end = PageGutter, bottom = 8.dp)
            .fillMaxWidth()
            .then(if (unread) Modifier.background(c.muted) else Modifier)
            .clickable(role = SemanticsRole.Button, onClick = onOpen)
            .drawBehind {
                val line = 3.dp.toPx()
                if (unread) drawRect(c.primary, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - line else 0f, 0f), Size(line, size.height))
            }
            .padding(start = 19.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).background(if (unread) c.secondary else c.muted, MaterialTheme.shapes.large), contentAlignment = Alignment.Center) {
            Icon(Lucide.Bell, contentDescription = null, Modifier.size(20.dp), tint = if (unread) c.primary else c.mutedText)
        }
        Column(Modifier.weight(1f)) {
            Text(notificationText(n), style = if (unread) type.labelLarge else type.bodyMedium)
            TimeText(Formatters.timeAgo(n.createdAt, currentLanguage()))
        }
        XnIconButton(Lucide.Trash, stringResource(R.string.common_delete), onDelete, iconSize = 16.dp, room = 40.dp)
    }
}
