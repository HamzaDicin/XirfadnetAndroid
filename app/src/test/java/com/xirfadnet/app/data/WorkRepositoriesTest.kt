package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.work.ApplicationsRepository
import com.xirfadnet.app.data.work.DashboardRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Phase 3 queries: applications, an employer's jobs and the applicant list. */
class WorkRepositoriesTest {
    private val requests = CopyOnWriteArrayList<HttpRequestData>()

    private fun client(vararg bodies: String, status: HttpStatusCode = HttpStatusCode.OK): SupabaseClient =
        client(status) { bodies.getOrElse(requests.size) { "[]" } }

    /** For requests that are sent at the same time: the answer depends on the table, not on which one comes first. */
    private fun tables(vararg rows: Pair<String, String>): SupabaseClient =
        client(HttpStatusCode.OK) { request -> rows.toMap()[request.url.encodedPath.substringAfterLast('/')] ?: "[]" }

    private fun client(status: HttpStatusCode, answer: (HttpRequestData) -> String): SupabaseClient =
        createSupabaseClient("https://example.supabase.co", "anon") {
            defaultSerializer = KotlinXSerializer(Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true })
            httpEngine = MockEngine { request ->
                val body = answer(request)
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType to listOf("application/json")))
            }
            install(Postgrest)
        }

    private fun HttpRequestData.query(): String = java.net.URLDecoder.decode(url.encodedQuery, "UTF-8")
    private fun HttpRequestData.text(): String = (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    @Test fun `my jobs embed the application statuses and count the new ones`() = runTest {
        val body = """[{"id":"j1","employer_id":"e1","title":"Mason","applications":[{"status":"sent"},{"status":"viewed"},{"status":"sent"}]}]"""
        val jobs = (EmployerJobsRepository(client(body), Seen()).mine("e1") as AppResult.Success).value
        assertEquals(2, jobs.single().newApplicants)
        val q = requests.single().query()
        assertTrue(q, q.contains("select=*,applications(status)"))
        assertTrue(q, q.contains("employer_id=eq.e1"))
        assertTrue(q, q.contains("order=created_at.desc"))
    }

    @Test fun `the pages of my jobs and of suggested jobs open with what the list has loaded`() = runTest {
        val seen = Seen()
        val row = """[{"id":"%s","employer_id":"e1","title":"Mason","workers_needed":3,"applications":[]}]"""
        EmployerJobsRepository(tables("jobs" to row.format("j1")), seen).mine("e1")
        DashboardRepository(tables("jobs" to row.format("j2")), seen).suggestedJobs(1)
        assertEquals(listOf(3, 3), listOf("j1", "j2").map { seen.jobs[it]?.workersNeeded })
    }

    @Test fun `marking applications viewed patches only those ids`() = runTest {
        EmployerJobsRepository(client("[]"), Seen()).markViewed(listOf("a1", "a2"))
        val req = requests.single()
        assertEquals(HttpMethod.Patch, req.method)
        assertTrue(req.url.encodedPath.endsWith("/applications"))
        assertTrue(req.query(), req.query().contains("id=in.(a1,a2)"))
        assertEquals("""{"status":"viewed"}""", req.text())
    }

    @Test fun `marking nothing sends nothing`() = runTest {
        EmployerJobsRepository(client(), Seen()).markViewed(emptyList())
        assertTrue(requests.isEmpty())
    }

    @Test fun `applicants join the directory row and the phone numbers`() = runTest {
        val apps = """[{"id":"a1","job_id":"j1","worker_id":"w1","message":"Hi","status":"sent","created_at":"2026-12-01T10:00:00Z"}]"""
        val workers = """[{"id":"w1","full_name":"Omar"}]"""
        val phones = """[{"id":"w1","phone":"77000000","whatsapp":"77000001"}]"""
        val repo = EmployerJobsRepository(tables("applications" to apps, "worker_directory" to workers, "profiles" to phones), Seen())
        val list = (repo.applicants("j1") as AppResult.Success).value
        val a = list.single()
        assertEquals(ApplicationStatus.Sent, a.application.status)
        assertEquals("Omar", a.worker?.fullName)
        assertEquals("77000001", a.contact?.whatsapp)
        assertEquals(3, requests.size)
        assertTrue(requests.drop(1).all { it.query().contains("id=in.(w1)") })
    }

    @Test fun `applying inserts the worker's message and gives the application back`() = runTest {
        val r = ApplicationsRepository(client("""[{"id":"a1","job_id":"j1","worker_id":"w1","status":"sent"}]""")).apply("j1", "w1", "  I can start Monday ")
        assertEquals("a1", (r as AppResult.Success).value.id)
        val req = requests.single()
        assertEquals(HttpMethod.Post, req.method)
        val text = req.text()
        assertTrue(text, text.contains(""""job_id":"j1"""") && text.contains(""""message":"I can start Monday""""))
    }

    @Test fun `a refused application is a failure`() = runTest {
        val body = """{"code":"P0001","message":"job_not_open"}"""
        val r = ApplicationsRepository(client(body, status = HttpStatusCode.BadRequest)).apply("j1", "w1", "")
        assertTrue(r is AppResult.Failure)
    }
}
