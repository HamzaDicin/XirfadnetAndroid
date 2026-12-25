package com.xirfadnet.app.ui.work

import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.account.AccountViewModel
import com.xirfadnet.app.ui.components.label
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** The employer's own jobs (MyJobs.tsx). */
@HiltViewModel
class MyJobsViewModel @Inject constructor(tools: PageTools, private val repository: EmployerJobsRepository) : AccountViewModel(tools) {
    private val mine = load(Topic.Jobs, Topic.Applicants, saved = copies.myJobs) { repository.mine(userId) }
    val jobs: StateFlow<Loaded<List<MyJob>>> = mine.state

    fun refresh() = mine.refresh()

    fun setStatus(id: String, status: JobStatus) = finish {
        mine.change({ jobs -> jobs.map { if (it.id == id) it.copy(status = status) else it } }) { repository.setStatus(id, status) }
            .tell(UiText.Res(R.string.myJobs_statusChanged, listOf(UiText.Res(status.label))), Topic.Jobs)
    }

    fun delete(id: String) = finish {
        mine.change({ jobs -> jobs.filter { it.id != id } }) { repository.delete(id) }.tell(UiText.Res(R.string.myJobs_deleted), Topic.Jobs)
    }
}
