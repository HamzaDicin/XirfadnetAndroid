package com.xirfadnet.app.ui.navigation

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real colours and text sizes
class AppFrameTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: View
    private lateinit var say: (String, Boolean) -> Unit

    @Before fun start() = compose.setContent {
        view = LocalView.current
        val messages = remember { SnackbarHostState() }
        say = rememberSay(messages)
        XirfadNetTheme(ThemeMode.Light) {
            AppFrame(
                messages,
                header = { Box(Modifier.fillMaxWidth().height(64.dp)) },
                bottomBar = { Box(Modifier.fillMaxWidth().height(56.dp)) },
            ) { Box(Modifier.fillMaxSize().testTag("page")) }
        }
    }

    private fun page() = compose.onNodeWithTag("page").getBoundsInRoot()

    @Test fun `the keyboard does not cover the page`() {
        val screen: Dp = page().bottom + 56.dp
        val keyboard = 300
        compose.runOnIdle {
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard)).build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        val height = with(compose.density) { keyboard.toDp() }
        assertEquals((screen - height).value, page().bottom.value, 1f)
    }

    private fun show(message: String, done: Boolean = true): SemanticsNodeInteraction {
        compose.runOnIdle { say(message, done) }
        return compose.onNodeWithText(message)
    }

    @Test fun `a message covers neither the page nor its buttons`() {
        assertTrue(show("Saved").getBoundsInRoot().bottom <= page().top)
    }

    @Test fun `a message can be put away before its time`() {
        show("Saved").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("Saved").assertDoesNotExist()
    }

    @Test fun `what was refused looks different from what was done`() {
        fun paper(message: String, done: Boolean): Color = show(message, done).captureToImage().toPixelMap()[0, 0]
        val done = paper("Saved", done = true)
        val refused = paper("No internet connection", done = false)
        assertTrue("green: $done", done.green > done.red)
        assertTrue("red: $refused", refused.red > refused.green)
    }
}
