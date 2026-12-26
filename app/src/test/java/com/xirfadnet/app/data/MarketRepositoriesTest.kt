package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.market.JobFilter
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.market.TenderFilter
import com.xirfadnet.app.data.market.TendersRepository
import com.xirfadnet.app.data.market.WorkerFilter
import com.xirfadnet.app.data.market.WorkerSort
import com.xirfadnet.app.data.market.WorkersRepository
import com.xirfadnet.app.data.market.sanitizeSearch
import com.xirfadnet.app.data.messaging.NotificationsRepository
import com.xirfadnet.app.data.model.AppNotification
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.WorkerSummary
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the PostgREST queries the repositories send, and how the replies are read. */
class MarketRepositoriesTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(body: String, range: String = "0-0/1", status: HttpStatusCode = HttpStatusCode.OK): SupabaseClient =
        createSupabaseClient("https://example.supabase.co", "anon") {
            defaultSerializer = KotlinXSerializer(Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true })
            httpEngine = MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ContentRange to listOf(range)))
            }
            install(Postgrest)
        }

    private fun query(): String = requests.single().url.encodedQuery.let { java.net.URLDecoder.decode(it, "UTF-8") }

    @Test fun `jobs page filters open approved jobs and reads the total`() = runTest {
        val body = """[{"id":"j1","employer_id":"e1","title":"Mason","pay_type":"fixed","pay_amount":5000,
            "employer":{"id":"e1","full_name":"Ali","employer_profiles":{"employer_type":"company","company_name":"ACME"}}}]"""
        val repo = JobsRepository(client(body, "0-0/37"))
        val r = repo.page(JobFilter(q = "wall, (50%)", tradeId = 3, pay = PayType.Fixed), offset = 12, limit = 12)
        val page = (r as AppResult.Success).value
        assertEquals(37, page.total)
        assertEquals("ACME", page.rows.single().employer?.displayName)
        assertEquals(PayType.Fixed, page.rows.single().payType)
        val q = query()
        assertTrue(q, q.contains("status=eq.open"))
        assertTrue(q, q.contains("is_approved=eq.true"))
        assertTrue(q, q.contains("trade_id=eq.3"))
        assertTrue(q, q.contains("pay_type=eq.fixed"))
        assertTrue(q, q.contains("title.ilike.%wall   50%"))
        assertTrue(q, q.contains("order=created_at.desc"))
        assertTrue(q, q.contains("offset=12") && q.contains("limit=12"))
    }

    @Test fun `workers page uses the directory view with its filters`() = runTest {
        val repo = WorkersRepository(client("[]", "*/0"))
        val filter = WorkerFilter(tradeId = 4, minYears = 5, availableOnly = true, verifiedOnly = true, sort = WorkerSort.Rating)
        val page = (repo.page(filter, 0, 12) as AppResult.Success).value
        assertEquals(0, page.total)
        val req = requests.single()
        assertTrue(req.url.encodedPath.endsWith("/worker_directory"))
        val q = query()
        assertTrue(q, q.contains("trade_ids=cs.{4}"))
        assertTrue(q, q.contains("years_experience=gte.5"))
        assertTrue(q, q.contains("availability=eq.available"))
        assertTrue(q, q.contains("is_verified=eq.true"))
        assertTrue(q, q.contains("avg_rating.desc"))
    }

    @Test fun `what a list has loaded is known to the page that opens from it`() = runTest {
        val seen = Seen()
        JobsRepository(client("""[{"id":"j1","employer_id":"e1","title":"Mason"},{"id":"j2","employer_id":"e1"}]"""), seen).page(JobFilter(), 0, 12)
        WorkersRepository(client("""[{"id":"w1","full_name":"Ali"}]"""), seen).featured()
        TendersRepository(client("""[{"id":"t1","title":"Roof"}]"""), seen).latestOpen()
        assertEquals("Mason", seen.jobs["j1"]?.title)
        assertEquals("Ali", seen.workers["w1"]?.fullName)
        assertEquals("Roof", seen.tenders["t1"]?.title)
        assertNull(seen.jobs["w1"])
    }

    @Test fun `only the latest rows are kept, with their newest content`() = runTest {
        val seen = Seen()
        fun rows(ids: IntRange, title: String) = ids.map { Job(id = "j$it", employerId = "e1", title = title) }
        seen.jobs.add(rows(1..300, "old"))
        seen.jobs.add(rows(1..10, "new"))
        seen.jobs.add(rows(301..500, "old"))
        assertEquals("new", seen.jobs["j10"]?.title)
        assertNull(seen.jobs["j11"])
    }

    @Test fun `a list that has become shorter meanwhile just ends`() = runTest {
        val refusal = """{"code":"PGRST103","details":"An offset of 24 was requested, but there are only 20 rows.","hint":null,
            "message":"Requested range not satisfiable"}"""
        fun shorter() = client(refusal, "*/20", HttpStatusCode.RequestedRangeNotSatisfiable)
        assertEquals(AppResult.Success(Page<Job>(emptyList(), 24)), JobsRepository(shorter()).page(JobFilter(), 24, 12))
        assertEquals(AppResult.Success(Page<WorkerSummary>(emptyList(), 24)), WorkersRepository(shorter()).page(WorkerFilter(), 24, 12))
        assertEquals(AppResult.Success(Page<Tender>(emptyList(), 24)), TendersRepository(shorter()).page(TenderFilter(), 24, 12))
        assertEquals(AppResult.Success(Page<AppNotification>(emptyList(), 24)), NotificationsRepository(shorter()).page("u1", 24, 20))
    }

    @Test fun `a permission error becomes a failure, not a crash`() = runTest {
        val body = """{"code":"42501","message":"permission denied for table jobs"}"""
        val r = JobsRepository(client(body, status = HttpStatusCode.Forbidden)).page(JobFilter(), 0, 12)
        assertTrue(r is AppResult.Failure)
    }

    @Test fun `search text loses the characters PostgREST filters treat specially`() {
        assertEquals("a  b    c", sanitizeSearch(" a,(b) % c "))
    }

    @Test fun `employer display name falls back to the person`() {
        val e = com.xirfadnet.app.data.model.JobEmployer("1", "Ali", null, com.xirfadnet.app.data.model.EmployerSummary(EmployerType.Individual, "X"))
        assertEquals("Ali", e.displayName)
    }
}
