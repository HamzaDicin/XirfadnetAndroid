package com.xirfadnet.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.xirfadnet.app.ui.theme.siteColors

/** Up to two initials, the website's initials(). */
fun initials(name: String): String =
    name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/** Profile photo in a small-cornered square over the person's initials, which show until (or unless) a photo arrives. */
@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, style: TextStyle = initialsStyle(size)) {
    val c = siteColors
    Box(
        modifier.size(size).clip(MaterialTheme.shapes.extraSmall).background(c.secondary).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials(name),
            color = c.onSecondary,
            style = style,
            maxLines = 1,
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun initialsStyle(size: Dp) = when {
    size >= 80.dp -> MaterialTheme.typography.headlineLarge
    size >= 52.dp -> MaterialTheme.typography.titleLarge
    size >= 40.dp -> MaterialTheme.typography.titleSmall
    else -> MaterialTheme.typography.labelLarge
}

/** A square tile with an icon (menus and admin lists). */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(modifier.size(size).background(siteColors.secondary, MaterialTheme.shapes.extraSmall), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = siteColors.primary, modifier = Modifier.size(size / 2))
    }
}
