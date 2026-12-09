package com.xirfadnet.app.ui.admin

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.AdminDocument
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.DocStatusBadge
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.jobs.PageTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the preview shows: the pages of a PDF or the image, decoded on a background thread. */
sealed interface Preview {
    data object Loading : Preview
    data class Pages(val pages: List<ImageBitmap>) : Preview
    data object Unsupported : Preview
}

data class VerificationState(
    val tab: DocStatus = DocStatus.Pending,
    val docs: Loadable<List<AdminDocument>> = Loadable.Loading,
    val preview: Pair<AdminDocument, Preview>? = null,
)

/** Rejection reason rules of the website: 3 to 300 characters. */
object RejectRules {
    const val MIN = 3
    const val MAX = 300

    fun valid(reason: String): Boolean = reason.trim().length in MIN..MAX
}

@HiltViewModel
class AdminVerificationViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: AdminRepository,
    @ApplicationContext context: Context,
) : AdminViewModel(auth) {
    /** Where PdfRenderer reads the downloaded file from; deleted once rendered. */
    private val cacheFile = File(context.cacheDir, "preview.pdf")

    private val _state = MutableStateFlow(VerificationState())
    val state: StateFlow<VerificationState> = _state.asStateFlow()
    private val _opened = MutableStateFlow<String?>(null)

    /** A signed link (2 minutes) for "open in another app". */
    val opened: StateFlow<String?> = _opened.asStateFlow()

    init {
        load()
    }

    fun tab(tab: DocStatus) {
        _state.update { it.copy(tab = tab) }
        load()
    }

    fun load() {
        val tab = _state.value.tab
        viewModelScope.launch {
            _state.update { it.copy(docs = Loadable.Loading) }
            _state.update { it.copy(docs = repository.documents(tab).toLoadable()) }
        }
    }

    fun preview(doc: AdminDocument, maxSide: Int) {
        _state.update { it.copy(preview = doc to Preview.Loading) }
        viewModelScope.launch {
            when (val r = repository.download(doc.filePath)) {
                is AppResult.Failure -> {
                    _state.update { it.copy(preview = null) }
                    show(r.error.message)
                }
                is AppResult.Success -> {
                    val pages = withContext(Dispatchers.Default) { decode(r.value, doc.isPdf, maxSide, cacheFile) }
                    _state.update { s -> if (s.preview?.first?.id == doc.id) s.copy(preview = doc to pages) else s }
                }
            }
        }
    }

    fun closePreview() = _state.update { it.copy(preview = null) }

    fun openExternally(doc: AdminDocument) {
        viewModelScope.launch {
            when (val r = repository.signedUrl(doc.filePath)) {
                is AppResult.Success -> _opened.value = r.value
                is AppResult.Failure -> show(r.error.message)
            }
        }
    }

    fun openedHandled() {
        _opened.value = null
    }

    fun approve(doc: AdminDocument) = act(UiText.Res(R.string.admin_verification_approvedToast), ::load) { repository.decide(doc.id, true, null) }

    fun reject(doc: AdminDocument, reason: String, done: () -> Unit) {
        if (!RejectRules.valid(reason)) return
        act(UiText.Res(R.string.admin_verification_rejectedToast), { done(); load() }) { repository.decide(doc.id, false, reason.trim()) }
    }
}

private const val MAX_PDF_PAGES = 10

/** Decodes an image (downsampled to [maxSide]) or renders up to 10 PDF pages; Unsupported when neither works. */
private fun decode(bytes: ByteArray, pdf: Boolean, maxSide: Int, file: File): Preview = runCatching {
    if (pdf) {
        file.writeBytes(bytes)
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                val pages = (0 until minOf(renderer.pageCount, MAX_PDF_PAGES)).map { i ->
                    renderer.openPage(i).use { page ->
                        val scale = maxSide.toFloat() / maxOf(page.width, page.height)
                        val bmp = createBitmap((page.width * scale).toInt(), (page.height * scale).toInt())
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp.asImageBitmap()
                    }
                }
                file.delete()
                Preview.Pages(pages)
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        if (bmp == null) Preview.Unsupported else Preview.Pages(listOf(bmp.asImageBitmap()))
    }
}.getOrDefault(Preview.Unsupported)

data class AdminVerificationActions(val worker: (String) -> Unit, val message: (String) -> Unit)

