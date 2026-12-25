package com.xirfadnet.app.ui.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.InfoBox
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.Spinner
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnSheet
import com.xirfadnet.app.ui.theme.siteColors

/** The document that is being looked at. It is never written to the phone; another app gets a link that is soon worthless. */
@Composable
internal fun DocumentPreview(viewModel: AdminVerificationViewModel) {
    val shown by viewModel.preview.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val (document, content) = shown ?: return
    val title = stringResource(R.string.admin_verification_view)
    XnSheet(
        title, viewModel::closePreview,
        footer = {
            XnButton(
                stringResource(R.string.app_adminOpenWith), { viewModel.openElsewhere(document) }, Modifier.fillMaxWidth(),
                kind = ButtonKind.Outline, loading = AdminVerificationViewModel.LINK in busy,
            )
        },
    ) {
        val shape = MaterialTheme.shapes.large
        when (content) {
            Preview.Loading -> {
                val loading = stringResource(R.string.app_loading)
                Box(Modifier.fillMaxWidth().height(240.dp).semantics { contentDescription = loading }, Alignment.Center) { Spinner(24.dp) }
            }
            is Preview.Picture -> {
                val most = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * SCREEN_PART).toDp() }
                AsyncImage(content.bytes, title, Modifier.fillMaxWidth().heightIn(max = most).clip(shape), contentScale = ContentScale.Fit)
            }
            is Preview.Pages -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content.pages.forEachIndexed { i, page ->
                    Image(
                        page, stringResource(R.string.common_pageOf, (i + 1).toString(), content.pages.size.toString()),
                        Modifier.fillMaxWidth().border(1.dp, siteColors.border, shape).clip(shape), contentScale = ContentScale.FillWidth,
                    )
                }
            }
            Preview.Unsupported -> InfoBox { Text(stringResource(R.string.app_adminPreviewError), style = MaterialTheme.typography.bodyMedium) }
            is Preview.Failed -> RefreshFailed(content.error, { viewModel.view(document) })
        }
    }
}

/** A picture leaves room for the title and the button. */
private const val SCREEN_PART = 0.7f
