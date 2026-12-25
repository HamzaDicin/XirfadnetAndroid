package com.xirfadnet.app.ui.navigation

import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import com.xirfadnet.app.data.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppFrameTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: View

    @Before fun start() = compose.setContent {
        view = LocalView.current
        XirfadNetTheme(ThemeMode.Light) {
            AppFrame(
                SnackbarHostState(),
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
}
