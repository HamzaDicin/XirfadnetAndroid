package com.xirfadnet.app.ui.tenders

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.CreatedTender
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.navigation.SiteUrls
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.Instant
import javax.inject.Inject

/** A tender that was just posted, with the key to its private page. */
@Serializable
data class PostedTender(val id: String, val token: String, val approved: Boolean)

@Serializable
data class TenderNewState(
    val form: TenderForm = TenderForm(),
    /** What was filled in from the profile. */
    val filled: TenderForm = TenderForm(),
    /** Whether the user has tried to post it: from then on what is wrong is marked. */
    val tried: Boolean = false,
    val posted: PostedTender? = null,
    @Transient val saving: Boolean = false,
) {
    val errors: Map<String, Int> get() = if (tried) form.validate() else emptyMap()
}

/** Posting a tender, with or without an account (TenderNew.tsx). */
@HiltViewModel
class TenderNewViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: TenderRepository,
    private val links: SavedTendersStore,
    private val config: SupabaseConfig,
) : ViewModel() {
    private val _state = handle.kept("tender", TenderNewState())
    val state: StateFlow<TenderNewState> = _state.asStateFlow()
    val auth: StateFlow<AuthState> = tools.auth.state
    val reference: StateFlow<ReferenceData> = tools.reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())
    val messages = Toasts(tools.notices.messages)

    init {
        viewModelScope.launch {
            auth.filter { it != AuthState.Loading }.map { who -> who.user?.let(TenderForm::of) ?: TenderForm() }.distinctUntilChanged()
                .collect { profile -> _state.update { it.copy(form = it.form.filledIn(it.filled, profile), filled = profile) } }
        }
    }

    fun manageLink(token: String): String = manageUrl(config.siteUrl, token)

    fun edit(change: (TenderForm) -> TenderForm) = _state.update { it.copy(form = change(it.form)) }

    fun publish() {
        val now = _state.value
        if (now.saving || now.posted != null) return
        val complete = now.form.validate().isEmpty()
        _state.value = now.copy(tried = true, saving = complete)
        if (complete) finish { post(now.form) }
    }

    private suspend fun post(form: TenderForm) {
        when (val result = repository.create(form.toInput())) {
            is AppResult.Success -> keep(result.value, form.title.trim())
            is AppResult.Failure -> messages.refused(result.error.message)
        }
        _state.update { it.copy(saving = false) }
    }

    /** Without an account the private link is the only way back to the tender: it is kept on the phone, whether this page is still open or not. */
    private suspend fun keep(tender: CreatedTender, title: String) {
        _state.update { it.copy(posted = PostedTender(tender.id, tender.manageToken, tender.isApproved)) }
        links.save(SavedTender(tender.id, tender.manageToken, title, Instant.now().toString()))
        tools.changes.announce(Topic.Tenders)
        if (!messages.heard) messages.done(R.string.tenders_postedTitle)
    }
}

/** lib/tenderLinks.ts manageUrl */
fun manageUrl(siteUrl: String, token: String): String = SiteUrls.manageUrl(siteUrl, token)
