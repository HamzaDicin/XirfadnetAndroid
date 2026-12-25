package com.xirfadnet.app.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.ui.asString
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

/** Nothing to show: an icon, what is missing and, when there is one, the way out. [compact] is for inside a card. */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Lucide.Inbox,
    description: String? = null,
    compact: Boolean = false,
    action: (@Composable () -> Unit)? = null,
) {
    val c = siteColors
    Column(
        modifier.fillMaxWidth().background(c.muted, MaterialTheme.shapes.medium).padding(horizontal = 24.dp, vertical = if (compact) 32.dp else 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = c.mutedText, modifier = Modifier.size(28.dp))
        Text(
            title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        )
        description?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = c.mutedText, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        }
        action?.let { Box(Modifier.padding(top = 20.dp)) { it() } }
    }
}

/** "Something went wrong" + retry; [error] gives the precise message when known. */
@Composable
fun ErrorState(onRetry: (() -> Unit)?, modifier: Modifier = Modifier, error: AppError? = null) {
    val c = siteColors
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, c.border, MaterialTheme.shapes.medium)
            .padding(horizontal = 24.dp, vertical = 48.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Lucide.AlertTriangle, contentDescription = null, tint = c.danger, modifier = Modifier.size(28.dp))
        Text(
            stringResource(R.string.states_errorTitle), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(
            error?.message?.asString() ?: stringResource(R.string.states_errorText),
            style = MaterialTheme.typography.bodyMedium, color = c.mutedText, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
        )
        onRetry?.let {
            XnButton(stringResource(R.string.common_retry), it, Modifier.padding(top = 12.dp), kind = ButtonKind.Outline, size = ButtonSize.Small)
        }
    }
}

private val Pulse = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
private const val HALF_PULSE_MS = 1_000
private const val DIM = 0.5f

/** A pulsing placeholder block. The pulse is read while drawing, so nothing is recomposed for it. */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, round: Boolean = false) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
        .animateFloat(1f, DIM, infiniteRepeatable(tween(HALF_PULSE_MS, easing = Pulse), RepeatMode.Reverse), label = "alpha")
    val c = siteColors
    Box(
        modifier
            .graphicsLayer { alpha = pulse.value }
            .clip(if (round) CircleShape else MaterialTheme.shapes.extraSmall)
            .background(if (c.isDark) c.secondary else c.muted),
    )
}

private const val WIDE = 0.6f
private const val NARROW = 0.4f

/** Placeholders for ruled rows (RowList.tsx RowSkeleton). */
@Composable
fun RowSkeletons(modifier: Modifier = Modifier, count: Int = 5, lineInset: Dp = PageGutter) {
    val label = stringResource(R.string.app_loading)
    Column(modifier.fillMaxWidth().semantics { contentDescription = label }) {
        repeat(count) {
            Hairline(Modifier.padding(horizontal = lineInset))
            Column(Modifier.padding(horizontal = lineInset, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(Modifier.fillMaxWidth(WIDE).height(20.dp))
                SkeletonBox(Modifier.fillMaxWidth(NARROW).height(16.dp))
            }
        }
        Hairline(Modifier.padding(horizontal = lineInset))
    }
}

/** Placeholders for a list of bordered boxes (States.tsx ListSkeleton). */
@Composable
fun CardSkeletons(modifier: Modifier = Modifier, count: Int = 3) {
    val label = stringResource(R.string.app_loading)
    Column(modifier.fillMaxWidth().semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            XnCard(padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SkeletonBox(Modifier.size(40.dp), round = true)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkeletonBox(Modifier.fillMaxWidth(WIDE).height(16.dp))
                        SkeletonBox(Modifier.fillMaxWidth(NARROW).height(12.dp))
                    }
                }
            }
        }
    }
}

/** One full-width line of news under the top bar. */
@Composable
private fun Banner(
    icon: ImageVector,
    text: String,
    background: Color,
    content: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(background)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = PageGutter, end = if (action != null) 4.dp else PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
        Text(text, color = content, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        action?.invoke()
    }
}

/** Shown under the top bar while the device is offline. */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    val c = siteColors
    Banner(Lucide.WifiOff, stringResource(R.string.app_offline), c.muted, c.foreground, c.mutedText, modifier)
}

/** Shown on every page while the account is suspended. */
@Composable
fun SuspendedBanner(modifier: Modifier = Modifier) {
    val c = siteColors
    Banner(Lucide.Ban, stringResource(R.string.account_suspendedBanner), c.danger, c.onDanger, c.onDanger, modifier)
}

/** Site announcement (AnnouncementBanner.tsx), dismissible until the app is restarted. */
@Composable
fun AnnouncementBanner(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val c = siteColors
    Banner(Lucide.Megaphone, text, c.deep, Color.White, c.accent, modifier) {
        XnIconButton(Lucide.Close, stringResource(R.string.common_close), onDismiss, tint = Color.White, iconSize = 16.dp)
    }
}
