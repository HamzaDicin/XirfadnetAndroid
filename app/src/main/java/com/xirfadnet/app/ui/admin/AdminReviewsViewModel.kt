package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.AdminReview
import com.xirfadnet.app.data.model.ContactMessage
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.ui.PageTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Reviews employers wrote about workers (AdminReviews.tsx). */
@HiltViewModel
class AdminReviewsViewModel @Inject constructor(
    handle: SavedStateHandle,
    tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    private val list = rows(
        chosen = handle.kept("tab", ReviewTab.All),
        topic = Topic.Reviews,
        id = AdminReview::id,
        saved = copies::reviews,
        belongs = { tab, review -> tab != ReviewTab.Hidden || review.isHidden },
        fetch = repository::reviews,
    )
    val reviews: StateFlow<Pages<AdminReview>> = list.state
    val tab: StateFlow<ReviewTab> = list.filter

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun select(tab: ReviewTab) = list.choose { tab }

    /** A hidden review does not count for the rating of the worker. */
    fun toggleHidden(review: AdminReview) = once(review.id) {
        val hidden = !review.isHidden
        list.change(review, { it.copy(isHidden = hidden) }) { repository.setReviewHidden(review.id, hidden) }
            .tell(UiText.Res(if (hidden) R.string.admin_reviews_hidden else R.string.admin_reviews_shown), Topic.Reviews, Topic.Profile)
    }

    fun delete(review: AdminReview) = once(review.id) {
        list.remove(review) { repository.deleteReview(review.id) }.tell(UiText.Res(R.string.admin_reviews_deleted), Topic.Reviews, Topic.Profile)
    }
}

/** What was written to the contact form (Inbox.tsx). */
@HiltViewModel
class AdminInboxViewModel @Inject constructor(tools: PageTools, private val repository: AdminRepository) : AdminViewModel(tools) {
    private val list = rows(
        chosen = MutableStateFlow(Unit),
        topic = Topic.Contact,
        id = ContactMessage::id,
        saved = { copies.contactMessages },
    ) { _, offset, limit -> repository.inbox(offset, limit) }
    val inbox: StateFlow<Pages<ContactMessage>> = list.state

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun toggleRead(message: ContactMessage) = once(message.id) {
        val read = !message.isRead
        list.change(message, { it.copy(isRead = read) }) { repository.setMessageRead(message.id, read) }.quietly()
    }

    fun delete(message: ContactMessage) = once(message.id) { list.remove(message) { repository.deleteMessage(message.id) }.quietly() }

    /** The list shows what was done; only a refusal is said. */
    private fun AppResult<*>.quietly() = onFailure { messages.refused(it.message) }.announce(Topic.Contact)
}
