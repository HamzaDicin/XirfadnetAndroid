package com.xirfadnet.app.ui.work

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.LoadedRows
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.WorkerCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.navigation.WorkersRoute
import com.xirfadnet.app.ui.theme.Lucide
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class FavouritesViewModel @Inject constructor(tools: PageTools, repository: EmployerJobsRepository) : AccountViewModel(tools) {
    private val saved = load(Topic.Favourites, saved = copies.favourites) { repository.favourites(userId) }
    val workers: StateFlow<Loaded<List<WorkerSummary>>> = saved.state

    fun refresh() = saved.refresh()
}

/** The workers an employer has saved (Favourites.tsx). */
@Composable
fun FavouritesScreen(nav: Navigator, viewModel: FavouritesViewModel = hiltViewModel()) {
    val workers by viewModel.workers.collectAsStateWithLifecycle()
    val ref by viewModel.reference.collectAsStateWithLifecycle()
    LoadedRows(
        workers, WorkerSummary::id, viewModel::refresh,
        empty = {
            EmptyState(stringResource(R.string.favourites_empty), icon = Lucide.Heart, description = stringResource(R.string.favourites_emptyText)) {
                XnButton(stringResource(R.string.nav_workers), { nav.openTab(WorkersRoute()) })
            }
        },
        header = {
            item("title") { PageHeader(stringResource(R.string.favourites_title), Modifier.gutter(), stringResource(R.string.favourites_subtitle)) }
        },
    ) { worker -> WorkerCard(worker, ref, { nav.open(WorkerDetailRoute(worker.id)) }) }
}
