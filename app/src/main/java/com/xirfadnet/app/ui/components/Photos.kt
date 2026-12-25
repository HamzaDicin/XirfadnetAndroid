package com.xirfadnet.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** One of the website's own photos, which are part of the app. Read in the background and only as large as it is shown. */
@Composable
fun SitePhoto(@DrawableRes id: Int, modifier: Modifier = Modifier, alignment: Alignment = Alignment.Center) {
    AsyncImage(id, contentDescription = null, modifier = modifier.background(siteColors.muted), alignment = alignment, contentScale = ContentScale.Crop)
}

private const val PHOTO_RATIO = 4f / 3f

/** Photos two by two; the first one is large when there are more than two. A tap opens [PhotoViewer]. */
@Composable
fun PhotoGrid(photos: List<String>, onOpen: (index: Int) -> Unit, modifier: Modifier = Modifier) {
    val indexed = photos.withIndex().toList()
    val rows = if (photos.size > 2) listOf(indexed.take(1)) + indexed.drop(1).chunked(2) else indexed.chunked(2)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEachIndexed { i, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (index, url) ->
                    AsyncImage(
                        model = url,
                        contentDescription = stringResource(R.string.workers_portfolioPhoto),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(PHOTO_RATIO)
                            .clip(MaterialTheme.shapes.small)
                            .background(siteColors.muted)
                            .clickable(onClickLabel = stringResource(R.string.app_enlargePhoto), role = Role.Button) { onOpen(index) },
                    )
                }
                if (row.size == 1 && i > 0 || photos.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Photos on the whole screen, from the tapped one on; swipe for the others. */
@Composable
fun PhotoViewer(photos: List<String>, first: Int, onClose: () -> Unit) {
    val pages = rememberPagerState(first) { photos.size }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pages, Modifier.fillMaxSize(), pageSpacing = 16.dp) { page ->
                AsyncImage(
                    model = photos[page],
                    contentDescription = stringResource(R.string.workers_portfolioPhoto),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = SHADE))) {
                XnIconButton(Lucide.Close, stringResource(R.string.common_close), onClose, tint = Color.White)
            }
        }
    }
}

private const val SHADE = 0.5f
