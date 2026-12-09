package com.xirfadnet.app.ui.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.IconTile
import com.xirfadnet.app.ui.components.XnCard
import com.xirfadnet.app.ui.components.XnLogo
import com.xirfadnet.app.ui.theme.LocalExtraColors

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** About.tsx, plus the footer links (terms, privacy) that the website shows on every page. */
@Composable
fun AboutScreen(onSignup: () -> Unit, onContact: () -> Unit, onTerms: () -> Unit, onPrivacy: () -> Unit) {
    val extra = LocalExtraColors.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            XnLogo(height = 56.dp)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.about_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.about_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
        }
        XnCard(padding = 20.dp) {
            Heading(stringResource(R.string.about_missionTitle))
            Spacer(Modifier.height(8.dp))
            Body(stringResource(R.string.about_mission))
            Spacer(Modifier.height(20.dp))
            Heading(stringResource(R.string.about_nameTitle))
            Spacer(Modifier.height(8.dp))
            Body(stringResource(R.string.about_name))
        }
        listOf(
            Triple(Icons.Outlined.Handshake, R.string.about_v1Title, R.string.about_v1Text),
            Triple(Icons.Outlined.Shield, R.string.about_v2Title, R.string.about_v2Text),
            Triple(Icons.Outlined.Public, R.string.about_v3Title, R.string.about_v3Text),
            Triple(Icons.Outlined.Smartphone, R.string.about_v4Title, R.string.about_v4Text),
        ).forEach { (icon, title, text) ->
            XnCard(padding = 20.dp) {
                IconTile(icon, accent = false)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Button(
            onClick = onSignup,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = extra.accent, contentColor = extra.onAccent),
        ) { Text(stringResource(R.string.home_cta_button)) }
        OutlinedButton(onClick = onContact, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.nav_contact)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = onTerms) { Text(stringResource(R.string.nav_terms)) }
            TextButton(onClick = onPrivacy) { Text(stringResource(R.string.nav_privacy)) }
        }
    }
}

private val TERMS = listOf(
    R.string.legal_terms_s1Title to R.string.legal_terms_s1Text,
    R.string.legal_terms_s2Title to R.string.legal_terms_s2Text,
    R.string.legal_terms_s3Title to R.string.legal_terms_s3Text,
    R.string.legal_terms_s4Title to R.string.legal_terms_s4Text,
    R.string.legal_terms_s5Title to R.string.legal_terms_s5Text,
    R.string.legal_terms_s6Title to R.string.legal_terms_s6Text,
)

private val PRIVACY = listOf(
    R.string.legal_privacy_s1Title to R.string.legal_privacy_s1Text,
    R.string.legal_privacy_s2Title to R.string.legal_privacy_s2Text,
    R.string.legal_privacy_s3Title to R.string.legal_privacy_s3Text,
    R.string.legal_privacy_s4Title to R.string.legal_privacy_s4Text,
    R.string.legal_privacy_s5Title to R.string.legal_privacy_s5Text,
    R.string.legal_privacy_s6Title to R.string.legal_privacy_s6Text,
)

/** Legal.tsx: terms or privacy policy, six numbered sections. */
@Composable
fun LegalScreen(privacy: Boolean) {
    val sections = if (privacy) PRIVACY else TERMS
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(if (privacy) R.string.legal_privacy_title else R.string.legal_terms_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.legal_updated), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        XnCard(padding = 20.dp) {
            Body(stringResource(if (privacy) R.string.legal_privacy_intro else R.string.legal_terms_intro))
            sections.forEachIndexed { i, (title, text) ->
                Spacer(Modifier.height(20.dp))
                Text("${i + 1}. " + stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(6.dp))
                Body(stringResource(text))
            }
        }
    }
}
