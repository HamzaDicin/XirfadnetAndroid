package com.xirfadnet.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.ui.components.ApplicationStatusBadge
import com.xirfadnet.app.ui.components.StarInput
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class Phase3UiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun statusBadgeShowsTheLabel() {
        compose.setContent { XirfadNetTheme { ApplicationStatusBadge(ApplicationStatus.Viewed) } }
        compose.onNodeWithText("Viewed").assertIsDisplayed()
    }

    @Test fun starInputSelectsTheTappedStar() {
        var picked = 0
        compose.setContent {
            XirfadNetTheme {
                var value by remember { mutableIntStateOf(0) }
                StarInput(value, onChange = { value = it; picked = it })
            }
        }
        compose.onNodeWithContentDescription("4").performClick()
        compose.onNodeWithContentDescription("4").assertIsSelected()
        assertEquals(4, picked)
    }
}
