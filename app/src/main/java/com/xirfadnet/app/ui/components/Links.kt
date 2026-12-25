package com.xirfadnet.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.ui.theme.siteColors

/** The look of a link inside a sentence. */
@Composable
fun linkLook(underline: Boolean = false, weight: FontWeight = if (underline) FontWeight.Medium else FontWeight.SemiBold): TextLinkStyles = TextLinkStyles(
    SpanStyle(
        color = siteColors.primary,
        fontWeight = weight,
        textDecoration = if (underline) TextDecoration.Underline else null,
    ),
)

/** Adds words that open something to a sentence. */
fun AnnotatedString.Builder.link(text: String, look: TextLinkStyles, onClick: () -> Unit) {
    withLink(LinkAnnotation.Clickable(text, look) { onClick() }) { append(text) }
}

/** "No account yet? **Sign up**" under a form: the whole line can be tapped. */
@Composable
fun FormFooterLink(link: String, onClick: () -> Unit, modifier: Modifier = Modifier, text: String? = null) {
    val strong = SpanStyle(color = siteColors.primary, fontWeight = FontWeight.SemiBold)
    Text(
        buildAnnotatedString {
            if (text != null) append("$text ")
            withStyle(strong) { append(link) }
        },
        modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).wrapContentHeight(),
        color = siteColors.mutedText,
        style = MaterialTheme.typography.bodyLarge,
    )
}
