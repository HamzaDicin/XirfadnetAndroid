package com.xirfadnet.app.ui.setup

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.AuthCard
import com.xirfadnet.app.ui.theme.reading
import com.xirfadnet.app.ui.theme.siteColors

/** Shown by builds without Supabase settings, like the website's setup page. */
@Composable
fun SetupScreen() {
    AuthCard(title = stringResource(R.string.setup_title)) {
        Text(stringResource(R.string.app_setupText), style = MaterialTheme.typography.reading, color = siteColors.mutedText)
    }
}
