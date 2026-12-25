package com.xirfadnet.app.ui.tenders

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.load.map
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.toDetail
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.navigation.SiteUrls
import com.xirfadnet.app.ui.navigation.TenderDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** Whether whoever reads the page may send a quote, and the one they have sent. */
data class Bidder(val allowed: Boolean, val quote: TenderBid? = null)

/** What is being done with the quote. */
enum class QuoteStep { Send, Withdraw }

/** What is typed into the quote. As long as that is nothing, the form shows the quote that was sent. */
@Serializable
data class QuoteDraft(val form: QuoteForm? = null, /** From then on what is wrong is marked. */ val tried: Boolean = false) {
    fun shown(quote: TenderBid?): QuoteForm = form ?: quote?.let(QuoteForm::of) ?: QuoteForm()

    fun errors(quote: TenderBid?): Map<String, Int> = if (tried) shown(quote).validate() else emptyMap()
}

/** One tender, how to reach who posted it, and the reader's own quote (TenderDetail.tsx). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TenderDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: TenderRepository,
    private val profiles: ProfileRepository,
    private val tools: PageTools,
    seen: Seen,
    config: SupabaseConfig,
) : ViewModel() {
    val id: String = handle.toRoute<TenderDetailRoute>().id
    val shareUrl: String = SiteUrls.tenderUrl(config.siteUrl, id)
    val auth: StateFlow<AuthState> = tools.auth.state
    val reference: StateFlow<ReferenceData> = tools.reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())
    private val first = seen.tenders[id]?.toDetail()

    /** Contact details are only given to people who are logged in: the tender is loaded again when somebody is, or is not any more. */
    private val page: StateFlow<Loader<TenderDetail>?> = auth
        .filter { it != AuthState.Loading }
        .map { it is AuthState.SignedIn }
        .distinctUntilChanged()
        .scan(null as Loader<TenderDetail>?) { before, signedIn ->
            val known = if (before == null) first else before.state.value.value?.withoutContact()
            tools.loaders.one(viewModelScope, Topic.Tenders, seen = known) { repository.tender(id, signedIn).orNotFound() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val tender: StateFlow<Loaded<TenderDetail>> = page
        .flatMapLatest { it?.state ?: flowOf(Loaded(first)) }
        .stateIn(viewModelScope, WHILE_SHOWN, Loaded(first))

    private val quotes = tools.loaders.one(viewModelScope, Topic.Tenders) { repository.bidCount(id) }

    /** How many quotes there are. */
    val count: StateFlow<Loaded<Int>> = quotes.state

    /** Null as long as it is not known who reads the page. */
    private val reader: StateFlow<Reader?> = auth.map(::who).distinctUntilChanged().map { who -> who?.let(::reader) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val bidder: StateFlow<Loaded<Bidder>> = reader.flatMapLatest { it?.bidder ?: flowOf(Loaded()) }.stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    private val _draft = handle.kept("quote", QuoteDraft())
    val draft: StateFlow<QuoteDraft> = _draft.asStateFlow()
    private val _step = MutableStateFlow<QuoteStep?>(null)
    val step: StateFlow<QuoteStep?> = _step.asStateFlow()
    val messages = Toasts(tools.notices.messages)

    private data class Who(val userId: String?, val role: Role?, val suspended: Boolean)

    private fun who(auth: AuthState): Who? = when (auth) {
        AuthState.Loading -> null
        AuthState.SignedOut -> Who(null, null, suspended = false)
        is AuthState.SignedIn -> auth.profile?.let { Who(auth.userId, it.role, it.isSuspended) }
    }

    /** Wrapped, so that "no quote" is something else than "not known". */
    private data class Sent(val quote: TenderBid?)

    private class Reader(val userId: String?, val sent: Loader<Sent>?, val employer: Loader<EmployerProfile>?) {
        val bidder: Flow<Loaded<Bidder>> = when {
            sent == null -> flowOf(Loaded(Bidder(allowed = false), loading = false))
            employer == null -> sent.state.map(::allowed)
            // Only companies among the employers; both are asked for at once
            else -> combine(employer.state, sent.state) { employer, sent ->
                when (employer.value?.employerType) {
                    null -> Loaded(null, employer.loading, employer.error)
                    EmployerType.Company -> allowed(sent)
                    EmployerType.Individual -> employer.map { Bidder(allowed = false) }
                }
            }
        }

        private fun allowed(sent: Loaded<Sent>) = sent.map { Bidder(allowed = true, it.quote) }
    }

    private fun reader(who: Who): Reader {
        // Nothing is asked about people who may not send any, whatever kind of employer they are
        if (who.userId == null || !canBid(who.role, who.suspended, EmployerType.Company)) return Reader(null, null, null)
        val sent = tools.loaders.one(viewModelScope, Topic.Tenders) { repository.myBid(id, who.userId).map(::Sent) }
        val employer = if (who.role == Role.Employer) {
            tools.loaders.one(viewModelScope, Topic.Profile, saved = tools.cache.of(who.userId).employerProfile) { profiles.employer(who.userId) }
        } else {
            null
        }
        return Reader(who.userId, sent, employer)
    }

    fun refresh() {
        page.value?.refresh()
        quotes.refresh()
        reader.value?.run {
            sent?.refresh()
            employer?.refresh()
        }
    }

    fun edit(change: (QuoteForm) -> QuoteForm) = _draft.update { it.copy(form = change(it.shown(bidder.value.value?.quote))) }

    fun send() {
        // Nothing is sent as long as it is not known whether there is a quote already: there can only be one
        val now = bidder.value.value?.takeIf { it.allowed } ?: return
        val form = _draft.value.shown(now.quote)
        _draft.update { it.copy(tried = true) }
        val input = form.toInput() ?: return
        act(QuoteStep.Send, if (now.quote == null) R.string.tenders_quoteSent else R.string.tenders_quoteUpdated, form) { user ->
            repository.saveBid(id, user, now.quote?.id, input).map(::Sent)
        }
    }

    fun withdraw() {
        val quote = bidder.value.value?.quote ?: return
        act(QuoteStep.Withdraw, R.string.tenders_quoteWithdrawn, _draft.value.form) { repository.withdrawBid(quote.id).map { Sent(null) } }
    }

    /** Has the server save [form], or remove the quote; what is typed meanwhile stays. */
    private fun act(step: QuoteStep, @StringRes done: Int, form: QuoteForm?, action: suspend (user: String) -> AppResult<Sent>) {
        val reader = reader.value ?: return
        val user = reader.userId ?: return
        if (_step.value != null) return
        _step.value = step
        finish {
            val result = action(user)
            if (result is AppResult.Success) {
                reader.sent?.update(result.value) { result.value }
                _draft.update { if (it.form == null || it.form == form) QuoteDraft() else it }
                tools.changes.announce(Topic.Tenders)
            } else {
                // For example sent before, on another phone, or the tender was closed meanwhile
                refresh()
            }
            messages.show(result, done)
            _step.value = null
        }
    }
}
