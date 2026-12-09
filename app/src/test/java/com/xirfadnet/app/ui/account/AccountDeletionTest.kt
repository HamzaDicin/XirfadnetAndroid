package com.xirfadnet.app.ui.account

import com.xirfadnet.app.R
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountDeletionTest {
    private companion object {
        const val TIMEOUT_MS = 5_000L
    }

    @get:Rule val main = MainDispatcherRule()

    private val requests = mutableListOf<HttpRequestData>()
    private val worker = AuthState.SignedIn(
        userId = "u1",
        login = "+253 77 12 34 56",
        isPhoneAccount = true,
        profile = Profile(id = "u1", role = Role.Worker, fullName = "Ali Omar"),
        isAdmin = false,
    )
    private val employer = AuthState.SignedIn(
        userId = "u2",
        login = "boss@acme.dj",
        isPhoneAccount = false,
        profile = Profile(id = "u2", role = Role.Employer, fullName = "A", phone = "+253 21 00 00 00"),
        isAdmin = false,
    )

    private fun viewModel(status: HttpStatusCode = HttpStatusCode.Created, body: String = "") = AccountDeletionViewModel(
        SupportRepository(
            createSupabaseClient("https://example.supabase.co", "anon") {
                httpEngine = MockEngine { request ->
                    requests += request
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                }
                install(Postgrest)
            },
        ),
    )

    @Test fun `phone accounts send the phone number and their login address`() {
        val c = DeletionRequest.contact(worker, "  no longer working  ")
        assertEquals("Ali Omar", c.name)
        assertEquals("hamzamoud084+w25377123456@gmail.com", c.email)
        assertEquals("+253 77 12 34 56", c.phone)
        assertTrue(c.message, c.message.startsWith("[Demande de suppression de compte / Account deletion request]"))
        assertTrue(c.message, c.message.contains("ID: u1") && c.message.contains("Role: worker"))
        assertTrue(c.message, c.message.endsWith("no longer working"))
    }

    @Test fun `e-mail accounts use their address, a too short name falls back to the login`() {
        val c = DeletionRequest.contact(employer, "")
        assertEquals("boss@acme.dj", c.email)
        assertEquals("boss@acme.dj", c.name)
        assertEquals("+253 21 00 00 00", c.phone)
        assertTrue(c.message, c.message.endsWith("Role: employer"))
    }

    /** The insert runs on Ktor's thread: wait until the request is answered. */
    private fun AccountDeletionViewModel.settled(): DeletionState =
        runBlocking { withTimeout(TIMEOUT_MS) { state.first { !it.busy } } }

    @Test fun `send inserts one contact message`() {
        val vm = viewModel()
        vm.onReason("Bye")
        vm.send(worker)
        assertTrue(vm.settled().toString(), vm.settled().sent)
        val r = requests.single()
        assertEquals(HttpMethod.Post, r.method)
        assertTrue(r.url.encodedPath, r.url.encodedPath.endsWith("/rest/v1/contact_messages"))
        val json = Json.parseToJsonElement((r.body as TextContent).text).let { if (it is kotlinx.serialization.json.JsonArray) it[0] else it }.jsonObject
        assertEquals("hamzamoud084+w25377123456@gmail.com", json["email"]?.jsonPrimitive?.content)
        assertTrue(json["message"]?.jsonPrimitive?.content.orEmpty().endsWith("Bye"))
        // a second tap does not send it again
        vm.send(worker)
        assertEquals(1, requests.size)
    }

    @Test fun `server refusal is shown and the form stays`() {
        val vm = viewModel(HttpStatusCode.BadRequest, """{"message":"contact rate limit exceeded","code":"P0001"}""")
        vm.send(employer)
        val s = vm.settled()
        assertFalse(s.sent)
        assertFalse(s.busy)
        assertNotNull(s.error)
    }

    @Test fun `too long reason is refused before sending`() {
        val vm = viewModel()
        vm.onReason("x".repeat(DeletionRequest.REASON_MAX + 1))
        vm.send(worker)
        assertEquals(R.string.validation_tooLong, vm.state.value.reasonError)
        assertTrue(requests.isEmpty())
        vm.onReason("ok")
        assertNull(vm.state.value.reasonError)
    }
}
