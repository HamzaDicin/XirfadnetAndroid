package com.xirfadnet.app.ui.dashboard

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.messaging.UnreadCounts
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.profile.WorkerProfileData
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.data.work.DashboardRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.userCache
import io.github.jan.supabase.SupabaseClient
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The dashboards of workers and employers, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class DashboardTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val cache = userCache()
    private lateinit var server: FakeServer

    private val HttpRequestData.table get() = url.encodedPath.substringAfterLast('/')

    private suspend fun TestScope.client(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): SupabaseClient {
        server = FakeServer(this, answer)
        return server.client(session("t", 50.minutes, auth.state.value.user?.userId.orEmpty()))
    }

    private suspend fun TestScope.worker(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): WorkerDashboardViewModel {
        auth.user("w1")
        val client = client(answer)
        val page = WorkerDashboardViewModel(
            pageTools(auth, cache), ProfileRepository(client, mockk(), SupabaseModule.json()), ApplicationsRepository(client),
            DashboardRepository(client, Seen()),
            mockk { every { unread } returns MutableStateFlow(UnreadCounts()) },
        )
        look(page.worker, page.applications, page.suggested)
        return page
    }

    private fun FakeServer.worker(request: HttpRequestData, trade: Int? = 1) = when (request.table) {
        "worker_profiles" -> json("""[{"id":"w1","main_trade_id":$trade,"availability":"available"}]""")
        "applications" -> json(
            """[{"id":"a1","created_at":"2026-12-05T08:00:00+00:00","updated_at":"2026-12-05T08:00:00+00:00"},
                {"id":"a2","created_at":"2026-12-01T08:00:00+00:00","updated_at":"2026-12-09T08:00:00+00:00","status":"accepted"}]""",
        )
        "jobs" -> json("""[{"id":"j1","employer_id":"e1","title":"Wall"}]""")
        else -> json("[]")
    }

    @Test fun `a slow part of the dashboard does not hold up the others`() = runTest {
        val page = worker {
            if (it.table == "applications") delay(20.seconds)
            worker(it)
        }
        assertEquals(1, page.worker.value.value?.mainTradeId)
        assertEquals(listOf("Wall"), page.suggested.value?.value?.map { it.title })
        assertTrue(page.applications.value.loading)
        advanceTimeBy(21.seconds)
        assertEquals("the one that changed last comes first", listOf("a2", "a1"), page.applications.value.value?.map { it.id })
    }

    @Test fun `without a main trade there is nothing to suggest and nothing is asked`() = runTest {
        val page = worker { worker(it, trade = null) }
        assertNull(page.suggested.value)
        assertTrue(server.requests.none { it.table == "jobs" })
    }

    @Test fun `the availability changes at once, and back when the server refuses`() = runTest {
        var refuse = true
        val page = worker {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            if (it.method == HttpMethod.Patch && refuse) json("""{"message":"no","code":"42501"}""", HttpStatusCode.Forbidden) else worker(it)
        }
        val said = mutableListOf<UiText>()
        backgroundScope.launch { page.messages.collect { said += it } }
        page.setAvailable(false)
        runCurrent()
        assertEquals(Availability.Busy, page.worker.value.value?.availability)
        advanceTimeBy(6.seconds)
        assertEquals(Availability.Available, page.worker.value.value?.availability)
        refuse = false
        page.setAvailable(false)
        advanceTimeBy(6.seconds)
        assertEquals(Availability.Busy, page.worker.value.value?.availability)
        assertEquals(listOf(R.string.errors_forbidden, R.string.dashboard_nowBusy), said.map { (it as UiText.Res).id })
    }

    @Test fun `the dashboard is there from the last time without a connection`() = runTest {
        cache.of("w1").workerProfile.write(WorkerProfileData(WorkerProfile("w1", mainTradeId = 3), emptyList()))
        cache.of("w1").myApplications.write(listOf(MyApplication("a1")))
        cache.of("w1").suggestedJobs(3).write(listOf(Job("j3", "e1", title = "Pipes")))
        val page = worker { throw IOException("no network") }
        advanceTimeBy(30.seconds)
        assertEquals(listOf("Pipes"), page.suggested.value?.value?.map { it.title })
        assertEquals(1, page.applications.value.value?.size)
        assertEquals(ErrorKind.Network, page.worker.value.error?.kind)
    }

    @Test fun `an employer sees the jobs although the rest cannot be loaded`() = runTest {
        auth.user("e1", Role.Employer)
        val client = client {
            if (it.table != "jobs") return@client json("""{"message":"down"}""", HttpStatusCode.ServiceUnavailable)
            json("""[{"id":"j1","employer_id":"e1","title":"Wall"}]""")
        }
        val page = EmployerDashboardViewModel(
            pageTools(auth, cache), ProfileRepository(client, mockk(), SupabaseModule.json()), EmployerJobsRepository(client, Seen()),
            mockk { every { unread } returns MutableStateFlow(UnreadCounts()) },
        )
        look(page.employer, page.jobs, page.favourites)
        advanceTimeBy(30.seconds)
        assertEquals(listOf("Wall"), page.jobs.value.value?.map { it.title })
        assertNull(page.favourites.value.value)
        assertTrue(page.favourites.value.error != null)
    }
}
