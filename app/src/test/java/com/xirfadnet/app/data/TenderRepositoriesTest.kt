package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.BidInput
import com.xirfadnet.app.data.model.TenderInput
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.tenders.TenderRepository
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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 5 queries: tender detail, quotes and the token RPCs. */
class TenderRepositoriesTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(vararg bodies: String): SupabaseClient =
        createSupabaseClient("https://example.supabase.co", "anon") {
            defaultSerializer = KotlinXSerializer(Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true })
            httpEngine = MockEngine { request ->
                val body = bodies.getOrElse(requests.size) { "[]" }
                requests += request
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType to listOf("application/json")))
            }
            install(Postgrest)
        }

    private fun HttpRequestData.query(): String = java.net.URLDecoder.decode(url.encodedQuery, "UTF-8")
    private fun HttpRequestData.text(): String = (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    @Test fun `signed-out visitors never select the contact columns`() = runTest {
        TenderRepository(client("""[{"id":"t1","title":"Roof"}]""")).tender("t1", signedIn = false)
        TenderRepository(client("""[{"id":"t1","contact_phone":"77 12 34 56"}]""")).tender("t1", signedIn = true)
        assertFalse(requests[0].query(), requests[0].query().contains("contact_phone"))
        assertTrue(requests[1].query(), requests[1].query().contains("contact_phone") && requests[1].query().contains("contact_email"))
    }

    @Test fun `create_tender sends every argument and an empty honeypot`() = runTest {
        val r = TenderRepository(client("""{"id":"t1","manage_token":"tok","is_approved":false}""")).create(
            TenderInput("Roof repair", "Twenty characters at least", null, 3, 1000, null, null, "Ali", "+253 77 12 34 56", null, null),
        )
        val created = (r as AppResult.Success).value
        assertEquals("tok", created.manageToken)
        assertFalse(created.isApproved)
        val req = requests.single()
        assertTrue(req.url.encodedPath, req.url.encodedPath.endsWith("/rpc/create_tender"))
        val args = Json.parseToJsonElement(req.text()).jsonObject
        assertEquals(3, args["p_location_id"]!!.jsonPrimitive.int)
        assertEquals(JsonNull, args["p_website"])
        assertEquals(JsonNull, args["p_trade_id"])
        assertEquals(JsonNull, args["p_budget_max"])
        assertEquals(12, args.size)
    }

    @Test fun `an invalid management link reads as null`() = runTest {
        assertNull((TenderRepository(client("null")).byToken("bad") as AppResult.Success).value)
    }

    @Test fun `get_tender_by_token returns the tender with its quotes`() = runTest {
        val body = """{"tender":{"id":"t1","title":"Roof","status":"open","is_approved":true},
            "bids":[{"id":"b1","amount":5000,"bidder_id":"w1","full_name":"Omar","role":"worker","created_at":"2026-12-09T10:00:00Z"}]}"""
        val m = (TenderRepository(client(body)).byToken("tok") as AppResult.Success).value!!
        assertEquals("Roof", m.tender.title)
        assertEquals(5000L, m.bids.single().amount)
        assertTrue(requests.single().text().contains(""""p_token":"tok""""))
    }

    @Test fun `status change and deletion go through the token RPCs`() = runTest {
        val repo = TenderRepository(client("", ""))
        repo.setStatus("tok", TenderStatus.Awarded)
        repo.delete("tok")
        assertTrue(requests[0].url.encodedPath.endsWith("/rpc/update_tender_by_token"))
        assertTrue(requests[0].text(), requests[0].text().contains(""""p_status":"awarded""""))
        assertTrue(requests[1].url.encodedPath.endsWith("/rpc/delete_tender_by_token"))
    }

    @Test fun `a new quote is inserted and an existing one updated by id`() = runTest {
        val repo = TenderRepository(client("", ""))
        repo.saveBid("t1", "w1", null, BidInput(5000, 3, " Hi "))
        repo.saveBid("t1", "w1", "b1", BidInput(4000, null, ""))
        assertEquals(HttpMethod.Post, requests[0].method)
        assertTrue(requests[0].text(), requests[0].text().contains(""""message":"Hi""""))
        assertEquals(HttpMethod.Patch, requests[1].method)
        assertTrue(requests[1].query(), requests[1].query().contains("id=eq.b1"))
    }

    @Test fun `a duration that is no longer given is emptied on the server`() = runTest {
        TenderRepository(client("")).saveBid("t1", "w1", "b1", BidInput(4000, null, ""))
        assertEquals(JsonNull, Json.parseToJsonElement(requests.single().text()).jsonObject["duration_days"])
    }

    @Test fun `a sent quote comes back as the server has saved it`() = runTest {
        val row = """[{"id":"b1","tender_id":"t1","bidder_id":"w1","amount":5000,"created_at":"2026-12-09T10:00:00Z"}]"""
        val sent = TenderRepository(client(row)).saveBid("t1", "w1", null, BidInput(5000, null, ""))
        assertEquals("b1", (sent as AppResult.Success).value.id)
        assertEquals("2026-12-09T10:00:00Z", sent.value.createdAt)
    }

    @Test fun `my quotes embed the tender, newest first`() = runTest {
        val body = """[{"id":"b1","amount":10,"created_at":"2026-12-09T10:00:00Z","tender":null}]"""
        val bids = (TenderRepository(client(body)).myBids("w1") as AppResult.Success).value
        assertNull(bids.single().tender)
        val q = requests.single().query()
        assertTrue(q, q.contains("tender:tenders(id,title,status)") || q.contains("tender:tenders(id, title, status)"))
        assertTrue(q, q.contains("bidder_id=eq.w1") && q.contains("order=created_at.desc"))
    }

    @Test fun `my_tenders and the bid count are RPCs`() = runTest {
        val repo = TenderRepository(client("""[{"id":"t1","manage_token":"tok","bid_count":2}]""", "4"))
        assertEquals(2, (repo.myTenders() as AppResult.Success).value.single().bidCount)
        assertEquals(4, (repo.bidCount("t1") as AppResult.Success).value)
        assertTrue(requests[0].url.encodedPath.endsWith("/rpc/my_tenders"))
        assertTrue(requests[1].url.encodedPath.endsWith("/rpc/tender_bid_count"))
    }
}
