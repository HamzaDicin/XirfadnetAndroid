package com.xirfadnet.app.ui.tenders

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.load.map
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.data.tenders.TenderRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Own tenders, plus links saved on this device that are not among them (posted before signing in). */
data class MyTendersList(val own: List<MyTender>, val saved: List<SavedTender>) {
    val isEmpty: Boolean get() = own.isEmpty() && saved.isEmpty()

    companion object {
        fun of(own: List<MyTender>, saved: List<SavedTender>) = MyTendersList(own, saved.filter { s -> own.none { it.id == s.id } })
    }
}

/** The tenders the user has posted and the quotes they have sent (MyTenders.tsx). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MyTendersViewModel @Inject constructor(
    tools: PageTools,
    private val repository: TenderRepository,
    profiles: ProfileRepository,
    links: SavedTendersStore,
) : AccountViewModel(tools) {
    private val own = load(Topic.Tenders, saved = copies.myTenders) { repository.myTenders() }
    private val sent = load(Topic.Tenders, saved = copies.myQuotes) { repository.myBids(userId) }
    private val employer = load(Topic.Profile, saved = copies.employerProfile) { profiles.employer(userId) }

    val tenders: StateFlow<Loaded<MyTendersList>> = combine(own.state, links.saved) { mine, saved -> mine.map { MyTendersList.of(it, saved) } }
        .stateIn(viewModelScope, WHILE_SHOWN, Loaded())

    /** Null for employers who are not a company, and as long as that is not known. People who are suspended still see theirs. */
    val quotes: StateFlow<Loaded<List<MyBid>>?> = tools.auth.state.map { it.role }.distinctUntilChanged()
        .flatMapLatest { role ->
            when (role) {
                Role.Worker -> sent.state
                Role.Employer -> combine(employer.state, sent.state) { who, quotes ->
                    quotes.takeIf { canBid(role, suspended = false, who.value?.employerType) }
                }
                else -> flowOf(null)
            }
        }
        .stateIn(viewModelScope, WHILE_SHOWN, null)

    fun refresh() {
        own.refresh()
        sent.refresh()
        if (employer.state.value.error != null) employer.refresh()
    }
}
