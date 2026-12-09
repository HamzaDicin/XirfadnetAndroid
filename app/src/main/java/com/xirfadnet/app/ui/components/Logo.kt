package com.xirfadnet.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R

private const val FULL_RATIO = 900f / 274f

/**
 * The official logo, unchanged. Like on the website it sits on a white plate so the navy
 * wordmark stays legible on dark backgrounds without recolouring the artwork.
 */
@Composable
fun XnLogo(modifier: Modifier = Modifier, height: Dp = 40.dp, full: Boolean = true) {
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(horizontal = if (full) 8.dp else 2.dp, vertical = 4.dp),
    ) {
        Image(
            painter = painterResource(if (full) R.drawable.logo_full else R.drawable.logo_mark),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.fillMaxHeight().aspectRatio(if (full) FULL_RATIO else 1f),
        )
    }
}
