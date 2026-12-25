package com.xirfadnet.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.ui.theme.siteColors

private const val FULL_RATIO = 900f / 274f

/**
 * The official logo, unchanged. On dark surfaces ([plate]) it sits on a white plate, as on the
 * website, so the navy wordmark stays legible without recolouring the artwork.
 */
@Composable
fun XnLogo(modifier: Modifier = Modifier, height: Dp = 40.dp, plate: Boolean = siteColors.isDark) {
    val box = if (plate) {
        Modifier.background(Color.White, MaterialTheme.shapes.large).padding(horizontal = 8.dp, vertical = 4.dp)
    } else {
        Modifier.padding(vertical = 4.dp)
    }
    Box(modifier.height(height).then(box)) {
        Image(
            painter = painterResource(R.drawable.logo_full),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.fillMaxHeight().aspectRatio(FULL_RATIO),
        )
    }
}
