package com.xirfadnet.app.ui.admin

import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.WHILE_SHOWN
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.ui.PageTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The counts on the admin menu (AdminApp.tsx nav badges). */
data class AdminBadges(val verification: Long = 0, val jobs: Long = 0, val tenders: Long = 0, val reports: Long = 0, val inbox: Long = 0) {
    companion object {
        fun of(s: AdminStats?, pendingTenders: Int?) = AdminBadges(
            verification = s?.pendingVerifications ?: 0,
            jobs = s?.pendingJobs ?: 0,
            tenders = (pendingTenders ?: 0).toLong(),
            reports = s?.openReports ?: 0,
            inbox = s?.unreadContact ?: 0,
        )
    }
}

/**
 * The figures of the site, for the overview and for the menu of the admin area. They are loaded while one of them is
 * open, and again after something was handled.
 */
@HiltViewModel
class AdminFiguresViewModel @Inject constructor(tools: PageTools, private val repository: AdminRepository) : AdminViewModel(tools) {
    private val figures = load(
        Topic.Users, Topic.Documents, Topic.Jobs, Topic.Reports, Topic.Contact, saved = copies.adminStats,
    ) { repository.stats() }
    private val tenders = load(Topic.Tenders, saved = copies.pendingTenders) { repository.pendingTenders() }

    val stats: StateFlow<Loaded<AdminStats>> = figures.state
    val badges: StateFlow<AdminBadges> = combine(figures.state, tenders.state) { stats, pending -> AdminBadges.of(stats.value, pending.value) }
        .stateIn(viewModelScope, WHILE_SHOWN, AdminBadges())

    fun refresh() {
        figures.refresh()
        tenders.refresh()
    }
}
