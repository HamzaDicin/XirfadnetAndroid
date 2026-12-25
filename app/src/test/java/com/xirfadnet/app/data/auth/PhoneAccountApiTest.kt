package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.bearer
import com.xirfadnet.app.testing.isRenewal
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.sessionJson
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The account function is called outside the Supabase client, but with the same session. */
class PhoneAccountApiTest {
    private lateinit var server: FakeServer

    private suspend fun TestScope.api(signedIn: Boolean): Pair<AdminRepository, PhoneAccountApi> {
        server = FakeServer(this) { request -> if (request.isRenewal) json(sessionJson("new")) else json("{}") }
        val client = server.client(if (signedIn) session("old", (-5).minutes) else null)
        val config = SupabaseConfig("https://example.supabase.co", FakeServer.ANON, "https://example.com")
        val api = PhoneAccountApi(config, SupabaseModule.json(), server.engine, server.keeper)
        return AdminRepository(client, api) to api
    }

    private val calls get() = server.requests.filter { it.url.encodedPath.endsWith("/phone-account") }.map { it.bearer }

    @Test fun `the owner can create an account although the token has ended`() = runTest(timeout = 30.seconds) {
        val (admin, _) = api(signedIn = true)
        assertEquals(AppResult.Success(Unit), admin.createWorker("Ali", "77 12 34 56", "secret123", "fr"))
        assertEquals(listOf("Bearer new"), calls)
    }

    @Test fun `signing up uses the public key`() = runTest(timeout = 30.seconds) {
        val (_, api) = api(signedIn = false)
        api.signUp("77 12 34 56", "secret123", "Ali", "fr")
        assertEquals(listOf("Bearer ${FakeServer.ANON}"), calls)
    }
}
