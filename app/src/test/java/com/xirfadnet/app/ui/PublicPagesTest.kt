package com.xirfadnet.app.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.Toast
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.market.StatsRepository
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.PublicStats
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.FakeUserCacheDao
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.loaders
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.publicCache
import com.xirfadnet.app.testing.reference
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.ui.home.HomeViewModel
import com.xirfadnet.app.ui.jobs.JobDetailViewModel
import com.xirfadnet.app.ui.jobs.JobsViewModel
import com.xirfadnet.app.ui.navigation.shows
import com.xirfadnet.app.ui.workers.WorkerDetailViewModel
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The view models behind the public pages, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class PublicPagesTest {
    @get:Rule val main = MainDispatcherRule()

    private val config = SupabaseConfig("https://example.supabase.co", "anon", "https://example.com")
    private val auth = FakeAuthRepository()
    private val seen = Seen()
    private val changes = Changes()
    private val messages = mutableListOf<UiText>()

    /** Messages of pages that were left meanwhile. */
    private val notices = Notices()
    private var open: CoroutineScope? = null

    /** The user goes on to another page, and this one is gone. */
    private fun TestScope.leave(page: ViewModel) {
        backgroundScope.launch { notices.messages.map { it.text }.toList(messages) }
        open?.cancel()
        ViewModelStore().apply { put("page", page) }.clear()
        runCurrent()
    }

    private fun TestScope.show(toasts: Flow<Toast>, vararg states: Flow<*>) {
        val page = CoroutineScope(backgroundScope.coroutineContext + kotlinx.coroutines.Job()).also { open = it }
        states.forEach { state -> page.launch { state.collect {} } }
        page.launch { toasts.map { it.text }.toList(messages) }
        runCurrent()
    }

    private suspend fun TestScope.jobPage(server: FakeServer): JobDetailViewModel {
        val client = server.client(stored = session("t", expiresIn = 50.minutes))
        val page = JobDetailViewModel(
            SavedStateHandle(mapOf("id" to "j1")), JobsRepository(client, seen), ApplicationsRepository(client),
            pageTools(auth, changes = changes, notices = notices), seen, config,
        )
        show(page.messages, page.job, page.application)
        return page
    }

    private suspend fun TestScope.workerPage(server: FakeServer): WorkerDetailViewModel {
        val client = server.client(stored = session("t", expiresIn = 50.minutes))
        val page = WorkerDetailViewModel(
            SavedStateHandle(mapOf("id" to "w1")), WorkersRepository(client, seen), pageTools(auth, changes = changes, notices = notices), seen, config,
        )
        show(page.messages, page.worker, page.extras, page.reviews, page.contact, page.favourite)
        return page
    }

    @Test fun `a job opened from a list is there at once and then refreshed`() = runTest {
        seen.jobs.add(listOf(Job("j1", "e1", title = "Wall")))
        val page = jobPage(
            FakeServer(this) {
                delay(10.seconds)
                json("""[{"id":"j1","employer_id":"e1","title":"High wall"}]""")
            },
        )
        assertEquals("Wall", page.job.value.value?.title)
        advanceTimeBy(11.seconds)
        assertEquals("High wall", page.job.value.value?.title)
    }

    @Test fun `a job that is gone is not found`() = runTest {
        val page = jobPage(FakeServer(this) { json("[]") })
        assertNull(page.job.value.value)
        assertEquals(ErrorKind.NotFound, page.job.value.error?.kind)
    }

    @Test fun `an application is shown as sent although the connection is lost right after it`() = runTest {
        auth.user("w1")
        var sent = false
        val page = jobPage(
            FakeServer(this) { request ->
                val path = request.url.encodedPath
                when {
                    path.endsWith("/jobs") -> json("""[{"id":"j1","employer_id":"e1"}]""")
                    request.method == HttpMethod.Post -> {
                        sent = true
                        json("""[{"id":"a1","job_id":"j1","worker_id":"w1","message":"Hello","status":"sent"}]""", HttpStatusCode.Created)
                    }
                    sent -> json("{}", HttpStatusCode.BadGateway)
                    else -> json("[]")
                }
            },
        )
        assertNull(page.application.value.value?.application)
        page.message.value = "Hello"
        page.apply()
        runCurrent()
        assertEquals(ApplicationStatus.Sent, page.application.value.value?.application?.status)
        assertEquals("", page.message.value)
        assertEquals(listOf(UiText.Res(R.string.apply_sent)), messages)
    }

    @Test fun `an application is sent once however often the button is tapped`() = runTest {
        auth.user("w1")
        val server = FakeServer(this) { request ->
            if (request.method == HttpMethod.Post) {
                delay(5.seconds)
                json("""[{"id":"a1","job_id":"j1","worker_id":"w1"}]""", HttpStatusCode.Created)
            } else {
                json("[]")
            }
        }
        val page = jobPage(server)
        repeat(3) { page.apply() }
        advanceTimeBy(6.seconds)
        assertEquals(1, server.requests.count { it.method == HttpMethod.Post })
    }

    @Test fun `an application is sent although the worker leaves the page`() = runTest {
        auth.user("w1")
        val server = FakeServer(this) { request ->
            if (request.method == HttpMethod.Post) {
                delay(5.seconds)
                json("""[{"id":"a1","job_id":"j1","worker_id":"w1"}]""", HttpStatusCode.Created)
            } else {
                json("[]")
            }
        }
        val page = jobPage(server)
        val news = changes.version(setOf(Topic.Applications))
        page.apply()
        runCurrent()
        leave(page)
        assertEquals(emptyList<UiText>(), messages)
        advanceTimeBy(6.seconds)
        assertEquals(listOf(UiText.Res(R.string.apply_sent)), messages)
        assertNotEquals("the list of applications is loaded again", news, changes.version(setOf(Topic.Applications)))
    }

    @Test fun `someone who logs in on the page of a job sees their application`() = runTest {
        val server = FakeServer(this) { request ->
            json(if (request.url.encodedPath.endsWith("/jobs")) """[{"id":"j1","employer_id":"e1"}]""" else """[{"id":"a1","job_id":"j1","worker_id":"w1"}]""")
        }
        val page = jobPage(server)
        assertNull(page.application.value.value?.application)
        assertEquals("nothing is asked for a visitor", 1, server.requests.size)
        auth.user("w1")
        runCurrent()
        assertEquals("a1", page.application.value.value?.application?.id)
    }

    @Test fun `a worker opened from a list is there at once, their pictures and reviews follow`() = runTest {
        seen.workers.add(listOf(WorkerSummary("w1", "Ali Hassan")))
        val page = workerPage(
            FakeServer(this) { request ->
                delay(10.seconds)
                when {
                    request.url.encodedPath.endsWith("/worker_directory") -> json("""[{"id":"w1","full_name":"Ali Hassan"}]""")
                    request.url.encodedPath.endsWith("/worker_profiles") -> json("""[{"portfolio_photos":["https://example.com/1.webp"],"certificates":[]}]""")
                    else -> json("[]")
                }
            },
        )
        assertEquals("Ali Hassan", page.worker.value.value?.fullName)
        assertNull(page.extras.value.value)
        advanceTimeBy(11.seconds)
        assertEquals(1, page.extras.value.value?.portfolioPhotos?.size)
        assertEquals(0, page.reviews.value.value?.size)
    }

    @Test fun `phone numbers are only asked for by someone who is logged in`() = runTest {
        val server = FakeServer(this) { request ->
            json(if (request.url.encodedPath.endsWith("/profiles")) """[{"phone":"+253 77 12 34 56"}]""" else "[]")
        }
        val page = workerPage(server)
        assertTrue(server.requests.none { it.url.encodedPath.endsWith("/profiles") })
        assertNull(page.contact.value)
        auth.user("e1", Role.Employer)
        runCurrent()
        assertEquals("+253 77 12 34 56", page.contact.value?.phone)
        auth.signOut()
        runCurrent()
        assertNull(page.contact.value)
    }

    @Test fun `a favourite is marked at once and unmarked when the server refuses`() = runTest {
        auth.user("e1", Role.Employer)
        val page = workerPage(
            FakeServer(this) { request ->
                if (request.method == HttpMethod.Post) {
                    delay(5.seconds)
                    json("""{"code":"42501","message":"new row violates row-level security policy"}""", HttpStatusCode.Forbidden)
                } else {
                    json("[]")
                }
            },
        )
        assertEquals(false, page.favourite.value)
        page.toggleFavourite()
        runCurrent()
        assertEquals(true, page.favourite.value)
        advanceTimeBy(6.seconds)
        assertEquals(false, page.favourite.value)
        assertEquals(1, messages.size)
    }

    @Test fun `the last tap on the heart counts, also when it comes before the first answer`() = runTest {
        auth.user("e1", Role.Employer)
        val server = FakeServer(this) { request ->
            delay(5.seconds)
            when (request.method) {
                HttpMethod.Post, HttpMethod.Delete -> json("", HttpStatusCode.Created)
                else -> json("[]")
            }
        }
        val page = workerPage(server)
        advanceTimeBy(6.seconds)
        page.toggleFavourite()
        runCurrent()
        page.toggleFavourite()
        runCurrent()
        assertEquals(false, page.favourite.value)
        advanceTimeBy(11.seconds)
        assertEquals(listOf(HttpMethod.Post, HttpMethod.Delete), server.requests.map { it.method }.filter { it != HttpMethod.Get })
        assertEquals(false, page.favourite.value)
    }

    @Test fun `a worker is saved although the employer leaves the page`() = runTest {
        auth.user("e1", Role.Employer)
        val page = workerPage(
            FakeServer(this) { request ->
                if (request.method == HttpMethod.Post) {
                    delay(5.seconds)
                    json("", HttpStatusCode.Created)
                } else {
                    json("[]")
                }
            },
        )
        val news = changes.version(setOf(Topic.Favourites))
        page.toggleFavourite()
        runCurrent()
        leave(page)
        advanceTimeBy(6.seconds)
        assertEquals(listOf(UiText.Res(R.string.favourites_added)), messages)
        assertNotEquals("the list of saved workers is loaded again", news, changes.version(setOf(Topic.Favourites)))
    }

    @Test fun `without a network the home page shows what it had last time`() = runTest {
        val saved = publicCache(FakeUserCacheDao())
        saved.stats.write(PublicStats(workers = 128))
        saved.latestJobs.write(listOf(Job("j1", "e1", title = "Wall")))
        val client = FakeServer(this) { json("{}", HttpStatusCode.BadGateway) }.client(stored = null)
        val home = HomeViewModel(
            loaders(), saved, reference(), StatsRepository(client), JobsRepository(client), WorkersRepository(client), TendersRepository(client),
        )
        look(home.stats, home.jobs, home.workers)
        assertEquals(128L, home.stats.value.value?.workers)
        assertEquals("Wall", home.jobs.value.value?.single()?.title)
        assertNull(home.workers.value.value)
        assertEquals(false, home.workers.value.loading)
    }

    @Test fun `the search waits until the user stops typing`() = runTest {
        val server = FakeServer(this) { json("""[{"id":"j1","employer_id":"e1"}]""", range = "0-0/1") }
        val page = JobsViewModel(SavedStateHandle(), JobsRepository(server.client(stored = null)), reference(), loaders(), publicCache())
        look(page.jobs)
        assertEquals(1, server.requests.size)
        "mason".indices.forEach {
            page.setQuery("mason".take(it + 1))
            advanceTimeBy(0.2.seconds)
        }
        assertEquals(1, server.requests.size)
        advanceTimeBy(0.3.seconds)
        assertEquals(2, server.requests.size)
        assertTrue(server.requests.last().url.encodedQuery.contains("mason"))
        assertEquals("mason", page.filter.value.q)
    }

    @Test fun `chosen filters are still there when Android closes the app in the background`() = runTest {
        val handle = SavedStateHandle(mapOf("trade" to 3))
        val client = FakeServer(this) { json("[]", range = "*/0") }.client(stored = null)
        fun page(handle: SavedStateHandle) = JobsViewModel(handle, JobsRepository(client), reference(), loaders(), publicCache())
        val before = page(handle)
        assertEquals(3, before.filter.value.tradeId)
        before.setTrade(null)
        before.setPay(PayType.Fixed)
        val after = page(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null))
        assertNull(after.filter.value.tradeId)
        assertEquals(PayType.Fixed, after.filter.value.pay)
    }
}
