package com.xirfadnet.app.ui.tenders

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.BidInput
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.TenderStatusBadge
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.budgetText
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.money
import com.xirfadnet.app.ui.components.whatsappLink
import com.xirfadnet.app.ui.jobs.Detail
import com.xirfadnet.app.ui.navigation.SiteUrls
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import com.xirfadnet.app.ui.report.ReportButton
import com.xirfadnet.app.ui.theme.LocalExtraColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The quote form as text fields hold it. */
data class QuoteForm(val amount: String = "", val days: String = "", val message: String = "") {
    /** null when the amount is missing or negative (tenders.amountRequired). */
    fun toInput(): BidInput? {
        val amt = amount.trim().toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return BidInput(amt, days.trim().toLongOrNull()?.coerceIn(1, Int.MAX_VALUE.toLong())?.toInt(), message.trim().take(TenderRules.QUOTE_MESSAGE_MAX))
    }

    companion object {
        fun of(bid: TenderBid?) = if (bid == null) QuoteForm() else QuoteForm(bid.amount.toString(), bid.durationDays?.toString().orEmpty(), bid.message)
    }
}

/** Who is looking: drives the contact card and the quote panel. */
data class TenderViewer(val userId: String? = null, val canBid: Boolean = false)

data class TenderDetailState(
    val tender: Loadable<TenderDetail?> = Loadable.Loading,
    val bidCount: Int = 0,
    val viewer: TenderViewer = TenderViewer(),
    val myBid: TenderBid? = null,
    val quote: QuoteForm = QuoteForm(),
    val busy: Boolean = false,
)

/** canBid of TenderDetail.tsx: not suspended, and a worker or a company. */
fun canBid(role: Role?, suspended: Boolean, employerType: EmployerType?): Boolean =
    !suspended && (role == Role.Worker || (role == Role.Employer && employerType == EmployerType.Company))

