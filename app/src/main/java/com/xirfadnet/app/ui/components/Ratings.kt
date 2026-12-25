package com.xirfadnet.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.ui.theme.Lucide
import com.xirfadnet.app.ui.theme.TabularFigures
import com.xirfadnet.app.ui.theme.siteColors
import kotlin.math.roundToInt

private const val MAX_STARS = 5
private const val EMPTY_STAR_ALPHA = 0.4f

/** Compact rating for lists: "★ 4.9 (12 avis)"; nothing before the first review. */
@Composable
fun RatingScore(value: Double, count: Int, lang: AppLanguage, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val c = siteColors
    val score = Formatters.decimal1(value, lang)
    val reviews = pluralStringResource(R.plurals.common_reviewsCount, count, count)
    val aria = stringResource(R.string.common_ratingAria, score)
    Row(
        modifier.clearAndSetSemantics { contentDescription = "$aria, $reviews" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Lucide.StarFilled, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
        Text(
            buildAnnotatedString {
                withStyle(MaterialTheme.typography.labelLarge.toSpanStyle()) { append(score) }
                withStyle(MaterialTheme.typography.bodyMedium.toSpanStyle().copy(color = c.mutedText)) { append(" ($reviews)") }
            },
            style = MaterialTheme.typography.bodyMedium.merge(TabularFigures),
        )
    }
}

/** Five stars and, when [count] is given, "4.5 · 12 avis" or "Pas encore d'avis" (one TalkBack label). */
@Composable
fun RatingStars(value: Double, lang: AppLanguage, modifier: Modifier = Modifier, count: Int? = null, starSize: Dp = 14.dp) {
    val c = siteColors
    val aria = stringResource(R.string.common_ratingAria, Formatters.decimal1(value, lang))
    val countText = count?.let {
        if (it > 0) {
            Formatters.decimal1(value, lang) + " · " + pluralStringResource(R.plurals.common_reviewsCount, it, it)
        } else {
            stringResource(R.string.common_noReviews)
        }
    }
    Row(
        modifier.clearAndSetSemantics { contentDescription = listOfNotNull(aria, countText).joinToString(", ") },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Ltr {
            Row {
                val filled = value.roundToInt()
                for (i in 1..MAX_STARS) {
                    Icon(
                        if (i <= filled) Lucide.StarFilled else Lucide.Star,
                        contentDescription = null,
                        tint = if (i <= filled) c.accent else c.mutedText.copy(alpha = EMPTY_STAR_ALPHA),
                        modifier = Modifier.size(starSize),
                    )
                }
            }
        }
        countText?.let { TimeText(it) }
    }
}

/** 1–5 stars, one 48 dp radio button each (StarInput on the website). Always left-to-right. */
@Composable
fun StarInput(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = siteColors
    val label = stringResource(R.string.reviews_rating)
    Ltr {
        Row(modifier.semantics { contentDescription = label }.selectableGroup()) {
            for (i in 1..MAX_STARS) {
                Box(
                    Modifier
                        .size(48.dp)
                        .selectable(selected = value == i, role = Role.RadioButton, onClick = { onChange(i) })
                        .semantics { contentDescription = i.toString() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (i <= value) Lucide.StarFilled else Lucide.Star,
                        contentDescription = null,
                        tint = if (i <= value) c.accent else c.mutedText.copy(alpha = EMPTY_STAR_ALPHA),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}
