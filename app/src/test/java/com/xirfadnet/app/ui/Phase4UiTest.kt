package com.xirfadnet.app.ui

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.ui.notifications.notificationText
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class Phase4UiTest {
    @get:Rule val compose = createComposeRule()

    private fun show(type: String, vararg data: Pair<String, String>) {
        val n = AppNotification("n1", "u1", type, buildJsonObject { data.forEach { (k, v) -> put(k, v) } }, createdAt = "2026-12-09T10:00:00Z")
        compose.setContent { XirfadNetTheme { Text(notificationText(n)) } }
    }

    @Test fun applicationStatusUsesTheTranslatedStatus() {
        show("application_status", "job_title" to "Mason", "status" to "accepted")
        compose.onNodeWithText("Your application to “Mason” is now: Accepted").assertIsDisplayed()
    }

    @Test fun missingSenderFallsBackToSomeone() {
        show("message_new")
        compose.onNodeWithText("New message from Someone").assertIsDisplayed()
    }
}
