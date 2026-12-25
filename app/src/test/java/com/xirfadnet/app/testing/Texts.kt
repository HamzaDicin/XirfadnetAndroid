package com.xirfadnet.app.testing

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDirection

/**
 * The direction a text was given. (The layout that comes with it is no use here: it is made again without the direction
 * of the page, so that every text seems to follow its own.)
 */
fun SemanticsNodeInteraction.textDirection(): TextDirection {
    val layouts = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.first().layoutInput.style.textDirection
}
