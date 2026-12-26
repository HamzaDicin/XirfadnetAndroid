package com.xirfadnet.app.testing

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection

/**
 * The style a text was given, for example its direction. (The layout that comes with it is no use here: it is made again
 * without the direction of the page, so that every text seems to follow its own.)
 */
fun SemanticsNodeInteraction.textStyle(): TextStyle = textLayout().layoutInput.style

fun SemanticsNodeInteraction.textDirection(): TextDirection = textStyle().textDirection

/** The text as it is broken into lines; only true with real text widths (`GraphicsMode.NATIVE`). */
fun SemanticsNodeInteraction.lines(): List<String> = textLayout().run {
    (0 until lineCount).map { layoutInput.text.text.substring(getLineStart(it), getLineEnd(it)) }
}

private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    return layouts.first()
}
