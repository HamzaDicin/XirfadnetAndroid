package com.xirfadnet.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.ui.admin.weekLabel
import com.xirfadnet.app.ui.components.SwitchRow
import com.xirfadnet.app.ui.components.TabItem
import com.xirfadnet.app.ui.components.UnderlineTabs
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class Phase6UiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchRowTogglesFromTheWholeRow() {
        compose.setContent {
            XirfadNetTheme {
                var on by remember { mutableStateOf(false) }
                SwitchRow("Show the banner", on, { on = it })
            }
        }
        compose.onNodeWithText("Show the banner").assertIsOff()
        compose.onNodeWithText("Show the banner").performClick()
        compose.onNodeWithText("Show the banner").assertIsOn()
    }

    @Test fun weekLabelsAreDayAndShortMonth() {
        val en = weekLabel("2026-11-30", AppLanguage.EN)
        assertTrue(en, en.contains("Nov") && en.contains("30") && !en.contains("2026"))
        assertTrue(weekLabel("2026-11-30T00:00:00+00:00", AppLanguage.FR).startsWith("30"))
        assertEquals("bad", weekLabel("bad", AppLanguage.EN))
    }

    @Test fun tabsMarkTheSelectedOne() {
        compose.setContent { XirfadNetTheme { UnderlineTabs(listOf(TabItem("Open"), TabItem("Resolved")), 1, {}) } }
        compose.onNodeWithText("Resolved").assertIsSelected()
    }
}
