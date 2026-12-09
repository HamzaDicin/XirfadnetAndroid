package com.xirfadnet.app.ui.info

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.components.EmptyState

/** NotFound.tsx: a website link the app does not know, or one with a malformed id. */
@Composable
fun NotFoundScreen(onHome: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp).testTag("not_found"), contentAlignment = Alignment.Center) {
        EmptyState(
            title = stringResource(R.string.notFound_title),
            description = stringResource(R.string.notFound_text),
            icon = Icons.Outlined.SearchOff,
            action = { Button(onClick = onHome) { Text(stringResource(R.string.notFound_home)) } },
        )
    }
}