@HiltViewModel
class TenderDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: TenderRepository,
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    reference: ReferenceRepository,
    config: SupabaseConfig,
) : ViewModel() {
    val id: String = handle.toRoute<TenderDetailRoute>().id

    /** Public link of this tender for the share sheet (the website's /tenders/<id>). */
    val shareUrl: String = SiteUrls.tenderUrl(config.siteUrl, id)
    private val _state = MutableStateFlow(TenderDetailState())
    val state: StateFlow<TenderDetailState> = _state.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())
    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 2)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            auth.state.filterNot { it is AuthState.Loading }
                .map { it as? AuthState.SignedIn }
                .distinctUntilChanged { a, b -> a?.userId == b?.userId && a?.profile == b?.profile }
                .collect { load(it) }
        }
    }

    fun retry() {
        viewModelScope.launch { load(auth.state.value as? AuthState.SignedIn) }
    }

    private suspend fun load(user: AuthState.SignedIn?) = coroutineScope {
        _state.update { it.copy(tender = Loadable.Loading) }
        val tender = async { repository.tender(id, user != null) }
        val count = async { refreshCount() }
        val viewer = async { viewer(user) }
        val bid = async { if (user != null) (repository.myBid(id, user.userId) as? AppResult.Success)?.value else null }
        val v = viewer.await()
        val b = bid.await()
        count.await()
        _state.update { it.copy(tender = tender.await().toLoadable(), viewer = v, myBid = b, quote = QuoteForm.of(b)) }
    }

    private suspend fun viewer(user: AuthState.SignedIn?): TenderViewer {
        val p = user?.profile ?: return TenderViewer(user?.userId)
        val type = if (p.role == Role.Employer) (profiles.employer(user.userId) as? AppResult.Success)?.value?.employerType else null
        return TenderViewer(user.userId, canBid(p.role, p.isSuspended, type))
    }

    private suspend fun refreshCount() {
        (repository.bidCount(id) as? AppResult.Success)?.let { r -> _state.update { it.copy(bidCount = r.value) } }
    }

    fun editQuote(transform: (QuoteForm) -> QuoteForm) = _state.update { it.copy(quote = transform(it.quote)) }

    fun submitQuote() {
        val s = _state.value
        val uid = s.viewer.userId ?: return
        if (s.busy) return
        val input = s.quote.toInput()
        if (input == null) {
            _messages.tryEmit(UiText.Res(R.string.tenders_amountRequired))
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val r = repository.saveBid(id, uid, s.myBid?.id, input)) {
                is AppResult.Success -> {
                    _messages.emit(UiText.Res(if (s.myBid != null) R.string.tenders_quoteUpdated else R.string.tenders_quoteSent))
                    reloadBid(uid)
                }
                is AppResult.Failure -> _messages.emit(r.error.message)
            }
            _state.update { it.copy(busy = false) }
        }
    }

    fun withdrawQuote() {
        val s = _state.value
        val uid = s.viewer.userId ?: return
        val bid = s.myBid ?: return
        if (s.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            when (val r = repository.withdrawBid(bid.id)) {
                is AppResult.Success -> {
                    _messages.emit(UiText.Res(R.string.tenders_quoteWithdrawn))
                    reloadBid(uid)
                }
                is AppResult.Failure -> _messages.emit(r.error.message)
            }
            _state.update { it.copy(busy = false) }
        }
    }

    private suspend fun reloadBid(uid: String) {
        val b = (repository.myBid(id, uid) as? AppResult.Success)?.value
        _state.update { it.copy(myBid = b, quote = QuoteForm.of(b)) }
        refreshCount()
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

data class TenderDetailActions(
    val backToList: () -> Unit,
    val login: () -> Unit,
    val signupWorker: () -> Unit,
    val reported: () -> Unit,
    val manageMine: () -> Unit,
    val message: (String) -> Unit,
)

/** TenderDetail.tsx */
@Composable
fun TenderDetailScreen(actions: TenderDetailActions, viewModel: TenderDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.messages.collect { actions.message(it.resolve(context)) } }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        when (val t = state.tender) {
            Loadable.Loading -> {
                SkeletonBox(Modifier.fillMaxWidth(0.66f).height(28.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(200.dp))
            }
            is Loadable.Failed -> ErrorState(viewModel::retry, error = t.error)
            is Loadable.Ready -> {
                val x = t.value
                if (x == null) {
                    EmptyState(stringResource(R.string.tenders_notFound), icon = Icons.Outlined.Description, action = {
                        Button(onClick = actions.backToList) { Text(stringResource(R.string.tenders_backToList)) }
                    })
                } else {
                    TenderContent(x, state, ref, viewModel.shareUrl, actions)
                    ContactCard(x, state.viewer.userId != null)
                    QuotePanel(x, state, viewModel, actions)
                }
            }
        }
    }
}

@Composable
private fun TenderContent(x: TenderDetail, state: TenderDetailState, ref: ReferenceData, shareUrl: String, actions: TenderDetailActions) {
    val lang = currentLanguage()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.app_share)
    val isOwner = state.viewer.userId != null && x.createdBy == state.viewer.userId
    XnCard(padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TenderStatusBadge(x.status)
            Text(pluralStringResource(R.plurals.tenders_quotesCount, state.bidCount, state.bidCount), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!x.isApproved) {
                Text("· " + stringResource(R.string.jobs_pendingApproval), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(x.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.jobs_posted, Formatters.timeAgo(x.createdAt, lang)), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Detail(Icons.Outlined.Payments, stringResource(R.string.tenders_budget), budgetText(x.budgetMin, x.budgetMax, lang))
            Detail(Icons.Outlined.Place, stringResource(R.string.jobs_location), ref.locationName(x.locationId, lang).ifEmpty { "—" })
            Detail(Icons.Outlined.Build, stringResource(R.string.tenders_fTrade), ref.tradeName(x.tradeId,
                lang).ifEmpty { stringResource(R.string.tenders_anyTrade) })
            Detail(Icons.Outlined.CalendarMonth, stringResource(R.string.tenders_fDeadline),
                x.deadline?.let { Formatters.date(it, lang) } ?: stringResource(R.string.jobs_flexible))
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.jobs_description), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(6.dp))
        Text(x.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { Intents.share(context, x.title, shareUrl, shareTitle) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(shareTitle, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.weight(1f))
            if (!isOwner) ReportButton(ReportTarget.Tender, x.id, state.viewer.userId != null, actions.login, actions.reported)
        }
    }
}

