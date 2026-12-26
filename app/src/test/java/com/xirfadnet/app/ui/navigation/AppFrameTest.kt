package com.xirfadnet.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.testing.keyboard
import com.xirfadnet.app.ui.components.FormField
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real colours and text sizes
class AppFrameTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var say: (String, Boolean) -> Unit

    @Before fun start() = compose.setContent {
        val messages = remember { SnackbarHostState() }
        say = rememberSay(messages)
        XirfadNetTheme(ThemeMode.Light) {
            AppFrame(
                messages,
                header = { Box(Modifier.fillMaxWidth().height(64.dp)) },
                bottomBar = { Box(Modifier.fillMaxWidth().height(56.dp)) },
            ) { Box(Modifier.fillMaxSize().testTag("page")) { FormField("", {}, R.string.fields_bio, Modifier.testTag("field")) } }
        }
    }

    private fun page() = compose.onNodeWithTag("page").getBoundsInRoot()

    @Test fun `the keyboard does not cover the page`() {
        val screen: Dp = page().bottom + 56.dp
        compose.keyboard(150.dp)
        assertEquals((screen - 150.dp).value, page().bottom.value, 1f)
    }

    @Test
    @Config(qualifiers = "w760dp-h360dp-land")
    fun `the header makes room for what is typed on a phone that lies on its side`() {
        assertEquals("the header", 64f, page().top.value, 1f)
        compose.keyboard(200.dp)
        assertEquals("the keyboard is open", 0f, page().top.value, 1f)
        compose.keyboard(0.dp)
        assertEquals("and closed again", 64f, page().top.value, 1f)
    }

    @Test fun `a tap on an empty place ends the typing, as in a browser`() {
        compose.onNodeWithTag("field").performClick().assertIsFocused()
        compose.onNodeWithTag("page").performClick()
        compose.onNodeWithTag("field").assertIsNotFocused()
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
