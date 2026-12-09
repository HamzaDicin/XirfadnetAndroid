package com.xirfadnet.app.ui.verification

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.data.work.VerificationRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.DocStatusBadge
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.Picker
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import com.xirfadnet.app.ui.theme.LocalExtraColors
import com.xirfadnet.app.ui.work.SignedInViewModel
import androidx.compose.material3.OutlinedTextField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VerificationState(
    val kinds: List<DocKind> = emptyList(),
    val kind: DocKind = DocKind.Id,
    val file: Uri? = null,
    val fileName: String? = null,
    val note: String = "",
    val busy: Boolean = false,
    val verified: Boolean = false,
    val docs: Loadable<List<VerificationDocument>> = Loadable.Loading,
    val refreshing: Boolean = false,
)

@HiltViewModel
class VerificationViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: VerificationRepository,
    private val profiles: ProfileRepository,
    private val uploads: UploadRepository,
) : SignedInViewModel(auth) {
    private val _state = MutableStateFlow(VerificationState())
    val state: StateFlow<VerificationState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val u = user()
            // Employers: company registration or ID; workers: ID or certificate (Verification.tsx).
            val kinds = if (u.profile?.role == Role.Employer) listOf(DocKind.CompanyRegistration, DocKind.Id) else listOf(DocKind.Id, DocKind.Certificate)
            _state.update { it.copy(kinds = kinds, kind = kinds.first()) }
            loadVerified()
        }
        load()
    }

    private suspend fun loadVerified() {
        val u = user()
        val verified = when (u.profile?.role) {
            Role.Worker -> (profiles.worker(u.userId) as? AppResult.Success)?.value?.profile?.isVerified
            Role.Employer -> (profiles.employer(u.userId) as? AppResult.Success)?.value?.isVerified
            else -> null
        } ?: false
        _state.update { it.copy(verified = verified) }
    }

    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            _state.update { it.copy(refreshing = pull) }
            val docs = repository.mine(user().userId).toLoadable()
            _state.update { it.copy(docs = docs, refreshing = false) }
            if (pull) loadVerified()
        }
    }

    fun setKind(kind: DocKind) = _state.update { it.copy(kind = kind) }
    fun setNote(note: String) = _state.update { it.copy(note = note.take(NOTE_MAX)) }
    fun setFile(uri: Uri?) = _state.update { it.copy(file = uri, fileName = uri?.let(uploads::displayName)) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        val file = s.file ?: return show(UiText.Res(R.string.verification_chooseFile))
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val r = repository.submit(user().userId, s.kind, file, s.note)) {
                is AppResult.Success -> {
                    show(UiText.Res(R.string.verification_submitted))
                    _state.update { it.copy(file = null, fileName = null, note = "") }
                    load()
                    auth.refreshProfile()
                }
                is AppResult.Failure -> show(r.error.message)
            }
            _state.update { it.copy(busy = false) }
        }
    }

    fun delete(doc: VerificationDocument) {
        viewModelScope.launch {
            when (val r = repository.delete(doc)) {
                is AppResult.Success -> load()
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    private companion object {
        const val NOTE_MAX = 200
    }
}

@Composable
private fun kindLabel(kind: DocKind): String = stringResource(
    when (kind) {
        DocKind.Id -> R.string.docKind_id
        DocKind.Certificate -> R.string.docKind_certificate
        DocKind.CompanyRegistration -> R.string.docKind_company_registration
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationScreen(onMessage: (String) -> Unit, viewModel: VerificationViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.messages.collect { onMessage(it.resolve(context)) } }
    PullToRefreshBox(state.refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item { PageTitle(stringResource(R.string.verification_title), stringResource(R.string.verification_subtitle)) }
            if (state.verified) item { VerifiedBanner() }
            item { UploadCard(state, viewModel) }
            item {
                Text(stringResource(R.string.verification_myDocs), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp).semantics { heading() })
            }
            when (val d = state.docs) {
                Loadable.Loading -> item { CardSkeletons(count = 2) }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = d.error) }
                is Loadable.Ready -> if (d.value.isEmpty()) {
                    item { EmptyState(stringResource(R.string.verification_noDocs), icon = Icons.Outlined.Description) }
                } else {
                    items(d.value, key = { it.id }) { DocumentRow(it) { viewModel.delete(it) } }
                }
            }
        }
    }
}

@Composable
private fun VerifiedBanner() {
    val extra = LocalExtraColors.current
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(extra.success.copy(alpha = 0.1f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Verified, contentDescription = null, tint = extra.success, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.verification_verified), color = extra.success, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun UploadCard(state: VerificationState, viewModel: VerificationViewModel) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.setFile(uri) }
    XnCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.verification_uploadTitle), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp))
        }
        Text(stringResource(R.string.verification_uploadDesc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (state.kinds.isNotEmpty()) {
            Picker(stringResource(R.string.verification_docType), state.kinds.map { PickerOption(it, kindLabel(it)) }, state.kind, viewModel::setKind,
                Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.verification_file), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { launcher.launch(arrayOf("image/*", "application/pdf")) }) {
                Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.app_chooseFile), modifier = Modifier.padding(start = 6.dp))
            }
            if (state.file != null) {
                Text(state.fileName.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconButton(onClick = { viewModel.setFile(null) }) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.app_removeFile)) }
            }
        }
        Text(stringResource(R.string.verification_fileHint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.note,
            onValueChange = viewModel::setNote,
            label = { Text(stringResource(R.string.verification_note)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        LoadingButton(
            stringResource(R.string.verification_submit),
            onClick = viewModel::submit,
            loading = state.busy,
            accent = true,
            enabled = state.file != null,
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.verification_privacy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentRow(doc: VerificationDocument, onDelete: () -> Unit) {
    val lang = currentLanguage()
    XnCard {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(kindLabel(doc.kind), fontWeight = FontWeight.Medium)
                    DocStatusBadge(doc.status)
                }
                Text(
                    Formatters.date(doc.createdAt, lang) + (doc.note?.takeIf(String::isNotBlank)?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (doc.status == DocStatus.Rejected && !doc.rejectionReason.isNullOrBlank()) {
                    Text(stringResource(R.string.verification_reason, doc.rejectionReason), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (doc.status == DocStatus.Pending) {
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.common_delete)) }
            }
        }
    }
}
