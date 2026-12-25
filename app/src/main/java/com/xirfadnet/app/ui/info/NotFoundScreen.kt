package com.xirfadnet.app.ui.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.ButtonKind
import com.xirfadnet.app.ui.components.ButtonSize
import com.xirfadnet.app.ui.components.XnButton
import com.xirfadnet.app.ui.components.gutter
import com.xirfadnet.app.ui.theme.lead
import com.xirfadnet.app.ui.theme.siteColors

/** NotFound.tsx: a website link the app does not know, or one with a malformed id. */
@Composable
fun NotFoundScreen(onHome: () -> Unit, onJobs: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).gutter().padding(vertical = 96.dp).testTag("not_found")) {
        Text("404", style = MaterialTheme.typography.titleSmall, color = siteColors.mutedText)
        Text(
            stringResource(R.string.notFound_title), Modifier.padding(top = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 40.sp),
        )
        Text(stringResource(R.string.notFound_text), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.lead, color = siteColors.mutedText)
        FlowRow(
            Modifier.padding(top = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            XnButton(stringResource(R.string.notFound_home), onHome, size = ButtonSize.Large)
            XnButton(stringResource(R.string.nav_jobs), onJobs, kind = ButtonKind.Outline, size = ButtonSize.Large)
        }
    }
}
