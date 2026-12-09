package com.xirfadnet.app.ui.work

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.Loadable
import com.xirfadnet.app.core.ui.toLoadable
import com.xirfadnet.app.data.auth.AuthRepository
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.WorkerCard
import com.xirfadnet.app.ui.jobs.PageTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FavouritesViewModel @Inject constructor(
    auth: AuthRepository,
    private val repository: EmployerJobsRepository,
    reference: ReferenceRepository,
) : SignedInViewModel(auth) {
    private val _workers = MutableStateFlow<Loadable<List<WorkerSummary>>>(Loadable.Loading)
    val workers: StateFlow<Loadable<List<WorkerSummary>>> = _workers.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    val reference: StateFlow<ReferenceData> = reference.data.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ReferenceData())

    /** Reloaded each time the screen shows (a favourite may have changed on a worker's page). */
    fun load(pull: Boolean = false) {
        viewModelScope.launch {
            if (pull) _refreshing.value = true else if (_workers.value !is Loadable.Ready) _workers.value = Loadable.Loading
            _workers.value = repository.favourites(user().userId).toLoadable()
            _refreshing.value = false
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavouritesScreen(onWorker: (String) -> Unit, onBrowse: () -> Unit, viewModel: FavouritesViewModel = hiltViewModel()) {
    val workers by viewModel.workers.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(viewModel) {
        viewModel.load()
        onPauseOrDispose { }
    }
    PullToRefreshBox(refreshing, onRefresh = { viewModel.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item { PageTitle(stringResource(R.string.favourites_title), stringResource(R.string.favourites_subtitle)) }
            when (val r = workers) {
                Loadable.Loading -> item { CardSkeletons() }
                is Loadable.Failed -> item { ErrorState({ viewModel.load() }, error = r.error) }
                is Loadable.Ready -> if (r.value.isEmpty()) {
                    item {
                        EmptyState(
                            stringResource(R.string.favourites_empty),
                            icon = Icons.Outlined.FavoriteBorder,
                            description = stringResource(R.string.favourites_emptyText),
                            action = { Button(onClick = onBrowse) { Text(stringResource(R.string.nav_workers)) } },
                        )
                    }
                } else {
                    items(r.value, key = { it.id }) { WorkerCard(it, ref, onClick = { onWorker(it.id) }) }
                }
            }
        }
    }
}
