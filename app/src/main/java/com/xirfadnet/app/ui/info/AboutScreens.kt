package com.xirfadnet.app.ui.info

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.Hairline
import com.xirfadnet.app.ui.components.RowList
import com.xirfadnet.app.ui.components.SitePhoto
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.navigation.ContactRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.SignupRoute
import com.xirfadnet.app.ui.theme.lead
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors

/** About.tsx. */
@Composable
fun AboutScreen(nav: Navigator) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.gutter().padding(vertical = 48.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Text(
                stringResource(R.string.about_title),
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 39.sp),
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.about_intro), style = MaterialTheme.typography.lead, color = siteColors.mutedText)
        }
        SitePhoto(R.drawable.photo_about, Modifier.fillMaxWidth().aspectRatio(PHOTO_RATIO))
        Column(Modifier.gutter().padding(vertical = 56.dp)) {
            Part(R.string.about_missionTitle, R.string.about_mission)
            Part(R.string.about_nameTitle, R.string.about_name, Modifier.padding(top = 48.dp))
            RowList(VALUES, Modifier.padding(top = 64.dp), lineInset = 0.dp) { (title, text) ->
                Column(Modifier.padding(vertical = 24.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(text), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.reading, color = siteColors.mutedText)
                }
            }
            FlowRow(
                Modifier.padding(top = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                XnButton(stringResource(R.string.home_cta_button), { nav.open(SignupRoute()) }, size = ButtonSize.Large)
                XnButton(stringResource(R.string.nav_contact), { nav.open(ContactRoute) }, kind = ButtonKind.Outline, size = ButtonSize.Large)
            }
        }
    }
}

private const val PHOTO_RATIO = 4f / 3f

private val VALUES = listOf(
    R.string.about_v1Title to R.string.about_v1Text,
    R.string.about_v2Title to R.string.about_v2Text,
    R.string.about_v3Title to R.string.about_v3Text,
    R.string.about_v4Title to R.string.about_v4Text,
)

@Composable
private fun Part(@StringRes title: Int, @StringRes text: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text(stringResource(text), style = MaterialTheme.typography.reading.copy(fontSize = 17.sp, lineHeight = 28.sp), color = siteColors.bodyText)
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

/** Legal.tsx: the terms or the privacy policy, six numbered sections. */
@Composable
fun LegalScreen(privacy: Boolean) {
    val body = MaterialTheme.typography.reading
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).gutter().padding(vertical = 40.dp)) {
        Text(
            stringResource(if (privacy) R.string.legal_privacy_title else R.string.legal_terms_title),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.legal_updated), Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium, color = siteColors.mutedText,
        )
        Hairline(Modifier.padding(vertical = 32.dp))
        Text(stringResource(if (privacy) R.string.legal_privacy_intro else R.string.legal_terms_intro), style = body, color = siteColors.bodyText)
        (if (privacy) PRIVACY else TERMS).forEachIndexed { i, (title, text) ->
            Text(
                "${i + 1}. " + stringResource(title), Modifier.padding(top = 32.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(text), Modifier.padding(top = 8.dp), style = body, color = siteColors.bodyText)
        }
    }
}