/** The poster's name for everyone; phone, e-mail and WhatsApp only for signed-in users. */
@Composable
private fun ContactCard(x: TenderDetail, signedIn: Boolean) {
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    XnCard(padding = 20.dp) {
        Text(stringResource(R.string.tenders_postedBy).uppercase(), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(x.contactName, fontWeight = FontWeight.SemiBold)
        }
        if (!signedIn) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.tenders_loginForContact), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@XnCard
        }
        x.contactPhone?.takeIf { it.isNotBlank() }?.let { phone ->
            TextButton(onClick = { Intents.dial(context, phone) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(phone, modifier = Modifier.padding(start = 8.dp), style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr))
            }
        }
        x.contactEmail?.takeIf { it.isNotBlank() }?.let { email ->
            TextButton(onClick = { Intents.email(context, email) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(email, modifier = Modifier.padding(start = 8.dp), style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr))
            }
        }
        x.whatsappNumber?.let { wa ->
            val text = Txt.tenders_waText(x.title).resolve(context)
            Button(
                onClick = { Intents.open(context, whatsappLink(wa, text).toUri()) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = extra.success, contentColor = Color.White),
            ) { Text(stringResource(R.string.app_whatsapp)) }
        }
    }
}

@Composable
private fun QuotePanel(x: TenderDetail, state: TenderDetailState, viewModel: TenderDetailViewModel, actions: TenderDetailActions) {
    val extra = LocalExtraColors.current
    val viewer = state.viewer
    val muted: @Composable (Int) -> Unit = { res ->
        XnCard(padding = 20.dp) { Text(stringResource(res), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    when {
        viewer.userId != null && x.createdBy == viewer.userId -> XnCard(padding = 20.dp) {
            Text(stringResource(R.string.tenders_yourTender), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Button(onClick = actions.manageMine, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.tenders_manageMine)) }
        }
        x.status != TenderStatus.Open -> muted(R.string.tenders_notOpen)
        viewer.userId == null -> XnCard(padding = 20.dp) {
            Text(stringResource(R.string.tenders_loginToQuote), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = actions.signupWorker,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
            ) { Text(stringResource(R.string.nav_signup)) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = actions.login, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_login)) }
        }
        !viewer.canBid -> muted(R.string.tenders_cannotQuote)
        else -> QuoteCard(state, viewModel)
    }
}

@Composable
private fun QuoteCard(state: TenderDetailState, viewModel: TenderDetailViewModel) {
    val lang = currentLanguage()
    val context = LocalContext.current
    val extra = LocalExtraColors.current
    val bid = state.myBid
    val q = state.quote
    XnCard(padding = 20.dp) {
        Text(stringResource(if (bid != null) R.string.tenders_yourQuote else R.string.tenders_sendQuote), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(12.dp))
        if (bid != null) {
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(extra.success.copy(alpha = 0.1f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = extra.success, modifier = Modifier.size(20.dp))
                Text(
                    Txt.tenders_quoteSentOn(Formatters.date(bid.createdAt, lang)).resolve(context) + " · " + money(bid.amount, lang),
                    color = extra.success,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        FormField(q.amount, { v -> viewModel.editQuote { it.copy(amount = v.filter(Char::isDigit)) } }, R.string.tenders_amount, ltr = true,
            keyboardType = KeyboardType.Number)
        FormField(q.days, { v -> viewModel.editQuote { it.copy(days = v.filter(Char::isDigit)) } }, R.string.tenders_durationDays, ltr = true,
            keyboardType = KeyboardType.Number)
        FormField(q.message, { v -> viewModel.editQuote { it.copy(message = v.take(TenderRules.QUOTE_MESSAGE_MAX)) } }, R.string.tenders_quoteMessage,
            placeholder = stringResource(R.string.tenders_quotePlaceholder), singleLine = false)
        Spacer(Modifier.height(4.dp))
        LoadingButton(
            stringResource(if (bid != null) R.string.tenders_updateQuote else R.string.tenders_sendQuote),
            onClick = viewModel::submitQuote,
            loading = state.busy,
            accent = true,
        )
        if (bid != null) {
            TextButton(onClick = viewModel::withdrawQuote, enabled = !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.tenders_withdrawQuote), color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.tenders_quotePrivacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
