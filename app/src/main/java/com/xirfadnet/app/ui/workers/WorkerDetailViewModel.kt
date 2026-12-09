package com.xirfadnet.app.ui.workers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.ContactInfo
import com.xirfadnet.app.data.model.Review
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerDetail
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.ui.navigation.SiteUrls
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Messages for the snackbar after a favourite change. */
sealed interface FavouriteEvent {
    data class Changed(val added: Boolean) : FavouriteEvent
    data class Failed(val error: AppError) : FavouriteEvent
}

@HiltViewModel
class WorkerDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: WorkersRepository,
    private val authRepository: AuthRepository,
    reference: ReferenceRepository,
    config: SupabaseConfig,
) : ViewModel() {
    val id: String = handle.toRoute<WorkerDetailRoute>().id
    val shareUrl: String = SiteUrls.workerUrl(config.siteUrl, id)
    val auth: StateFlow<AuthState> = authRepository.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    private val _worker = MutableStateFlow<Loadable<WorkerDetail?>>(Loadable.Loading)
    val worker: StateFlow<Loadable<WorkerDetail?>> = _worker.asStateFlow()
    private val _reviews = MutableStateFlow<Loadable<List<Review>>>(Loadable.Loading)
    val reviews: StateFlow<Loadable<List<Review>>> = _reviews.asStateFlow()

    /** Phone numbers: only ever requested for a signed-in viewer (anonymous users have no grant). */
    private val _contact = MutableStateFlow<ContactInfo?>(null)
    val contact: StateFlow<ContactInfo?> = _contact.asStateFlow()

    /** null while unknown or when the viewer is not an employer. */
    private val _favourite = MutableStateFlow<Boolean?>(null)
    val favourite: StateFlow<Boolean?> = _favourite.asStateFlow()
    private val _events = MutableSharedFlow<FavouriteEvent>(extraBufferCapacity = 1)
    val events: SharedFlow<FavouriteEvent> = _events.asSharedFlow()

    init {
        load()
        viewModelScope.launch {
            authRepository.state.map { (it as? AuthState.SignedIn)?.let { s -> s.userId to s.profile?.role } }.distinctUntilChanged().collect { viewer ->
                _contact.value = null
                _favourite.value = null
                if (viewer != null) {
                    _contact.value = repository.contact(id).getOrNull()
                    if (viewer.second == Role.Employer) _favourite.value = repository.isFavourite(viewer.first, id).getOrNull()
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            _worker.value = Loadable.Loading
            _worker.value = repository.detail(id).toLoadable()
        }
        loadReviews()
    }

    fun loadReviews() {
        viewModelScope.launch {
            _reviews.value = Loadable.Loading
            _reviews.value = repository.reviews(id).toLoadable()
        }
    }

    fun toggleFavourite() {
        val me = authRepository.state.value as? AuthState.SignedIn ?: return
        val current = _favourite.value ?: return
        viewModelScope.launch {
            when (val r = repository.setFavourite(me.userId, id, !current)) {
                is AppResult.Success -> {
                    _favourite.value = !current
                    _events.tryEmit(FavouriteEvent.Changed(added = !current))
                }
                is AppResult.Failure -> _events.tryEmit(FavouriteEvent.Failed(r.error))
            }
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
