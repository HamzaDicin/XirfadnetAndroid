package com.xirfadnet.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.LoadingButton
import com.xirfadnet.app.ui.theme.LocalExtraColors

/** Home: the website's hero and "how it works" sections. Live sections (stats, jobs, workers) come with the public screens. */
@Composable
fun HomeScreen(signedIn: Boolean, onSignup: (employer: Boolean) -> Unit, onDashboard: () -> Unit) {
    val extra = LocalExtraColors.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(
            Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Verified, contentDescription = null, tint = extra.accent, modifier = Modifier.size(16.dp))
            Text(
                " " + stringResource(R.string.home_hero_badge),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.home_hero_title))
                append(" ")
                withStyle(SpanStyle(color = extra.accent)) { append(stringResource(R.string.home_hero_titleAccent)) }
            },
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.home_hero_subtitle), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (signedIn) {
            LoadingButton(stringResource(R.string.nav_dashboard), onDashboard)
        } else {
            LoadingButton(stringResource(R.string.home_hero_ctaWorker), { onSignup(false) }, accent = true)
            OutlinedButton(onClick = { onSignup(true) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
                Text(stringResource(R.string.home_hero_ctaEmployer))
            }
        }
        Text(stringResource(R.string.home_how_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.home_how_subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant)
        HowCard(
            Icons.Outlined.Engineering, R.string.home_how_workerTitle, extra.accent,
            listOf(
                R.string.home_how_w1Title to R.string.home_how_w1Text,
                R.string.home_how_w2Title to R.string.home_how_w2Text,
                R.string.home_how_w3Title to R.string.home_how_w3Text,
            ),
        )
        HowCard(
            Icons.Outlined.Business, R.string.home_how_employerTitle, MaterialTheme.colorScheme.primary,
            listOf(
                R.string.home_how_e1Title to R.string.home_how_e1Text,
                R.string.home_how_e2Title to R.string.home_how_e2Text,
                R.string.home_how_e3Title to R.string.home_how_e3Text,
            ),
        )
    }
}

@Composable
private fun HowCard(icon: ImageVector, title: Int, tint: Color, steps: List<Pair<Int, Int>>) {
    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
                Text("  " + stringResource(title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            steps.forEachIndexed { i, (t, d) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(28.dp).background(tint.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(t), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(d), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
