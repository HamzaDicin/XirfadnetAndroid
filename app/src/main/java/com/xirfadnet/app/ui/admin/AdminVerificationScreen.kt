package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.AdminDocument
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.DialogButtons
import com.xirfadnet.app.ui.components.DocStatusBadge
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorBanner
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** Identity papers and certificates that wait for a decision (VerificationQueue.tsx). */
@Composable
fun AdminVerificationScreen(nav: Navigator, viewModel: AdminVerificationViewModel = hiltViewModel()) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    PagedRows(
        documents, AdminDocument::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.admin_verification_empty), icon = Lucide.FileCheck) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") {
                PageHeader(stringResource(R.string.admin_nav_verification), Modifier.gutter(), stringResource(R.string.admin_verification_subtitle))
            }
            item("tabs") {
                ListTabs(DocStatus.entries.map { PickerOption(it, stringResource(AdminLabels.docStatus(it))) }, tab, viewModel::select)
            }
        },
    ) { document ->
        RowCard {
            DocumentFacts(document, nav)
            ButtonsRow(Modifier.padding(top = 12.dp), gap = 8.dp) {
                val free = document.id !in busy
                DocStatusBadge(document.status)
                SmallButton(stringResource(R.string.admin_verification_view), { viewModel.view(document) }, Lucide.Eye)
                if (document.status != DocStatus.Approved) {
                    ApproveButton({ viewModel.approve(document) }, free, R.string.admin_verification_approve)
                }
                if (document.status != DocStatus.Rejected) {
                    val color = siteColors.danger
                    SmallButton(stringResource(R.string.admin_verification_reject), { viewModel.reject(document) }, Lucide.Close, color, free)
                }
            }
        }
    }
    RejectSheet(viewModel)
    DocumentPreview(viewModel)
    OpenElsewhere(viewModel)
}

/** Whose document it is, what it is, and what was said about it. */
@Composable
private fun DocumentFacts(document: AdminDocument, nav: Navigator) {
    val type = MaterialTheme.typography
    val quiet = siteColors.mutedText
    val user = document.user
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(user?.avatarUrl, user?.fullName.orEmpty(), 40.dp)
        Column(Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val page = user?.takeIf { it.role == Role.Worker }?.let { WorkerDetailRoute(it.id) }
                NameLink(user?.fullName.orEmpty(), type.titleSmall, page, nav, Modifier.alignByBaseline())
                user?.let { Text(stringResource(it.role.label), Modifier.alignByBaseline(), quiet, style = type.note) }
            }
            Text(
                dotted(stringResource(document.kind.label), Formatters.date(document.createdAt, currentLanguage())),
                style = type.bodyMedium, color = quiet,
            )
            document.note?.takeIf { it.isNotBlank() }?.let { UserText(it, type.bodyMedium) }
            document.rejectionReason?.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.verification_reason, it), style = type.bodyMedium, color = siteColors.danger)
            }
        }
    }
}

/** Why a document is not accepted: the user reads it. */
@Composable
private fun RejectSheet(viewModel: AdminVerificationViewModel) {
    val state by viewModel.rejecting.state.collectAsStateWithLifecycle()
    val reason = state.form?.reason ?: return
    XnSheet(
        stringResource(R.string.admin_verification_rejectTitle), viewModel.rejecting::close,
        description = stringResource(R.string.admin_verification_rejectDesc), busy = state.sending,
        footer = { close ->
            DialogButtons(
                stringResource(R.string.admin_verification_reject), viewModel::sendRejection, close,
                kind = ButtonKind.Danger, busy = state.sending, enabled = RejectRules.valid(reason),
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FormField(
                reason, { v -> viewModel.rejecting.edit { it.copy(reason = v.take(RejectRules.MAX)) } }, R.string.admin_verification_reason,
                singleLine = false, rows = 2,
            )
            state.error?.let { ErrorBanner(it.asString()) }
        }
    }
}

/** Hands the link to a document over to another app as soon as the server gave one. */
@Composable
private fun OpenElsewhere(viewModel: AdminVerificationViewModel) {
    val link by viewModel.link.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(link) {
        link?.let {
            Intents.open(context, it.toUri())
            viewModel.linkOpened()
        }
    }
}
