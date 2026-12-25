package com.xirfadnet.app.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import kotlinx.coroutines.channels.Channel
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Somebody is logged in, but the server has not sent their profile. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class ProfilePendingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `there is a way to ask again for a profile that did not arrive`() {
        val answers = Channel<Unit>()
        var asked = 0
        compose.setContent {
            XirfadNetTheme {
                ProfilePending {
                    asked++
                    answers.receive()
                }
            }
        }
        compose.onNodeWithContentDescription("Loading…").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
        answers.trySend(Unit)
        compose.onNodeWithText("Try again").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(2, asked)
        compose.onNodeWithContentDescription("Loading…").assertIsDisplayed()
    }
}
