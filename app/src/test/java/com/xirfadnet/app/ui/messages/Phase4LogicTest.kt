package com.xirfadnet.app.ui.messages

import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.mergeMessages
import com.xirfadnet.app.ui.navigation.badgeText
import com.xirfadnet.app.ui.notifications.NotificationTarget
import com.xirfadnet.app.ui.notifications.notificationTarget
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Notification links (lib/notifications.ts), message merging and the badge text. */
class Phase4LogicTest {
    private fun note(type: String, vararg data: Pair<String, String>) = AppNotification(
        id = "n1",
        userId = "u1",
        type = type,
        data = buildJsonObject { data.forEach { (k, v) -> put(k, v) } },
        createdAt = "2026-12-09T10:00:00Z",
    )

    @Test fun `each notification type opens the page of the website`() {
        assertEquals(NotificationTarget.Applicants("j1"), notificationTarget(note("application_new", "job_id" to "j1"), Role.Employer))
        assertEquals(NotificationTarget.MyApplications, notificationTarget(note("application_status"), Role.Worker))
        assertEquals(NotificationTarget.Chat("c1"), notificationTarget(note("message_new", "conversation_id" to "c1"), Role.Worker))
        assertEquals(NotificationTarget.ProfileEdit, notificationTarget(note("review_new"), Role.Worker))
        assertEquals(NotificationTarget.Dashboard, notificationTarget(note("review_new"), Role.Employer))
        assertEquals(NotificationTarget.Verification, notificationTarget(note("verification_rejected"), Role.Worker))
        assertEquals(NotificationTarget.MyTenders, notificationTarget(note("tender_bid"), Role.Employer))
        assertEquals(NotificationTarget.Notifications, notificationTarget(note("something_new"), Role.Worker))
        assertEquals(NotificationTarget.Notifications, notificationTarget(note("message_new"), Role.Worker))
    }

    @Test fun `numbers in data read as text and blanks as missing`() {
        val n = note("review_new").copy(data = buildJsonObject { put("rating", JsonPrimitive(5)); put("job_title", "") })
        assertEquals("5", n.value("rating"))
        assertNull(n.value("job_title"))
        assertNull(n.value("missing"))
    }

    @Test fun `merging keeps one copy per id, oldest first, with the newest read mark`() {
        val a = Message("m1", "c1", "u1", "one", createdAt = "2026-12-09T10:00:00Z")
        val b = Message("m2", "c1", "u2", "two", createdAt = "2026-12-09T10:01:00Z")
        val merged = mergeMessages(listOf(b, a), listOf(a.copy(readAt = "2026-12-09T10:05:00Z")))
        assertEquals(listOf("m1", "m2"), merged.map { it.id })
        assertEquals("2026-12-09T10:05:00Z", merged.first().readAt)
    }

    @Test fun `badges show up to nine, then nine plus`() {
        assertEquals("3", badgeText(3))
        assertEquals("9", badgeText(9))
        assertEquals("9+", badgeText(12))
    }
}
