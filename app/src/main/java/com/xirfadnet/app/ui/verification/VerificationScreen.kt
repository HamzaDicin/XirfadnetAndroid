package com.xirfadnet.app.ui.verification

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.DocStatusBadge
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FileField
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagePadding
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.ScrollPage
import com.xirfadnet.app.ui.components.SectionTitle
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.components.label
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

/** Users send documents that show who they are, and see what became of them (Verification.tsx). */
@Composable
fun VerificationScreen(nav: Navigator, viewModel: VerificationViewModel = hiltViewModel()) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val verified by viewModel.verified.collectAsStateWithLifecycle()
    var delete by rememberSaveable { mutableStateOf<String?>(null) }
    ShowToasts(viewModel.messages, nav::say)
    ScrollPage(documents.loading, viewModel::refresh, padding = PagePadding) {
        Column(Modifier.gutter()) {
            PageHeader(stringResource(R.string.verification_title), description = stringResource(R.string.verification_subtitle))
            if (verified) VerifiedNote(Modifier.padding(bottom = 24.dp))
            DocumentCard(viewModel)
            SectionTitle(
                stringResource(R.string.verification_myDocs), Modifier.padding(top = 32.dp, bottom = 12.dp), MaterialTheme.typography.titleLarge,
            )
            MyDocuments(documents, viewModel::refresh) { delete = it.id }
        }
    }
    documents.value?.find { it.id == delete }?.let { document ->
        ConfirmDialog(
            stringResource(R.string.app_deleteDocument), stringResource(document.kind.label), stringResource(R.string.common_delete),
            onConfirm = {
                delete = null
                viewModel.delete(document)
            },
            onDismiss = { delete = null }, destructive = true,
        )
    }
}

@Composable
private fun VerifiedNote(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().border(1.dp, siteColors.border, MaterialTheme.shapes.medium).padding(20.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Icon(Lucide.BadgeCheck, contentDescription = null, tint = siteColors.success, modifier = Modifier.size(24.dp))
    Text(stringResource(R.string.verification_verified), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
}

/** What the user is about to send. */
@Composable
private fun DocumentCard(viewModel: VerificationViewModel) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    TitledCard(
        stringResource(R.string.verification_uploadTitle), subtitle = stringResource(R.string.verification_uploadDesc), icon = Lucide.ShieldCheck,
    ) {
        Picker(
            stringResource(R.string.verification_docType), viewModel.kinds.map { PickerOption(it, stringResource(it.label)) }, form.kind,
            viewModel::choose, Modifier.fillMaxWidth(), enabled = !sending,
        )
        FileField(R.string.verification_file, form.name, viewModel::choose, hint = R.string.verification_fileHint, enabled = !sending)
        FormField(form.note, viewModel::note, R.string.verification_note, enabled = !sending, last = true)
        XnButton(
            stringResource(R.string.verification_submit), viewModel::submit, kind = ButtonKind.Accent, icon = Lucide.Upload,
            loading = sending, enabled = form.file != null,
        )
        Text(stringResource(R.string.verification_privacy), style = MaterialTheme.typography.note, color = siteColors.mutedText)
    }
}

@Composable
private fun MyDocuments(documents: Loaded<List<VerificationDocument>>, onRetry: () -> Unit, onDelete: (VerificationDocument) -> Unit) {
    val rows = documents.value
    if (rows == null) {
        if (documents.error != null && !documents.loading) ErrorState(onRetry, error = documents.error) else CardSkeletons(count = 2)
        return
    }
    documents.error?.let { RefreshFailed(it, onRetry, Modifier.padding(bottom = 16.dp)) }
    if (rows.isEmpty()) EmptyState(stringResource(R.string.verification_noDocs), icon = Lucide.FileText)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEach { document -> key(document.id) { DocumentRow(document) { onDelete(document) } } }
    }
}

@Composable
private fun DocumentRow(document: VerificationDocument, onDelete: () -> Unit) = XnCard(padding = 16.dp) {
    val quiet = siteColors.mutedText
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Lucide.FileText, contentDescription = null, tint = quiet, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column(Modifier.weight(1f)) {
            BadgeRow {
                Text(stringResource(document.kind.label), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                DocStatusBadge(document.status)
            }
            Text(
                dotted(Formatters.date(document.createdAt, currentLanguage()), document.note),
                style = MaterialTheme.typography.note, color = quiet,
            )
            document.rejectionReason?.takeIf { document.status == DocStatus.Rejected && it.isNotBlank() }?.let { reason ->
                Text(
                    stringResource(R.string.verification_reason, reason), Modifier.padding(top = 4.dp),
                    color = siteColors.danger, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        // The database lets nobody take back a document that was decided on
        if (document.status == DocStatus.Pending) XnIconButton(Lucide.Trash, stringResource(R.string.common_delete), onDelete, iconSize = 16.dp)
    }
}
