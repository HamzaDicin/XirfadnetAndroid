package com.xirfadnet.app.ui.work

import androidx.lifecycle.SavedStateHandle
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
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.FakeUserCacheDao
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.testing.userCache
import com.xirfadnet.app.ui.admin.errors
import com.xirfadnet.app.ui.navigation.shows
import io.github.jan.supabase.SupabaseClient
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.mockk.just
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The view models behind the job pages of whoever is logged in, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class WorkPagesTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val seen = Seen()
    private val changes = Changes()
    private val notices = Notices()
    private val dao = FakeUserCacheDao()
    private val cache = userCache(dao)
    private lateinit var server: FakeServer

    private val HttpRequestData.table get() = url.encodedPath.substringAfterLast('/')

    /** What a write sent, or an empty text. */
    private val HttpRequestData.sent get() = (body as? TextContent)?.text.orEmpty()

    private fun asked(table: String, method: HttpMethod = HttpMethod.Get) = server.requests.filter { it.table == table && it.method == method }

    private fun TestScope.tools() = pageTools(auth, cache, changes, notices)

    private suspend fun TestScope.client(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): SupabaseClient {
        server = FakeServer(this, answer)
        return server.client(session("t", 50.minutes, auth.state.value.user?.userId.orEmpty()))
    }

    private suspend fun TestScope.jobs(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply) = EmployerJobsRepository(client(answer), seen)

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    /** The messages of a page, or those shown after it was left. */
    private fun TestScope.said(messages: Flow<Toast>) = mutableListOf<UiText>().also { list ->
        backgroundScope.launch { messages.collect { list += it.text } }
        runCurrent()
    }

    private fun UiText.id() = (this as UiText.Res).id

    private val wall = """{"id":"j1","employer_id":"e1","title":"Wall","status":"open","applications":[{"status":"sent"}]}"""

    // --- lists

    @Test fun `my lists are there from the last time while the connection is slow`() = runTest {
        auth.user("e1", Role.Employer)
        cache.of("e1").myJobs.write(listOf(MyJob("j1", "Wall")))
        cache.of("e1").favourites.write(listOf(WorkerSummary("w1", "Ali")))
        cache.of("e1").myApplications.write(listOf(MyApplication("a1")))
        val client = client {
            delay(20.seconds)
            json("[]")
        }
        val jobs = MyJobsViewModel(tools(), EmployerJobsRepository(client, seen))
        val saved = FavouritesViewModel(tools(), EmployerJobsRepository(client, seen))
        val applications = MyApplicationsViewModel(tools(), ApplicationsRepository(client))
        look(jobs.jobs, saved.workers, applications.applications)
        assertEquals(listOf("Wall"), jobs.jobs.value.value?.map { it.title })
        assertEquals(listOf("Ali"), saved.workers.value.value?.map { it.fullName })
        assertEquals(listOf("a1"), applications.applications.value.value?.map { it.id })
        advanceTimeBy(41.seconds)
        assertEquals("and then as they are now", emptyList<MyJob>(), jobs.jobs.value.value)
    }

    @Test fun `my jobs are loaded again when they are opened after something has changed`() = runTest {
        auth.user("e1", Role.Employer)
        val page = MyJobsViewModel(tools(), jobs { json("[$wall]") })
        val visit = launch { page.jobs.collect {} }
        runCurrent()
        visit.cancel()
        runCurrent()
        changes.announce(Topic.Jobs)
        runCurrent()
        assertEquals("nobody is looking", 1, asked("jobs").size)
        look(page.jobs)
        assertEquals(2, asked("jobs").size)
        changes.announce(Topic.Applicants)
        runCurrent()
        assertEquals(3, asked("jobs").size)
    }

    // --- my jobs

    @Test fun `a new status shows at once and is taken back when the server refuses it`() = runTest {
        auth.user("e1", Role.Employer)
        val page = MyJobsViewModel(
            tools(),
            jobs {
                if (it.method == HttpMethod.Patch) delay(5.seconds)
                if (it.method == HttpMethod.Patch) refused() else json("[$wall]")
            },
        )
        look(page.jobs)
        val said = said(page.messages)
        page.setStatus("j1", JobStatus.Filled)
        runCurrent()
        assertEquals(JobStatus.Filled, page.jobs.value.value?.single()?.status)
        assertEquals(emptyList<UiText>(), said)
        advanceTimeBy(6.seconds)
        assertEquals(JobStatus.Open, page.jobs.value.value?.single()?.status)
        assertEquals(listOf(R.string.errors_forbidden), said.map { it.id() })
    }

    @Test fun `a deleted job is gone at once and comes back when the server refuses`() = runTest {
        auth.user("e1", Role.Employer)
        var refuse = true
        val page = MyJobsViewModel(
            tools(),
            jobs {
                if (it.method == HttpMethod.Delete) delay(5.seconds)
                if (it.method == HttpMethod.Delete && refuse) refused() else json(if (refuse) "[$wall]" else "[]")
            },
        )
        look(page.jobs)
        page.delete("j1")
        runCurrent()
        assertEquals(emptyList<MyJob>(), page.jobs.value.value)
        advanceTimeBy(6.seconds)
        assertEquals(1, page.jobs.value.value?.size)
        refuse = false
        val said = said(page.messages)
        page.delete("j1")
        advanceTimeBy(6.seconds)
        assertEquals(emptyList<MyJob>(), page.jobs.value.value)
        assertEquals(listOf(R.string.myJobs_deleted), said.map { it.id() })
    }

    // --- applicants

    private val people = """[{"id":"a1","job_id":"j1","worker_id":"w1","status":"viewed"},{"id":"a2","job_id":"j1","worker_id":"w2","status":"sent"}]"""

    private fun FakeServer.job(request: HttpRequestData, status: String = "open") = when (request.table) {
        "jobs" -> json("""[{"id":"j1","employer_id":"e1","title":"Wall","status":"$status"}]""")
        "applications" -> json(people)
        "worker_directory" -> json("""[{"id":"w1","full_name":"Ali"},{"id":"w2","full_name":"Hodan"}]""")
        "profiles" -> json("""[{"id":"w1","phone":"77123456"}]""")
        else -> json("[]")
    }

    private suspend fun TestScope.applicants(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): ApplicantsViewModel {
        auth.user("e1", Role.Employer)
        val page = ApplicantsViewModel(SavedStateHandle(mapOf("jobId" to "j1")), tools(), jobs(answer), seen)
        look(page.job, page.applicants, page.ratings)
        return page
    }

    private fun ApplicantsViewModel.statuses() = applicants.value.value?.map { it.application.status }

    @Test fun `the job, its applicants and their ratings are asked for together`() = runTest {
        val page = applicants {
            delay(4.seconds)
            job(it)
        }
        advanceTimeBy(5.seconds)
        assertEquals("Wall", page.job.value.value?.title)
        assertEquals(emptyMap<String, Int>(), page.ratings.value.value)
        advanceTimeBy(4.seconds)
        assertEquals(listOf("Ali", "Hodan"), page.applicants.value.value?.map { it.worker?.fullName })
    }

    @Test fun `opening the applicants marks the new ones as seen, once`() = runTest {
        val news = changes.version(setOf(Topic.Applicants))
        val page = applicants { job(it) }
        assertEquals(listOf(ApplicationStatus.Viewed, ApplicationStatus.Viewed), page.statuses())
        val told = asked("applications", HttpMethod.Patch).single()
        assertEquals("""{"status":"viewed"}""", told.sent)
        assertEquals("in.(a2)", told.url.parameters["id"])
        assertEquals("an answer given meanwhile is not overwritten", "eq.sent", told.url.parameters["status"])
        assertTrue("my jobs count again", changes.version(setOf(Topic.Applicants)) > news)
    }

    @Test fun `accepting someone shows at once and is taken back when the server refuses it`() = runTest {
        var refuse = true
        val page = applicants {
            if (it.sent.contains("accepted")) delay(5.seconds)
            if (it.sent.contains("accepted") && refuse) refused() else job(it)
        }
        val ali = page.applicants.value.value.orEmpty().first()
        page.setStatus(ali, ApplicationStatus.Accepted)
        runCurrent()
        assertEquals(ApplicationStatus.Accepted, page.statuses()?.first())
        advanceTimeBy(6.seconds)
        assertEquals(ApplicationStatus.Viewed, page.statuses()?.first())
        refuse = false
        val said = said(page.messages)
        page.setStatus(ali, ApplicationStatus.Accepted)
        advanceTimeBy(6.seconds)
        assertEquals(ApplicationStatus.Accepted, page.statuses()?.first())
        assertEquals(listOf(R.string.applicants_accepted), said.map { it.id() })
    }

    @Test fun `an answer to an applicant arrives although the page is left at once`() = runTest {
        val page = applicants {
            if (it.sent.contains("rejected")) delay(5.seconds)
            job(it)
        }
        val later = said(notices.messages)
        val store = ViewModelStore().apply { put("page", page) }
        page.setStatus(page.applicants.value.value.orEmpty().first(), ApplicationStatus.Rejected)
        runCurrent()
        store.clear()
        advanceTimeBy(6.seconds)
        assertEquals(listOf(R.string.applicants_rejected), later.map { it.id() })
    }

    @Test fun `a rating is sent once although the button is tapped twice`() = runTest {
        val page = applicants {
            if (it.method == HttpMethod.Post) delay(5.seconds)
            job(it, status = "completed")
        }
        val said = said(page.messages)
        page.review("w1", rating = 4, comment = " Good work ")
        page.review("w1", rating = 4, comment = " Good work ")
        assertTrue(page.reviewing.value.busy)
        advanceTimeBy(6.seconds)
        assertEquals(Reviewing(), page.reviewing.value)
        assertEquals(mapOf("w1" to 4), page.ratings.value.value)
        assertTrue(asked("reviews", HttpMethod.Post).single().sent.contains("\"Good work\""))
        assertEquals(listOf(R.string.reviews_thanks), said.map { it.id() })
    }

    @Test fun `the stars of a worker who was just rated change`() = runTest {
        var rated = false
        val page = applicants {
            if (it.method == HttpMethod.Post) rated = true
            if (it.table == "worker_directory" && rated) json("""[{"id":"w1","full_name":"Ali","avg_rating":4,"review_count":1}]""") else job(it, "completed")
        }
        page.review("w1", rating = 4, comment = "")
        runCurrent()
        assertEquals(1, page.applicants.value.value?.first()?.worker?.reviewCount)
    }

    @Test fun `a refused rating is explained where it was written`() = runTest {
        val page = applicants { if (it.method == HttpMethod.Post) refused() else job(it, status = "completed") }
        val said = said(page.messages)
        page.review("w1", rating = 4, comment = "Good work")
        runCurrent()
        assertEquals(ErrorKind.Forbidden, page.reviewing.value.error?.kind)
        assertEquals(emptyList<UiText>(), said)
        assertEquals(emptyMap<String, Int>(), page.ratings.value.value)
    }

    @Test fun `a finished job shows at once as finished`() = runTest {
        val page = applicants {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            job(it, status = if (asked("jobs", HttpMethod.Patch).isEmpty()) "open" else "completed")
        }
        val said = said(page.messages)
        page.complete()
        runCurrent()
        assertEquals(JobStatus.Completed, page.job.value.value?.status)
        advanceTimeBy(12.seconds)
        assertEquals(JobStatus.Completed, page.job.value.value?.status)
        assertEquals(listOf(R.string.applicants_completedToast), said.map { it.id() })
    }

    @Test fun `the phone numbers of applicants are not written to the phone`() = runTest {
        val page = applicants { job(it) }
        assertEquals("77123456", page.applicants.value.value?.first()?.contact?.phone)
        val copy = dao.rows.values.single { it.key.contains("applicants") }
        assertTrue(copy.json.contains("Ali"))
        assertFalse(copy.json.contains("77123456"))
    }

    @Test fun `the applicants of someone else's job are not shown`() = runTest {
        seen.jobs.add(listOf(Job("j1", "e2", title = "Not mine")))
        val page = applicants {
            delay(5.seconds)
            json("[]")
        }
        assertNull(page.job.value.value)
        advanceTimeBy(6.seconds)
        assertNull(page.job.value.value)
        assertEquals(ErrorKind.NotFound, page.job.value.error?.kind)
    }

    // --- job form

    private val typed = JobForm(title = "Wall", tradeId = 1, description = "A wall of stone", locationId = 1, payAmount = "5000")

    private suspend fun TestScope.form(
        id: String? = null, handle: SavedStateHandle = SavedStateHandle(mapOf("id" to id)), answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): JobFormViewModel {
        auth.user("e1", Role.Employer)
        return JobFormViewModel(handle, tools(), jobs(answer), seen).also { look(it.state, it.job) }
    }

    @Test fun `a job that is half written is still there when Android has closed the app`() = runTest {
        val handle = SavedStateHandle(mapOf("id" to null))
        form(handle = handle) { json("[]") }.edit { typed }
        val again = form(handle = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)) { json("[]") }
        assertEquals(typed, again.state.value.form)
    }

    @Test fun `a job is edited with what the list has loaded, and what is typed meanwhile stays`() = runTest {
        seen.jobs.add(listOf(Job("j1", "e1", title = "Wall")))
        val untouched = form("j1") {
            delay(5.seconds)
            json("""[{"id":"j1","employer_id":"e1","title":"High wall"}]""")
        }
        assertEquals("Wall", untouched.state.value.form.title)
        advanceTimeBy(6.seconds)
        assertEquals("High wall", untouched.state.value.form.title)
        val typing = form("j1") {
            delay(5.seconds)
            json("""[{"id":"j1","employer_id":"e1","title":"High wall"}]""")
        }
        typing.edit { it.copy(title = "Low wall") }
        advanceTimeBy(6.seconds)
        assertEquals("Low wall", typing.state.value.form.title)
    }

    @Test fun `a job is published once although the button is tapped twice, and then opened`() = runTest {
        val before = changes.version(setOf(Topic.Jobs))
        val page = form {
            delay(5.seconds)
            json("""[{"id":"j9","is_approved":false}]""")
        }
        val said = said(page.messages)
        page.edit { typed }
        page.save()
        page.save()
        assertTrue(page.state.value.saving)
        advanceTimeBy(6.seconds)
        page.save()
        assertEquals(1, asked("jobs", HttpMethod.Post).size)
        assertEquals("j9", page.state.value.saved)
        assertEquals(listOf(R.string.jobForm_submittedForReview), said.map { it.id() })
        assertTrue("the lists load again", changes.version(setOf(Topic.Jobs)) > before)
    }

    @Test fun `a job with mistakes is not sent, and one the server refuses can be sent again`() = runTest {
        val page = form { refused() }
        page.save()
        assertEquals(setOf("title", "trade", "description", "location", "pay"), page.state.value.errors.keys)
        assertEquals(emptyList<HttpRequestData>(), server.requests)
        page.edit { typed }
        assertEquals("what is right again is not red any more", emptyMap<String, Int>(), page.state.value.errors)
        page.save()
        runCurrent()
        page.save()
        runCurrent()
        assertEquals(2, asked("jobs", HttpMethod.Post).size)
        assertNull(page.state.value.saved)
    }
}
