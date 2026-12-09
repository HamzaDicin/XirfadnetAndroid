package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.ManagedBid
import com.xirfadnet.app.data.model.ManagedTender
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.VerifiedIcon
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.navigation.TenderManageRoute
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class QuoteSort { Newest, Cheapest }

/** TenderManage.tsx sort: newest first, or the cheapest quote first. */
fun sortQuotes(bids: List<ManagedBid>, sort: QuoteSort): List<ManagedBid> = when (sort) {
    QuoteSort.Newest -> bids.sortedByDescending { it.createdAt }
    QuoteSort.Cheapest -> bids.sortedBy { it.amount }
}

@HiltViewModel
class TenderManageViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: TenderRepository,
    private val saved: SavedTendersStore,
    reference: ReferenceRepository,
) : ViewModel() {
    val token: String = handle.toRoute<TenderManageRoute>().token
    private val _data = MutableStateFlow<Loadable<ManagedTender?>>(Loadable.Loading)
    val data: StateFlow<Loadable<ManagedTender?>> = _data.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())
    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 2)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()
    private val _deleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits once the tender is deleted: the screen goes back to the tenders list. */
    val deleted: SharedFlow<Unit> = _deleted.asSharedFlow()

    init {
        refresh(showLoading = true)
    }

    /** Also called every minute while the screen is visible (refetchInterval: 60 000). */
    fun refresh(showLoading: Boolean = false) {
        viewModelScope.launch {
            if (showLoading) _data.value = Loadable.Loading
            when (val r = repository.byToken(token)) {
                is AppResult.Success -> {
                    _data.value = Loadable.Ready(r.value)
                    // re-save the link so it shows under "My tenders" on this device
                    r.value?.tender?.let { saved.save(SavedTender(it.id, token, it.title, it.createdAt)) }
                }
                // a failed background refresh keeps what is on screen
                is AppResult.Failure -> if (showLoading || _data.value !is Loadable.Ready) _data.value = Loadable.Failed(r.error)
            }
        }
    }

    fun setStatus(status: TenderStatus) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            when (val r = repository.setStatus(token, status)) {
                is AppResult.Success -> {
                    _messages.emit(Txt.tenders_statusChanged(UiText.Res(statusLabel(status))))
                    refresh()
                }
                is AppResult.Failure -> _messages.emit(r.error.message)
            }
            _busy.value = false
        }
    }

    fun delete() {
        val id = ((_data.value as? Loadable.Ready)?.value)?.tender?.id ?: return
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            when (val r = repository.delete(token)) {
                is AppResult.Success -> {
                    saved.forget(id)
                    _messages.emit(UiText.Res(R.string.tenders_deleted))
                    _deleted.emit(Unit)
                }
                is AppResult.Failure -> _messages.emit(r.error.message)
            }
            _busy.value = false
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

fun statusLabel(status: TenderStatus): Int = when (status) {
    TenderStatus.Open -> R.string.tenderStatus_open
    TenderStatus.Awarded -> R.string.tenderStatus_awarded
    TenderStatus.Closed -> R.string.tenderStatus_closed
}

data class TenderManageActions(
    val viewPublic: (String) -> Unit,
    val worker: (String) -> Unit,
    val backToList: () -> Unit,
    val message: (String) -> Unit,
)

private const val REFRESH_MS = 60_000L

/** TenderManage.tsx: the poster's private page, opened with the management link. */
@Composable
fun TenderManageScreen(actions: TenderManageActions, viewModel: TenderManageViewModel = hiltViewModel()) {
    val data by viewModel.data.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    LaunchedEffect(viewModel) { viewModel.deleted.collect { actions.backToList() } }
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(REFRESH_MS)
                viewModel.refresh()
            }
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (val d = data) {
            Loadable.Loading -> {
                SkeletonBox(Modifier.fillMaxWidth().height(140.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
            }
            is Loadable.Failed -> ErrorState({ viewModel.refresh(showLoading = true) }, error = d.error)
            is Loadable.Ready -> {
                val m = d.value
                if (m == null) {
                    EmptyState(stringResource(R.string.tenders_manageInvalid), icon = Icons.Outlined.Key, action = {
                        Button(onClick = actions.backToList) { Text(stringResource(R.string.tenders_backToList)) }
                    })
                } else {
                    Manage(m, ref, busy, viewModel, actions)
                }
            }
        }
    }
}

@Composable
private fun Manage(m: ManagedTender, ref: ReferenceData, busy: Boolean, viewModel: TenderManageViewModel, actions: TenderManageActions) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(QuoteSort.Newest) }
    InfoBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.tenders_managePrivate), style = MaterialTheme.typography.bodyMedium)
        }
    }
    TenderHeader(m, ref, busy, viewModel, actions) { confirmDelete = true }
    val bids = sortQuotes(m.bids, sort)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(pluralStringResource(R.plurals.tenders_quotesCount, bids.size, bids.size), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
        if (bids.size > 1) {
            QuoteSort.entries.forEach { s ->
                FilterChip(
                    selected = sort == s,
                    onClick = { sort = s },
                    label = { Text(stringResource(if (s == QuoteSort.Newest) R.string.tenders_sort_newest else R.string.tenders_sort_cheapest)) },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
    if (bids.isEmpty()) {
        EmptyState(stringResource(R.string.tenders_noQuotes), icon = Icons.Outlined.Description, description = stringResource(R.string.tenders_noQuotesText))
    } else {
        bids.forEach { BidCard(it, m.tender.title, ref, actions) }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.tenders_deleteTitle),
            text = stringResource(R.string.tenders_deleteText),
            confirmLabel = stringResource(R.string.common_delete),
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false },
            destructive = true,
            busy = busy,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TenderHeader(
    m: ManagedTender,
    ref: ReferenceData,
    busy: Boolean,
    viewModel: TenderManageViewModel,
    actions: TenderManageActions,
    onDelete: () -> Unit,
) {
    val x = m.tender
    val lang = currentLanguage()
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TenderStatusBadge(x.status)
            if (!x.isApproved) Pill(stringResource(R.string.jobs_pendingApproval), Tone.Accent)
        }
        Spacer(Modifier.height(8.dp))
        Text(x.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        val parts = listOfNotNull(
            budgetText(x.budgetMin, x.budgetMax, lang),
            ref.locationName(x.locationId, lang).takeIf { it.isNotEmpty() },
            x.deadline?.let { Txt.tenders_deadlineShort(Formatters.date(it, lang)).resolve(context) },
        )
        Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!x.isApproved) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.tenders_pendingNote),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(extra.accent.copy(alpha = 0.1f)).padding(12.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (x.isApproved) {
                OutlinedButton(onClick = { actions.viewPublic(x.id) }) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tenders_viewPublic), modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (x.status == TenderStatus.Open) {
                Button(
                    onClick = { viewModel.setStatus(TenderStatus.Awarded) },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = Color.White),
                ) {
                    Icon(Icons.Outlined.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tenders_markAwarded), modifier = Modifier.padding(start = 6.dp))
                }
                OutlinedButton(onClick = { viewModel.setStatus(TenderStatus.Closed) }, enabled = !busy) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tenders_close), modifier = Modifier.padding(start = 6.dp))
                }
            } else {
                OutlinedButton(onClick = { viewModel.setStatus(TenderStatus.Open) }, enabled = !busy) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.tenders_reopen), modifier = Modifier.padding(start = 6.dp))
                }
            }
            TextButton(onClick = onDelete, enabled = !busy) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BidCard(b: ManagedBid, title: String, ref: ReferenceData, actions: TenderManageActions) {
    val lang = currentLanguage()
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val isWorker = b.role == Role.Worker
    XnCard(padding = 16.dp, onClick = if (isWorker) ({ actions.worker(b.bidderId) }) else null) {
        Row(verticalAlignment = Alignment.Top) {
            Avatar(b.avatarUrl, b.displayName, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(b.displayName, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterVertically))
                    if (b.isVerified) VerifiedIcon(Modifier.align(Alignment.CenterVertically))
                    Pill(
                        if (isWorker) ref.tradeName(b.mainTradeId, lang).ifEmpty { stringResource(R.string.roles_worker) }
                        else stringResource(R.string.employerType_company),
                        Tone.Muted,
                    )
                }
                if (isWorker) RatingStars(b.avgRating ?: 0.0, lang, count = b.reviewCount ?: 0)
                Text(money(b.amount, lang), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary)
                b.durationDays?.let { days ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(pluralStringResource(R.plurals.duration_days, days, days), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                    }
                }
                if (b.message.isNotBlank()) {
                    Text(
                        b.message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)).padding(10.dp),
                    )
                }
                Text(Formatters.timeAgo(b.createdAt, lang), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            b.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                OutlinedButton(onClick = { Intents.dial(context, phone) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(phone, style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr), modifier = Modifier.padding(start = 6.dp))
                }
            }
            b.whatsappNumber?.let { wa ->
                val text = Txt.tenders_waBidder(title).resolve(context)
                Button(
                    onClick = { Intents.open(context, whatsappLink(wa, text).toUri()) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = Color.White),
                ) { Text(stringResource(R.string.app_whatsapp)) }
            }
        }
    }
}
