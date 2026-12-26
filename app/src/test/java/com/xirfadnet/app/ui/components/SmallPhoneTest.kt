package com.xirfadnet.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.data.market.WorkerFilter
import com.xirfadnet.app.testing.lines
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import com.xirfadnet.app.ui.workers.Results
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On a small phone too, things stand where the website puts them. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text widths
class SmallPhoneTest {
    @get:Rule val compose = createComposeRule()

    private fun SemanticsNodeInteraction.middle(): Float = getBoundsInRoot().let { (it.top + it.bottom).value / 2 }

    @Test fun `the number of workers and their order share a line, what clears the filters stands beside the number`() {
        var filter by mutableStateOf(WorkerFilter())
        compose.setContent { XirfadNetTheme { Results(6, filter, {}, {}) } }
        val number = compose.onNodeWithText("6 résultats")
        val order = compose.onNodeWithContentDescription("Trier par, Mieux notés")
        assertEquals(order.middle(), number.middle(), 1f)
        filter = WorkerFilter(tradeId = 1)
        val clear = compose.onNodeWithText("Effacer les filtres")
        assertEquals(number.middle(), clear.middle(), 1f)
        assertTrue((clear.getBoundsInRoot().left - number.getBoundsInRoot().right) in 0.dp..12.dp)
        assertTrue(order.getBoundsInRoot().top >= clear.getBoundsInRoot().bottom)
    }

    @Test fun `figures stand on one line also when the name of one of them takes two`() {
        val figures = listOf(Stat("Offres ouvertes", "1"), Stat("Nouveaux candidats", "7"))
        compose.setContent { XirfadNetTheme { StatPanel(figures, Modifier.gutter(), compact = true) } }
        assertEquals(2, compose.onNodeWithText("Nouveaux candidats", useUnmergedTree = true).lines().size)
        assertEquals(
            compose.onNodeWithText("7", useUnmergedTree = true).getBoundsInRoot().bottom,
            compose.onNodeWithText("1", useUnmergedTree = true).getBoundsInRoot().bottom,
        )
    }

    @Test fun `the lines of a title are about equally long`() {
        val title = "Des avis liés à de vrais chantiers"
        compose.setContent { XirfadNetTheme { Text(title, Modifier.gutter(), style = MaterialTheme.typography.headlineLarge) } }
        assertEquals(listOf("Des avis liés à de ", "vrais chantiers"), compose.onNodeWithText(title).lines())
    }

    @Test fun `a link that does not fit beside the title of a card goes under it`() {
        val link: @Composable () -> Unit = { XnButton("Tout voir", {}, kind = ButtonKind.Ghost, size = ButtonSize.Small) }
        compose.setContent {
            XirfadNetTheme {
                Column(Modifier.gutter()) {
                    TitledCard("Mes offres", note = "· 4 candidatures au total", action = link) { }
                    TitledCard("Avis", action = link) { }
                }
            }
        }
        val long = compose.onNodeWithText("Mes offres · 4 candidatures au total")
        assertEquals(1, long.lines().size)
        val links = compose.onAllNodesWithText("Tout voir")
        assertTrue(links[0].getBoundsInRoot().top >= long.getBoundsInRoot().bottom)
        assertEquals(compose.onNodeWithText("Avis").middle(), links[1].middle(), 1f)
    }

    @Test fun `a longer text has room for three lines from the start`() {
        compose.setContent {
            XirfadNetTheme { FormField("", {}, R.string.apply_message, Modifier.testTag("message"), singleLine = false, rows = 2, showLabel = false) }
        }
        compose.onNodeWithTag("message").assertHeightIsEqualTo(96.dp)
    }
}
