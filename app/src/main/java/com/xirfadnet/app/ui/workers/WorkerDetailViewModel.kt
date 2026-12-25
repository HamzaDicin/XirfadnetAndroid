package com.xirfadnet.app.ui.workers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Loader
import com.xirfadnet.app.core.load.Loaders
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.orNotFound
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.ContactInfo
import com.xirfadnet.app.data.model.Review
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerExtras
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.ui.navigation.SiteUrls
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A worker's public page (WorkerDetail.tsx). Its parts load side by side, so a slow one does not hold up the others. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkerDetailViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val repository: WorkersRepository,
    authRepository: AuthRepository,
    private val changes: Changes,
    loaders: Loaders,
    seen: Seen,
    reference: ReferenceRepository,
    config: SupabaseConfig,
) : ViewModel() {
    val id: String = handle.toRoute<WorkerDetailRoute>().id
    val shareUrl: String = SiteUrls.workerUrl(config.siteUrl, id)
    val auth: StateFlow<AuthState> = authRepository.state
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, WHILE_SHOWN, ReferenceData())

    private val summary = loaders.one(viewModelScope, Topic.Profile, seen = seen.workers[id]) { repository.worker(id).orNotFound() }
    private val pictures = loaders.one(viewModelScope, Topic.Profile) { repository.extras(id) }
    private val opinions = loaders.one(viewModelScope) { repository.reviews(id) }
    val worker: StateFlow<Loaded<WorkerSummary>> = summary.state
    val extras: StateFlow<Loaded<WorkerExtras>> = pictures.state
    val reviews: StateFlow<Loaded<List<Review>>> = opinions.state

    private val viewer = auth.map { (it as? AuthState.SignedIn)?.let { user -> user.userId to user.profile?.role } }.distinctUntilChanged()

    /** Phone numbers, only asked for when someone is logged in: visitors may not read them. */
    val contact: StateFlow<ContactInfo?> = viewer
        .map { user -> user?.let { loaders.one(viewModelScope, Topic.Profile) { repository.contact(id).orNotFound() } } }
        .shown()

    private val saved: StateFlow<Loader<Boolean>?> = viewer
        .map { user ->
            user?.takeIf { it.second == Role.Employer }
                ?.let { (employer, _) -> loaders.one(viewModelScope, Topic.Favourites) { repository.isFavourite(employer, id) } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Whether the employer has saved this worker; null for others, or as long as it is not known. */
    val favourite: StateFlow<Boolean?> = saved.shown()
    val messages = Toasts()
    private var saving: Job? = null

    private fun <T : Any> Flow<Loader<T>?>.shown(): StateFlow<T?> =
        flatMapLatest { loader -> loader?.state?.map { it.value } ?: flowOf(null) }.stateIn(viewModelScope, WHILE_SHOWN, null)

    fun refresh() = listOf(summary, pictures, opinions).forEach { it.refresh() }

    fun refreshReviews() = opinions.refresh()

    /** The heart changes at once, and back when the server refuses. */
    fun toggleFavourite() {
        val employer = (auth.value as? AuthState.SignedIn)?.userId ?: return
        val loader = saved.value ?: return
        val before = loader.state.value.value ?: return
        if (saving?.isActive == true) return
        loader.update { !before }
        saving = viewModelScope.launch {
            when (val result = repository.setFavourite(employer, id, !before)) {
                is AppResult.Success -> {
                    messages.show(if (before) R.string.favourites_removed else R.string.favourites_added)
                    changes.announce(Topic.Favourites)
                }
                is AppResult.Failure -> {
                    loader.update { before }
                    messages.show(result.error.message)
                }
            }
        }
    }
}
