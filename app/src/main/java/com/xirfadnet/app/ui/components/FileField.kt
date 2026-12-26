package com.xirfadnet.app.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.siteColors

private val PICTURES_AND_PDF = arrayOf("image/*", "application/pdf")

/** Choosing a picture or a PDF, like the file input of the website. [name] is the chosen file, null when there is none. */
@Composable
fun FileField(
    @StringRes label: Int,
    name: String?,
    onChange: (Uri?) -> Unit,
    modifier: Modifier = Modifier,
    @StringRes hint: Int? = null,
    @StringRes error: Int? = null,
    required: Boolean = false,
    enabled: Boolean = true,
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onChange(uri) }
    val context = LocalContext.current
    val c = siteColors
    Column(modifier.fillMaxWidth().errorTarget(error != null), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(stringResource(label), required = required)
        Row(
            Modifier
                .fillMaxWidth()
                .fieldBox(focused = false, invalid = error != null)
                .clip(MaterialTheme.shapes.medium)
                .clickable(enabled = enabled, role = Role.Button) { Intents.start(context) { launcher.launch(PICTURES_AND_PDF) } }
                .heightIn(min = FieldHeight)
                .padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(if (name == null) Lucide.Upload else Lucide.FileCheck, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
            Text(
                name ?: stringResource(R.string.app_chooseFile), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
            )
            if (name != null) {
                XnIconButton(
                    Lucide.Close, stringResource(R.string.app_removeFile), { onChange(null) }, Modifier.padding(end = 4.dp),
                    tint = c.mutedText, iconSize = 16.dp, enabled = enabled,
                )
            }
        }
        FieldNote(error?.let { stringResource(it) }, hint?.let { stringResource(it) })
    }
}
