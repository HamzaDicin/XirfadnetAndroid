package com.xirfadnet.app.ui.tenders

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.db.PublicCache
import com.xirfadnet.app.data.market.PUBLIC_PAGE_SIZE
import com.xirfadnet.app.data.market.TenderFilter
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.tenders.SavedTendersStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TendersViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: TendersRepository,
    reference: ReferenceRepository,
    loaders: Loaders,
    copies: PublicCache,
    auth: AuthRepository,
    links: SavedTendersStore,
) : ViewModel() {
    private val _filter: MutableStateFlow<TenderFilter> = handle.kept("filter", TenderFilter())
    val filter: StateFlow<TenderFilter> = _filter.asStateFlow()

    private val list = loaders.pages(
        viewModelScope, _filter.value, Topic.Tenders,
        pageSize = PUBLIC_PAGE_SIZE,
        key = Tender::id,
        saved = { filter -> copies.tenders.takeUnless { filter.isActive } },
        fetch = repository::page,
    )
    val tenders: StateFlow<Pages<Tender>> = list.state

    /** The tenders posted from this phone, for people without an account: the others find theirs under "my tenders". */
    val saved: StateFlow<List<SavedTender>> = combine(auth.state, links.saved) { who, saved -> saved.takeIf { who == AuthState.SignedOut }.orEmpty() }
        .stateIn(viewModelScope, WHILE_SHOWN, emptyList())
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())

    init {
        viewModelScope.launch { _filter.collect(list::show) }
    }

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun update(change: (TenderFilter) -> TenderFilter) = _filter.update(change)

    fun clear() {
        _filter.value = TenderFilter()
    }
}
