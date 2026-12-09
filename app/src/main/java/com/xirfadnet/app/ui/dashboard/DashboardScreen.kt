package com.xirfadnet.app.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.ui.components.ErrorBanner

fun roleLabel(role: Role): Int = when (role) {
    Role.Worker -> R.string.roles_worker
    Role.Employer -> R.string.roles_employer
    Role.Admin -> R.string.roles_admin
}

data class DashboardActions(val editProfile: () -> Unit, val account: () -> Unit, val about: () -> Unit, val contact: () -> Unit)

@Composable
private fun LinkRow(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, contentDescription = null)
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** Signed-in home. The worker and employer dashboards fill this screen in the next phases. */
@Composable
fun DashboardScreen(state: AuthState.SignedIn, actions: DashboardActions) {
    val profile = state.profile
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (profile?.isSuspended == true) ErrorBanner(stringResource(R.string.account_suspendedBanner))
        Column {
            Text(
                stringResource(R.string.dashboard_welcomeBack),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                profile?.fullName?.ifBlank { null } ?: stringResource(R.string.common_myAccount),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (profile != null) Text(stringResource(roleLabel(profile.role)), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (profile?.role != Role.Admin) LinkRow(Icons.Outlined.Edit, R.string.nav_editProfile, actions.editProfile)
            LinkRow(Icons.Outlined.ManageAccounts, R.string.nav_accountSettings, actions.account)
            LinkRow(Icons.Outlined.Info, R.string.nav_about, actions.about)
            LinkRow(Icons.Outlined.MailOutline, R.string.nav_contact, actions.contact)
        }
    }
}
