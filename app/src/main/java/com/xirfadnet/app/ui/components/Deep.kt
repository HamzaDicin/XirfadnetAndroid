package com.xirfadnet.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.ui.navigation.AboutRoute
import com.xirfadnet.app.ui.navigation.ContactRoute
import com.xirfadnet.app.ui.navigation.JobsRoute
import com.xirfadnet.app.ui.navigation.LegalRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.SignupRoute
import com.xirfadnet.app.ui.navigation.TenderNewRoute
import com.xirfadnet.app.ui.navigation.TendersRoute
import com.xirfadnet.app.ui.navigation.WorkersRoute
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.compact
import com.xirfadnet.app.ui.theme.siteColors
import java.time.Year

/** A strip across the page in the site's dark navy, with white text. */
@Composable
fun DeepBand(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(modifier.fillMaxWidth().background(siteColors.deep), content = content)
    }
}

private const val QUIET = 0.75f
private const val LINE = 0.15f

/** White text on the navy that is less important, and lines between things there. */
val QuietWhite = Color.White.copy(alpha = QUIET)
val WhiteLine = Color.White.copy(alpha = LINE)

/** The end of the home and information pages (Footer.tsx): where everything is and how to reach XirfadNet. */
@Composable
fun SiteFooter(settings: SiteSettings?, nav: Navigator, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    DeepBand(modifier) {
        Column(Modifier.gutter().padding(vertical = 56.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                XnLogo(height = 44.dp, plate = true)
                Text(
                    stringResource(R.string.footer_tagline), style = MaterialTheme.typography.bodyMedium, color = QuietWhite,
                    modifier = Modifier.widthIn(max = 320.dp),
                )
            }
            Links(stringResource(R.string.footer_platform)) {
                FooterLink(stringResource(R.string.nav_jobs)) { nav.openTab(JobsRoute()) }
                FooterLink(stringResource(R.string.nav_workers)) { nav.openTab(WorkersRoute()) }
                FooterLink(stringResource(R.string.nav_tenders)) { nav.openTab(TendersRoute) }
                FooterLink(stringResource(R.string.tenders_post)) { nav.open(TenderNewRoute) }
                FooterLink(stringResource(R.string.footer_joinWorker)) { nav.open(SignupRoute()) }
                FooterLink(stringResource(R.string.footer_joinEmployer)) { nav.open(SignupRoute(employer = true)) }
            }
            Links(stringResource(R.string.footer_company)) {
                FooterLink(stringResource(R.string.nav_about)) { nav.open(AboutRoute) }
                FooterLink(stringResource(R.string.nav_contact)) { nav.open(ContactRoute) }
                FooterLink(stringResource(R.string.nav_terms)) { nav.open(LegalRoute(privacy = false)) }
                FooterLink(stringResource(R.string.nav_privacy)) { nav.open(LegalRoute(privacy = true)) }
            }
            settings?.let { s ->
                Links(stringResource(R.string.footer_contact)) {
                    if (s.contactEmail.isNotBlank()) FooterLink(s.contactEmail, Lucide.Mail, ltr = true) { Intents.email(context, s.contactEmail) }
                    if (s.contactPhone.isNotBlank()) FooterLink(s.contactPhone, Lucide.Phone, ltr = true) { Intents.dial(context, s.contactPhone) }
                    if (s.address.isNotBlank()) FooterLink(s.address, Lucide.MapPin, onClick = null)
                }
            }
        }
        Hairline(color = WhiteLine)
        Text(
            stringResource(R.string.footer_copyright, Year.now().value.toString()),
            style = MaterialTheme.typography.bodyMedium, color = QuietWhite, modifier = Modifier.gutter().padding(vertical = 20.dp),
        )
    }
}

@Composable
private fun Links(title: String, links: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })
        links()
    }
}

@Composable
private fun FooterLink(text: String, icon: ImageVector? = null, ltr: Boolean = false, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = QuietWhite, modifier = Modifier.size(16.dp)) }
        val style = MaterialTheme.typography.compact
        Text(text, style = if (ltr) style.copy(textDirection = TextDirection.Ltr) else style, color = QuietWhite)
    }
}
