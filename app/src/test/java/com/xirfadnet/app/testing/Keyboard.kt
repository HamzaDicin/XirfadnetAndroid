package com.xirfadnet.app.testing

import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** The phone's keyboard comes up over the lowest part of the screen; with 0 it goes away again. */
fun ComposeTestRule.keyboard(height: Dp) {
    val root: RootForTest = checkNotNull(onRoot().fetchSemanticsNode().root)
    runOnIdle {
        val pixels = with(density) { height.roundToPx() }
        val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, pixels)).build()
        ViewCompat.dispatchApplyWindowInsets((root as ViewRootForTest).view, insets)
    }
}

/** The key at the corner of the keyboard in the last field of the page. "Next" would lead from there back to the first one. */
fun ComposeTestRule.keyOfLastField(): ImeAction? =
    onAllNodes(hasSetTextAction()).fetchSemanticsNodes().last().config.getOrNull(SemanticsProperties.ImeAction)
