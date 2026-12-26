package com.xirfadnet.app.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.ConfirmDialog
import com.xirfadnet.app.ui.components.FieldNote
import com.xirfadnet.app.ui.components.Intents
import com.xirfadnet.app.ui.components.Spinner
import com.xirfadnet.app.ui.components.TitledCard
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors

private const val SENDING = 0.6f
private const val IN_A_ROW = 3

/** The picture of the user, with the ways to change it (AvatarUpload). */
@Composable
internal fun AvatarCard(profile: Profile?, state: ProfileEditState, onPick: (Uri) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPick) }
    val context = LocalContext.current
    val pick = { Intents.start(context) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
    val sending = state.avatar != null
    XnCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box {
                val picture = state.avatar?.toString() ?: profile?.avatarUrl?.let(state::shown)
                Avatar(picture, profile?.fullName.orEmpty(), 80.dp, Modifier.alpha(if (sending) SENDING else 1f), MaterialTheme.typography.headlineSmall)
                CameraButton(pick, !sending, Modifier.align(Alignment.BottomEnd))
            }
            Column {
                XnButton(stringResource(R.string.profile_changePhoto), pick, kind = ButtonKind.Outline, size = ButtonSize.Small, loading = sending)
                FieldNote(null, stringResource(R.string.profile_photoHint), Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun CameraButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val c = siteColors
    Box(
        modifier.offset(6.dp, 6.dp).size(36.dp).background(c.card, CircleShape).padding(2.dp).alpha(if (enabled) 1f else SENDING)
            .clip(CircleShape).background(c.primary).clickable(enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.Camera, stringResource(R.string.profile_changePhoto), tint = c.onPrimary, modifier = Modifier.size(16.dp)) }
}

/** Pictures of a worker's work (PortfolioManager): new ones show at once, dimmed until they are sent. */
@Composable
internal fun PortfolioCard(viewModel: ProfileEditViewModel, state: ProfileEditState) {
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val room = ProfileRepository.MAX_PORTFOLIO - photos.size - state.sending.size
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ProfileRepository.MAX_PORTFOLIO), viewModel::addPhotos)
    val context = LocalContext.current
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    TitledCard(stringResource(R.string.workers_portfolio), subtitle = stringResource(R.string.profile_portfolioDesc)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tiles(photos.size + state.sending.size + if (room > 0) 1 else 0) { i, tile ->
                when {
                    i < photos.size -> PhotoTile(state.shown(photos[i]), { remove = photos[i] }, tile)
                    i < photos.size + state.sending.size -> SendingTile(state.sending[i - photos.size].toString(), tile)
                    else -> AddTile(tile) {
                        // At least 2, or the phone's picker refuses to open
                        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly, maxItems = maxOf(2, room))
                        Intents.start(context) { picker.launch(request) }
                    }
                }
            }
            FieldNote(null, Txt.profile_portfolioHint(ProfileRepository.MAX_PORTFOLIO).asString())
        }
    }
    remove?.let { url ->
        ConfirmDialog(
            stringResource(R.string.app_deletePhoto), "", stringResource(R.string.common_delete),
            onConfirm = {
                remove = null
                viewModel.removePhoto(url)
            },
            onDismiss = { remove = null }, destructive = true,
        )
    }
}

/** Squares, three in a row. */
@Composable
private fun Tiles(count: Int, tile: @Composable (index: Int, modifier: Modifier) -> Unit) {
    for (first in 0 until count step IN_A_ROW) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in first until first + IN_A_ROW) {
                if (index < count) tile(index, Modifier.weight(1f).aspectRatio(1f).clip(MaterialTheme.shapes.large)) else Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PhotoTile(picture: String, onDelete: () -> Unit, modifier: Modifier) {
    Box(modifier.background(siteColors.muted)) {
        AsyncImage(picture, stringResource(R.string.workers_portfolioPhoto), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = SENDING))
                .clickable(role = Role.Button, onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Trash, stringResource(R.string.common_delete), tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun SendingTile(picture: String, modifier: Modifier) {
    Box(modifier.background(siteColors.muted), contentAlignment = Alignment.Center) {
        AsyncImage(picture, stringResource(R.string.common_uploading), Modifier.fillMaxSize().alpha(SENDING), contentScale = ContentScale.Crop)
        CompositionLocalProvider(LocalContentColor provides siteColors.primary) { Spinner(24.dp) }
    }
}

@Composable
private fun AddTile(modifier: Modifier, onClick: () -> Unit) {
    val line = siteColors.border
    val quiet = siteColors.mutedText
    Column(
        modifier.clickable(role = Role.Button, onClick = onClick).drawBehind {
            val w = 2.dp.toPx()
            val dashes = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 2 * w)))
            drawRoundRect(line, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(7.dp.toPx()), dashes)
        }.padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Lucide.ImagePlus, contentDescription = null, tint = quiet, modifier = Modifier.size(24.dp))
        Text(
            stringResource(R.string.profile_addPhotos), color = quiet, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.note,
        )
    }
}
