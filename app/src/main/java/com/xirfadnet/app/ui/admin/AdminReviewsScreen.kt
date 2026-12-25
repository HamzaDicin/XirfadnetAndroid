package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.model.AdminReview
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.ui.components.BadgeRow
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.PageHeader
import com.xirfadnet.app.ui.components.PagedRows
import com.xirfadnet.app.ui.components.PickerOption
import com.xirfadnet.app.ui.components.Pill
import com.xirfadnet.app.ui.components.RatingStars
import com.xirfadnet.app.ui.components.TimeText
import com.xirfadnet.app.ui.components.Tone
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.dotted
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** What employers wrote about workers (AdminReviews.tsx). */
@Composable
fun AdminReviewsScreen(nav: Navigator, viewModel: AdminReviewsViewModel = hiltViewModel()) {
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    PagedRows(
        reviews, AdminReview::id, viewModel::refresh, viewModel::more,
        empty = { EmptyState(stringResource(R.string.reviews_empty), icon = Lucide.Star) },
        ruled = false,
        padding = AdminPadding,
        header = {
            item("title") {
                PageHeader(stringResource(R.string.admin_nav_reviews), Modifier.gutter(), stringResource(R.string.admin_reviews_subtitle))
            }
            item("tabs") {
                val names = listOf(
                    PickerOption(ReviewTab.All, stringResource(R.string.common_all)),
                    PickerOption(ReviewTab.Low, stringResource(R.string.admin_reviews_low)),
                    PickerOption(ReviewTab.Hidden, stringResource(R.string.admin_reviews_hiddenTab)),
                )
                ListTabs(names, tab, viewModel::select)
            }
        },
    ) { review ->
        RowCard {
            ReviewFacts(review, nav)
            ButtonsRow(Modifier.padding(top = 8.dp)) {
                val free = review.id !in busy
                SmallButton(
                    stringResource(if (review.isHidden) R.string.admin_reviews_show else R.string.admin_reviews_hide), { viewModel.toggleHidden(review) },
                    if (review.isHidden) Lucide.Eye else Lucide.EyeOff, enabled = free,
                )
                RowIcon(Lucide.Trash, stringResource(R.string.common_delete), { deleting = review.id }, siteColors.danger, free)
            }
        }
    }
    reviews.items.firstOrNull { it.id == deleting }?.let { review ->
        ConfirmDelete(
            stringResource(R.string.admin_reviews_deleteTitle), stringResource(R.string.admin_reviews_deleteText),
            onDelete = { viewModel.delete(review) }, onClose = { deleting = null },
        )
    }
}

/** Who thinks what of whom. */
@Composable
private fun ReviewFacts(review: AdminReview, nav: Navigator) {
    val lang = currentLanguage()
    val style = MaterialTheme.typography.bodyMedium
    BadgeRow {
        RatingStars(review.rating.toDouble(), lang)
        if (review.isHidden) Pill(stringResource(R.string.admin_reviews_hiddenBadge), Tone.Muted)
    }
    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
        val employer = review.employer?.fullName?.ifBlank { null } ?: stringResource(R.string.app_none)
        Text(stringResource(R.string.admin_reviews_line, employer), style = style)
        val worker = review.worker
        NameLink(worker?.fullName.orEmpty(), style.copy(fontWeight = FontWeight.Medium), worker?.let { WorkerDetailRoute(it.id) }, nav)
    }
    TimeText(dotted(review.job?.title, Formatters.date(review.createdAt, lang)))
    review.comment?.takeIf { it.isNotBlank() }?.let { Quote(it) }
}
