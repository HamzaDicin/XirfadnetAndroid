package com.xirfadnet.app.core

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.ImageCompressor
import com.xirfadnet.app.data.storage.StoragePaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.util.TimeZone
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class HelpersTest {
    private val now = Instant.parse("2026-12-09T12:00:00Z")

    @Test fun `time ago follows the website thresholds`() {
        assertEquals("", Formatters.timeAgo(null, AppLanguage.EN, now))
        assertEquals("30 seconds ago", Formatters.timeAgo("2026-12-09T11:59:30Z", AppLanguage.EN, now))
        assertEquals("5 minutes ago", Formatters.timeAgo("2026-12-09T11:55:00+00:00", AppLanguage.EN, now))
        assertEquals("yesterday", Formatters.timeAgo("2026-12-08T12:00:00Z", AppLanguage.EN, now))
        assertEquals("3 days ago", Formatters.timeAgo("2026-12-06T12:00:00Z", AppLanguage.EN, now))
        assertTrue(Formatters.timeAgo("2026-12-09T11:55:00Z", AppLanguage.FR, now).contains("5"))
        assertEquals("avant-hier", Formatters.timeAgo("2026-12-07T12:00:00Z", AppLanguage.FR, now))
        assertEquals("2 days ago", Formatters.timeAgo("2026-12-07T12:00:00Z", AppLanguage.EN, now))
    }

    @Test fun `plain dates are not shifted by the time zone`() {
        assertEquals("9 Dec 2026", Formatters.date("2026-12-09", AppLanguage.EN))
        assertEquals("", Formatters.date("", AppLanguage.EN))
        val zone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Djibouti"))
        try {
            assertEquals("20 Dec 2026, 11:05", Formatters.dateTime("2026-12-20T08:05:00Z", AppLanguage.EN))
            assertEquals("20 déc. 2026, 11:05", Formatters.dateTime("2026-12-20T08:05:00Z", AppLanguage.FR))
            val arabic = Formatters.dateTime("2026-12-20T08:05:00Z", AppLanguage.AR)
            assertEquals(Formatters.date("2026-12-20", AppLanguage.AR) + "، " + Formatters.time("2026-12-20T08:05:00Z", AppLanguage.AR), arabic)
            assertEquals("", Formatters.dateTime(null, AppLanguage.EN))
        } finally {
            TimeZone.setDefault(zone)
        }
    }

    @Test fun `storage paths follow the website naming`() {
        val path = StoragePaths.newPath("uid", "WEBP", nowMs = 1_000, random = Random(1))
        assertTrue(path, Regex("""uid/1000-[a-z0-9]{6}\.webp""").matches(path))
        val url = "https://x.supabase.co/storage/v1/object/public/portfolio/uid/1-abc%20d.webp"
        assertEquals("uid/1-abc d.webp", StoragePaths.pathFromPublicUrl(url, Bucket.Portfolio))
        assertNull(StoragePaths.pathFromPublicUrl(url, Bucket.Avatars))
        assertEquals("pdf", StoragePaths.extension("Statuts.PDF", null))
        assertEquals("pdf", StoragePaths.extension(null, "application/pdf"))
        assertEquals("bin", StoragePaths.extension("noext", "image/heic"))
    }

    @Test fun `images are fitted inside the bucket size`() {
        assertEquals(512 to 256, ImageCompressor.fit(2048, 1024, 512))
        assertEquals(300 to 200, ImageCompressor.fit(300, 200, 512))
        assertEquals(1, ImageCompressor.sampleSize(1000, 800, 512))
        assertEquals(4, ImageCompressor.sampleSize(4000, 3000, 1000))
    }
}
