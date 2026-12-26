package com.xirfadnet.app.ui.messages

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.ShowToasts
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Conversation
import com.xirfadnet.app.data.model.Role as UserRole
import com.xirfadnet.app.ui.components.Avatar
import com.xirfadnet.app.ui.components.BackButton
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.CardSkeletons
import com.xirfadnet.app.ui.components.EmptyState
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.PageGutter
import com.xirfadnet.app.ui.components.RefreshFailed
import com.xirfadnet.app.ui.components.SkeletonBox
import com.xirfadnet.app.ui.components.Spinner
import com.xirfadnet.app.ui.components.UserText
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.XnIconButton
import com.xirfadnet.app.ui.components.currentLanguage
import com.xirfadnet.app.ui.components.fieldBox
import com.xirfadnet.app.ui.components.typingInAStrip
import com.xirfadnet.app.ui.navigation.JobDetailRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.compact
import com.xirfadnet.app.ui.theme.note
import com.xirfadnet.app.ui.theme.siteColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** One conversation (Messages.tsx): who it is with, the messages by day, and the field to write in. */
@Composable
fun ChatScreen(user: AuthState.SignedIn, nav: Navigator, viewModel: ChatViewModel = hiltViewModel()) {
    val conversation by viewModel.conversation.collectAsStateWithLifecycle()
    ShowToasts(viewModel.messages, nav::say)
    LifecycleResumeEffect(viewModel) {
        viewModel.onScreen(true)
        onPauseOrDispose { viewModel.onScreen(false) }
    }
    if (conversation.error?.kind == ErrorKind.NotFound) {
        Column(Modifier.padding(PageGutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            BackButton(nav::back)
            EmptyState(stringResource(R.string.messages_notFound), icon = Lucide.MessageCircle)
        }
        return
    }
    val thread by viewModel.thread.collectAsStateWithLifecycle()
    val older by viewModel.older.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    MessagesCard {
        if (!typingInAStrip()) {
            ChatHeader(conversation.value, user, nav)
            Hairline()
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(siteColors.muted)) { Thread(thread, older, viewModel) }
        Hairline()
        WriteBox(draft, viewModel::type, viewModel::send, enabled = user.profile?.isSuspended != true)
    }
}

/** The other person and the job it is about. Employers can open the profile of the worker; there is no page for the others. */
@Composable
private fun ChatHeader(conversation: Conversation?, user: AuthState.SignedIn, nav: Navigator) {
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        XnIconButton(Lucide.ArrowLeft, stringResource(R.string.common_back), nav::back, iconSize = 16.dp, room = 40.dp)
        if (conversation == null) {
            SkeletonBox(Modifier.size(40.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(Modifier.size(width = 140.dp, height = 16.dp))
                SkeletonBox(Modifier.size(width = 180.dp, height = 12.dp))
            }
        } else {
            val other = conversation.other(user.userId)
            val name = other?.fullName.orEmpty().ifBlank { stringResource(R.string.common_someone) }
            val worker = other?.id.takeIf { user.profile?.role == UserRole.Employer }
            Avatar(other?.avatarUrl, name, 40.dp)
            Column(Modifier.weight(1f)) {
                HeaderLine(name, MaterialTheme.typography.titleSmall, siteColors.foreground, worker?.let { { nav.open(WorkerDetailRoute(it)) } })
                conversation.job?.let { job ->
                    HeaderLine(job.title, MaterialTheme.typography.note, siteColors.mutedText) { nav.open(JobDetailRoute(job.id)) }
                }
            }
        }
    }
}

@Composable
private fun HeaderLine(text: String, style: TextStyle, color: Color, onClick: (() -> Unit)?) = Text(
    text, if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
    style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/** The messages; the page opens at the last one, and older ones follow while scrolling up. */
@Composable
private fun Thread(thread: Loaded<List<ChatMessage>>, older: Older, viewModel: ChatViewModel) {
    val messages = thread.value
    Column(Modifier.fillMaxSize()) {
        if (messages != null) thread.error?.let { RefreshFailed(it, viewModel::refresh, Modifier.background(siteColors.card).padding(12.dp)) }
        when {
            messages == null && thread.error != null && !thread.loading -> ErrorState(viewModel::refresh, Modifier.padding(12.dp), thread.error)
            messages == null -> CardSkeletons(Modifier.padding(12.dp))
            messages.isEmpty() -> Text(
                stringResource(R.string.messages_startConversation), Modifier.fillMaxWidth().padding(vertical = 52.dp, horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText, textAlign = TextAlign.Center,
            )
            else -> Bubbles(messages, older, canLoadMore = !thread.loading && thread.error == null, viewModel)
        }
    }
}

private const val AHEAD = 6

@Composable
private fun Bubbles(messages: List<ChatMessage>, older: Older, canLoadMore: Boolean, viewModel: ChatViewModel) {
    val lang = currentLanguage()
    val list = rememberLazyListState()
    // The first row is the lowest one: so the list stays at the end of the conversation while others are added above
    val rows = remember(messages) { messages.asReversed() }
    val last = rows.first()
    DisposableEffect(last.message.id) {
        // Whoever reads the end goes on reading the end, and whoever writes sees what they wrote
        if (list.firstVisibleItemIndex == 0 || last.delivery == Delivery.Sending) list.requestScrollToItem(0)
        onDispose { }
    }
    LazyColumn(
        Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite }.testTag("thread"), list,
        contentPadding = PaddingValues(12.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(rows, key = { _, row -> row.message.id }) { i, row ->
            val day = Formatters.date(row.message.createdAt, lang)
            Column {
                if (day != rows.getOrNull(i + 1)?.let { Formatters.date(it.message.createdAt, lang) }) DayLabel(day)
                Bubble(row, lang)
                if (row.delivery == Delivery.Failed) NotSent(viewModel::sendAgain) { viewModel.discard(row.message) }
            }
        }
        when {
            older.loading -> item("older") { Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { Spinner(20.dp) } }
            older.error != null -> item("older") { RefreshFailed(older.error, viewModel::showOlder) }
        }
    }
    if (canLoadMore && !older.end && older.error == null) {
        LaunchedEffect(list, rows.size) {
            snapshotFlow { list.layoutInfo.run { (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - AHEAD } }
                .distinctUntilChanged()
                .filter { it }
                .collect { viewModel.showOlder() }
        }
    }
}

@Composable
private fun DayLabel(day: String) = Text(
    day, Modifier.fillMaxWidth().padding(vertical = 12.dp),
    style = MaterialTheme.typography.labelSmall, color = siteColors.mutedText, textAlign = TextAlign.Center,
)

private const val WIDEST = 0.8f
private const val TIME_ALPHA = 0.85f

@Composable
private fun Bubble(row: ChatMessage, lang: AppLanguage) {
    val c = siteColors
    val mine = row.delivery != null
    val side = if (mine) Alignment.CenterEnd else Alignment.CenterStart
    val shape = if (mine) RoundedCornerShape(8.dp, 8.dp, 4.dp, 8.dp) else RoundedCornerShape(8.dp, 8.dp, 8.dp, 4.dp)
    val look = if (mine) Modifier.background(c.primary, shape) else Modifier.background(c.card, shape).border(1.dp, c.border, shape)
    Box(Modifier.fillMaxWidth(), contentAlignment = side) {
        Box(Modifier.fillMaxWidth(WIDEST), contentAlignment = side) {
            Column(look.padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) { }) {
                UserText(row.message.body, MaterialTheme.typography.compact, color = if (mine) c.onPrimary else c.foreground)
                Row(
                    Modifier.align(Alignment.End).padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val quiet = if (mine) c.onPrimary.copy(alpha = TIME_ALPHA) else c.mutedText
                    Text(
                        Formatters.time(row.message.createdAt, lang), color = quiet,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                    )
                    row.delivery?.let { Icon(it.icon, stringResource(it.label), Modifier.size(12.dp), tint = quiet) }
                }
            }
        }
    }
}

private val Delivery.icon: ImageVector
    get() = when (this) {
        Delivery.Sending -> Lucide.Clock
        Delivery.Failed -> Lucide.AlertTriangle
        Delivery.Sent -> Lucide.Check
        Delivery.Read -> Lucide.CheckCheck
    }

@get:StringRes
private val Delivery.label: Int
    get() = when (this) {
        Delivery.Sending -> R.string.app_sending
        Delivery.Failed -> R.string.app_notSent
        Delivery.Sent -> R.string.messages_sent
        Delivery.Read -> R.string.messages_read
    }

/** Under a message that could not be sent. */
@Composable
private fun NotSent(onRetry: () -> Unit, onDiscard: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        NotSentLabel(MaterialTheme.typography.labelMedium)
        XnButton(stringResource(R.string.common_retry), onRetry, kind = ButtonKind.Link, size = ButtonSize.Small)
        XnButton(stringResource(R.string.common_delete), onDiscard, kind = ButtonKind.Link, size = ButtonSize.Small)
    }
}

private const val MOST_LINES = 5

/** The field to write in, which grows with the text, and the button to send it. */
@Composable
private fun WriteBox(text: String, onType: (String) -> Unit, onSend: () -> Unit, enabled: Boolean) {
    val c = siteColors
    val style = MaterialTheme.typography.bodyLarge.copy(color = c.foreground, textDirection = TextDirection.Content)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hint = stringResource(R.string.messages_placeholder)
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(
            text, onType, Modifier.weight(1f).semantics { contentDescription = hint },
            textStyle = style, maxLines = MOST_LINES, interactionSource = source, cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { input ->
                val field = Modifier.fieldBox(focused, invalid = false).heightIn(min = 46.dp).padding(horizontal = 15.dp, vertical = 11.dp)
                Box(field, propagateMinConstraints = true) {
                    if (text.isEmpty()) Text(hint, style = style, color = c.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    input()
                }
            },
        )
        XnIconButton(
            Lucide.Send, stringResource(R.string.messages_send), onSend,
            kind = ButtonKind.Accent, iconSize = 16.dp, size = 44.dp, room = 44.dp, enabled = enabled && text.isNotBlank(),
        )
    }
}