/** VerificationQueue.tsx */
@Composable
fun AdminVerificationScreen(actions: AdminVerificationActions, viewModel: AdminVerificationViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val opened by viewModel.opened.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var rejecting by remember { mutableStateOf<AdminDocument?>(null) }
    AdminEvents(viewModel, actions.message)
    LaunchedEffect(opened) {
        opened?.let { url ->
            Intents.open(context, url.toUri())
            viewModel.openedHandled()
        }
    }
    val maxSide = LocalWindowInfo.current.containerSize.width
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(stringResource(R.string.admin_nav_verification), stringResource(R.string.admin_verification_subtitle))
        AdminTabs(DocStatus.entries.map { it to stringResource(AdminLabels.docStatus(it)) }, state.tab, viewModel::tab)
        when (val docs = state.docs) {
            Loadable.Loading -> CardSkeletons()
            is Loadable.Failed -> ErrorState(viewModel::load, error = docs.error)
            is Loadable.Ready -> if (docs.value.isEmpty()) {
                EmptyState(stringResource(R.string.admin_verification_empty), icon = Icons.Outlined.FactCheck)
            } else {
                docs.value.forEach { d ->
                    DocumentRow(
                        d,
                        busy,
                        onUser = { d.user?.takeIf { it.role == Role.Worker }?.let { actions.worker(it.id) } },
                        onView = { viewModel.preview(d, maxSide) },
                        onApprove = { viewModel.approve(d) },
                        onReject = { rejecting = d },
                    )
                }
            }
        }
    }
    state.preview?.let { (doc, preview) -> PreviewDialog(preview, onOpen = { viewModel.openExternally(doc) }, onClose = viewModel::closePreview) }
    rejecting?.let { d -> RejectDialog(busy, onReject = { reason -> viewModel.reject(d, reason) { rejecting = null } }, onClose = { rejecting = null }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentRow(d: AdminDocument, busy: Boolean, onUser: () -> Unit, onView: () -> Unit, onApprove: () -> Unit, onReject: () -> Unit) {
    val lang = currentLanguage()
    XnCard(padding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(d.user?.avatarUrl, d.user?.fullName ?: "?", 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val name = d.user?.fullName.orEmpty()
                        if (d.user?.role == Role.Worker) {
                            Text(name, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 4.dp))
                            AdminIconAction(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.common_view), onUser)
                        } else {
                            Text(name, fontWeight = FontWeight.SemiBold)
                        }
                        d.user?.let {
                            Text(stringResource(AdminLabels.role(it.role)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    Text(
                        stringResource(AdminLabels.docKind(d.kind)) + " · " + Formatters.date(d.createdAt, lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    d.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    d.rejectionReason?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            stringResource(R.string.verification_reason, it),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                DocStatusBadge(d.status)
                AdminAction(stringResource(R.string.admin_verification_view), onView, icon = Icons.Outlined.Visibility)
                if (d.status != DocStatus.Approved) AdminAction(
                    stringResource(R.string.admin_verification_approve),
                    onApprove,
                    ActionTone.Success,
                    Icons.Outlined.Check,
                    !busy,
                )
                if (d.status != DocStatus.Rejected) AdminAction(
                    stringResource(R.string.admin_verification_reject),
                    onReject,
                    ActionTone.Outline,
                    Icons.Outlined.Close,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewDialog(preview: Preview, onOpen: () -> Unit, onClose: () -> Unit) {
    val title = stringResource(R.string.admin_verification_view)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.common_close)) }
                    },
                    actions = {
                        IconButton(onClick = onOpen) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.app_adminOpenWith))
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                when (preview) {
                    Preview.Loading -> CircularProgressIndicator()
                    Preview.Unsupported -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.app_adminPreviewError))
                        OutlinedButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.app_adminOpenWith)) }
                    }
                    is Preview.Pages -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(preview.pages) { page ->
                            Image(page, contentDescription = title, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RejectDialog(busy: Boolean, onReject: (String) -> Unit, onClose: () -> Unit) {
    var reason by rememberSaveable { mutableStateOf("") }
    AdminDialog(
        title = stringResource(R.string.admin_verification_rejectTitle),
        confirmLabel = stringResource(R.string.admin_verification_reject),
        onConfirm = { onReject(reason) },
        onDismiss = onClose,
        busy = busy,
        confirmEnabled = RejectRules.valid(reason),
        destructive = true,
    ) {
        Text(stringResource(R.string.admin_verification_rejectDesc), style = MaterialTheme.typography.bodyMedium)
        FormField(reason, { if (it.length <= RejectRules.MAX) reason = it }, R.string.admin_verification_reason, singleLine = false)
    }
}
