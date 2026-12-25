package com.xirfadnet.app.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.model.Inbox
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.testing.userCache
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserCacheTest {
    private lateinit var db: AppDatabase
    private lateinit var cache: UserCache

    private val jobs = listOf(MyJob(id = "j1", title = "Mason"))

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        cache = UserCache(db.userCache(), SupabaseModule.json())
    }

    @After fun tearDown() = db.close()

    @Test fun `each user has their own copy`() = runBlocking {
        cache.of("u1").myJobs.write(jobs)
        assertEquals(jobs, cache.of("u1").myJobs.read())
        assertNull(cache.of("u2").myJobs.read())
    }

    @Test fun `sign-out removes the user's lists but not what anyone may see`() = runBlocking {
        val dao = db.reference()
        dao.putJson(CachedJson("site_settings", "{}", 0))
        val public = PublicCache(db.userCache(), SupabaseModule.json())
        public.latestJobs.write(listOf(Job(id = "j1", employerId = "e1", title = "Mason")))
        cache.of("u1").myJobs.write(jobs)
        cache.of("u1").inbox.write(Inbox(emptyList(), mapOf("c1" to 2)))
        assertEquals(mapOf("c1" to 2), cache.of("u1").inbox.read()?.unread)
        cache.clear()
        assertNull(cache.of("u1").myJobs.read())
        assertNull(cache.of("u1").inbox.read())
        assertTrue(db.userCache().get("site_settings") != null)
        assertEquals("Mason", public.latestJobs.read()?.single()?.title)
    }

    @Test fun `an unreadable copy counts as no copy`() = runBlocking {
        db.userCache().put(CachedJson("user:u1:myJobs", "not json", 0))
        assertNull(cache.of("u1").myJobs.read())
    }
}
