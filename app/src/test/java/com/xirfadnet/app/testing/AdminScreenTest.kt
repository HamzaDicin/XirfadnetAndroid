package com.xirfadnet.app.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.ui.admin.CsvExport
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The pages of the admin area, with pretended logic behind them; see [AdminPageTest] for the logic. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w360dp-h1600dp")
abstract class AdminScreenTest {
    @get:Rule val compose = createComposeRule()

    protected val nav = mockk<Navigator>(relaxed = true)

    /** What is being done, by the id of the row. */
    protected val working = MutableStateFlow(emptySet<String>())
    protected val names = MutableStateFlow(runBlocking { reference().data.first() } as ReferenceData)

    /** The page a form in a sheet belongs to. */
    protected val page = object : ViewModel() {}
    protected val exporting = MutableStateFlow(false)
    protected val csv = mockk<CsvExport>(relaxed = true) {
        every { running } returns exporting
        every { ready } returns MutableStateFlow(null)
    }

    protected fun open(screen: @Composable () -> Unit) = compose.setContent { XirfadNetTheme { screen() } }

    protected fun text(text: String, part: Boolean = false): SemanticsNodeInteraction = compose.onNodeWithText(text, substring = part)

    protected fun texts(text: String) = compose.onAllNodesWithText(text)

    protected fun button(name: String): SemanticsNodeInteraction = compose.onNodeWithContentDescription(name)

    protected fun buttons(name: String) = compose.onAllNodesWithContentDescription(name)

    protected fun shown(vararg texts: String) = texts.forEach { text(it).assertIsDisplayed() }

    protected fun gone(vararg texts: String) = texts.forEach { assertEquals(it, 0, count(it)) }

    /** How often a text or the name of a button is on the page. */
    protected fun count(name: String) = texts(name).fetchSemanticsNodes().size + buttons(name).fetchSemanticsNodes().size

    protected fun <T> loaded(vararg rows: T) = Pages(rows.toList(), total = rows.size.toLong(), loading = false)
}
