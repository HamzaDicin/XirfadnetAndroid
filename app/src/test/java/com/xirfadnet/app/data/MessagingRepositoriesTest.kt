package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.data.messaging.NotificationsRepository
import com.xirfadnet.app.data.model.Message
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Phase 4 queries: conversations, messages, RPCs and notifications. */
class MessagingRepositoriesTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(vararg bodies: String, status: HttpStatusCode = HttpStatusCode.OK, range: String = "0-0/1"): SupabaseClient =
        createSupabaseClient("https://example.supabase.co", "anon") {
            defaultSerializer = KotlinXSerializer(Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true })
            httpEngine = MockEngine { request ->
                val body = bodies.getOrElse(requests.size) { "[]" }
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ContentRange to listOf(range)))
            }
            install(Postgrest)
        }

    private fun HttpRequestData.query(): String = java.net.URLDecoder.decode(url.encodedQuery, "UTF-8")
    private fun HttpRequestData.text(): String = (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    @Test fun `inbox lists both sides and counts unread incoming messages`() = runTest {
        val convs = """[{"id":"c1","worker_id":"w1","employer_id":"e1","last_message":"Hi","last_message_at":"2026-12-09T10:00:00Z",
            "worker":{"id":"w1","full_name":"Omar"},"employer":{"id":"e1","full_name":"ACME"},"job":{"id":"j1","title":"Mason"}},
            {"id":"c2","worker_id":"w1","employer_id":"e2"}]"""
        val unread = """[{"conversation_id":"c1"},{"conversation_id":"c1"},{"conversation_id":"c2"}]"""
        val server = FakeServer(this) { json(if (it.table == "conversations") convs else unread) }
        val inbox = (MessagingRepository(server.client(null)).inbox("w1") as AppResult.Success).value
        assertEquals("ACME", inbox.conversations.first().other("w1")?.fullName)
        assertEquals(mapOf("c1" to 2, "c2" to 1), inbox.unread)
        val q1 = server.requests.single { it.table == "conversations" }.query()
        assertTrue(q1, q1.contains("or=(worker_id.eq.w1,employer_id.eq.w1)"))
        assertTrue(q1, q1.contains("profiles!conversations_worker_id_fkey"))
        assertTrue(q1, q1.contains("order=last_message_at.desc.nullslast"))
        val q2 = server.requests.single { it.table == "messages" }.query()
        assertTrue(q2, q2.contains("read_at=is.null") && q2.contains("sender_id=neq.w1"))
    }

    @Test fun `messages come back oldest first and page backwards`() = runTest {
        val body = """[{"id":"m2","conversation_id":"c1","sender_id":"a","body":"two","created_at":"2026-12-09T10:01:00Z"},
            {"id":"m1","conversation_id":"c1","sender_id":"b","body":"one","created_at":"2026-12-09T10:00:00Z"}]"""
        val list = (MessagingRepository(client(body)).messages("c1", before = "2026-12-09T11:00:00Z") as AppResult.Success).value
        assertEquals(listOf("m1", "m2"), list.map { it.id })
        val q = requests.single().query()
        assertTrue(q, q.contains("conversation_id=eq.c1"))
        assertTrue(q, q.contains("created_at=lt.2026-12-09T11:00:00Z"))
        assertTrue(q, q.contains("order=created_at.desc") && q.contains("limit=50"))
    }

    @Test fun `a message is stored under the id it was written with`() = runTest {
        val body = """[{"id":"m9","conversation_id":"c1","sender_id":"w1","body":"Hello","created_at":"2026-12-09T10:00:00Z"}]"""
        val written = Message("m9", "c1", "w1", "Hello", createdAt = "2026-12-01T00:00:00Z")
        val stored = (MessagingRepository(client(body)).send(written) as AppResult.Success).value
        assertEquals("the server's time counts", "2026-12-09T10:00:00Z", stored.createdAt)
        val req = requests.single()
        assertEquals(HttpMethod.Post, req.method)
        assertTrue(req.text(), req.text().contains("""{"id":"m9","conversation_id":"c1","sender_id":"w1","body":"Hello"}"""))
    }

    @Test fun `the conversations and what is unread are asked for at the same time`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) {
            delay(2.seconds)
            json("[]")
        }
        val messaging = MessagingRepository(server.client(session("t", 50.minutes)))
        val start = currentTime
        assertTrue(messaging.inbox("w1") is AppResult.Success)
        assertEquals(2_000, currentTime - start)
    }

    @Test fun `a conversation that is not there is not found`() = runTest {
        assertEquals(ErrorKind.NotFound, (MessagingRepository(client("[]")).conversation("c1") as AppResult.Failure).error.kind)
    }

    @Test fun `a page of notifications says how many there are`() = runTest {
        val body = """[{"id":"n1","user_id":"u1","type":"message_new","created_at":"2026-12-09T10:00:00Z"}]"""
        val page = (NotificationsRepository(client(body, range = "30-30/75")).page("u1", 30, 30) as AppResult.Success).value
        assertEquals(listOf("n1"), page.rows.map { it.id })
        assertEquals(75L, page.total)
    }

    @Test fun `opening a conversation calls the RPC with the job`() = runTest {
        val id = (MessagingRepository(client("\"c7\"")).open("e1", "j1") as AppResult.Success).value
        assertEquals("c7", id)
        val req = requests.single()
        assertTrue(req.url.encodedPath.endsWith("/rpc/get_or_create_conversation"))
        assertEquals("""{"p_other":"e1","p_job":"j1"}""", req.text())
    }

    @Test fun `a refused conversation maps invalid_participants`() = runTest {
        val body = """{"code":"P0001","message":"invalid_participants"}"""
        val r = MessagingRepository(client(body, status = HttpStatusCode.BadRequest)).open("w2", null)
        assertEquals(ErrorKind.InvalidParticipants, (r as AppResult.Failure).error.kind)
    }

    @Test fun `unread notifications are counted on the server`() = runTest {
        val n = (NotificationsRepository(client("[]", range = "*/7")).unreadCount("u1") as AppResult.Success).value
        assertEquals(7L, n)
        val q = requests.single().query()
        assertTrue(q, q.contains("user_id=eq.u1") && q.contains("read_at=is.null"))
    }

    @Test fun `mark all read only touches unread rows of the user`() = runTest {
        NotificationsRepository(client("[]")).markAllRead("u1")
        val req = requests.single()
        assertEquals(HttpMethod.Patch, req.method)
        assertTrue(req.query(), req.query().contains("user_id=eq.u1") && req.query().contains("read_at=is.null"))
        assertTrue(req.text(), req.text().startsWith("""{"read_at":"""))
    }
}
