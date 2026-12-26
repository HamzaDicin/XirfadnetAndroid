package com.xirfadnet.app.data.supabase

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.data.market.JobsRepository
import com.xirfadnet.app.data.market.Seen
import com.xirfadnet.app.data.market.StatsRepository
import com.xirfadnet.app.data.work.EmployerJobsRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.accessToken
import com.xirfadnet.app.testing.bearer
import com.xirfadnet.app.testing.isRenewal
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.sessionJson
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The session on a slow or missing connection: who is signed in, and which token each request carries. */
class SessionKeeperTest {
    @Test fun `the saved session counts at once, before the server has answered`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { awaitCancellation() }
        val client = server.client(stored = session("old", expiresIn = (-5).minutes))
        runCurrent()
        assertEquals("old", client.auth.currentAccessTokenOrNull())
    }

    @Test fun `without a saved session the visitor is signed out at once`() = runTest(timeout = 30.seconds) {
        val client = FakeServer(this) { awaitCancellation() }.client(stored = null)
        runCurrent()
        assertTrue(client.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
    }

    @Test fun `a request with an ended token waits for a new one`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { request ->
            if (request.isRenewal) json(sessionJson("new")) else json("[]")
        }
        val jobs = JobsRepository(server.client(stored = session("old", expiresIn = (-5).minutes)))
        assertTrue(jobs.latest() is AppResult.Success)
        assertEquals(listOf("Bearer new"), server.requests.filterNot { it.isRenewal }.map { it.bearer })
        assertEquals("the new session is kept for the next start", "new", server.sessions.loadSession().accessToken)
    }

    @Test fun `requests at the same time share one renewal`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { request ->
            if (request.isRenewal) {
                delay(3.seconds)
                json(sessionJson("new"))
            } else {
                json("[]")
            }
        }
        val jobs = JobsRepository(server.client(stored = session("old", expiresIn = (-5).minutes)))
        List(4) { async { jobs.latest() } }.awaitAll()
        assertEquals(1, server.requests.count { it.isRenewal })
        assertEquals(List(4) { "Bearer new" }, server.requests.filterNot { it.isRenewal }.map { it.bearer })
    }

    @Test fun `without a network the request fails as a network error and the user stays signed in`() = runTest(timeout = 30.seconds) {
        var online = false
        val server = FakeServer(this) { request ->
            if (!online) throw IOException("Unable to resolve host")
            if (request.isRenewal) json(sessionJson("new")) else json("[]")
        }
        val client = server.client(stored = session("old", expiresIn = (-5).minutes))
        val jobs = JobsRepository(client)
        assertEquals(ErrorKind.Network, (jobs.latest() as AppResult.Failure).error.kind)
        assertTrue("nothing may go out without the user's token", server.requests.all { it.isRenewal })
        assertTrue(client.auth.sessionStatus.value is SessionStatus.Authenticated)
        online = true
        assertTrue(jobs.latest() is AppResult.Success)
        assertEquals("Bearer new", server.requests.last().bearer)
    }

    @Test fun `a busy server does not sign the user out`() = runTest(timeout = 30.seconds) {
        for (status in listOf(HttpStatusCode.ServiceUnavailable, HttpStatusCode.TooManyRequests)) {
            val server = FakeServer(this) { json("""{"code":"busy","msg":"busy"}""", status) }
            val client = server.client(stored = session("old", expiresIn = (-5).minutes))
            assertTrue(JobsRepository(client).latest() is AppResult.Failure)
            assertTrue("$status", client.auth.sessionStatus.value is SessionStatus.Authenticated)
        }
    }

    @Test fun `a refused renewal signs the user out and public pages keep loading`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { request ->
            if (request.isRenewal) {
                json("""{"code":"refresh_token_not_found","message":"Invalid Refresh Token"}""", HttpStatusCode.BadRequest)
            } else {
                json("[]")
            }
        }
        val client = server.client(stored = session("old", expiresIn = (-5).minutes))
        assertTrue(JobsRepository(client).latest() is AppResult.Success)
        assertTrue(client.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
        assertEquals("Bearer ${FakeServer.ANON}", server.requests.last().bearer)
        assertNull(server.sessions.loadSessionOrNull())
    }

    @Test fun `a token the server refuses is renewed and the request sent again`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { request ->
            when {
                request.isRenewal -> json(sessionJson("new"))
                request.bearer == "Bearer new" -> json("""[{"id":"j1","is_approved":true}]""")
                else -> json("""{"code":"PGRST303","message":"JWT expired"}""", HttpStatusCode.Unauthorized)
            }
        }
        // The phone's clock is wrong: the token still looks valid here
        val jobs = EmployerJobsRepository(server.client(stored = session("old", expiresIn = 50.minutes)), Seen())
        assertTrue(jobs.delete("j1") is AppResult.Success)
        assertEquals(1, server.requests.count { it.isRenewal })
        assertEquals("Bearer new", server.requests.last().bearer)
    }

    @Test fun `tokens with a short life are renewed in time, not all the time`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) {
            delay(1.seconds)
            json(sessionJson(accessToken(5.minutes), life = 5.minutes))
        }
        server.client(stored = session(accessToken(5.minutes), expiresIn = 5.minutes))
        backgroundScope.launch { server.keeper.keepFresh() }
        advanceTimeBy(1.hours)
        val renewals = server.requests.count { it.isRenewal }
        assertTrue("$renewals renewals in an hour", renewals in 12..20)
    }

    @Test fun `a visitor's request keeps the public key`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { json("[]") }
        JobsRepository(server.client(stored = null)).latest()
        assertEquals(listOf("Bearer ${FakeServer.ANON}"), server.requests.map { it.bearer })
    }

    @Test fun `signing out during a renewal does not bring the session back`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { request ->
            if (request.isRenewal) {
                delay(5.seconds)
                json(sessionJson("new"))
            } else {
                json("[]")
            }
        }
        val client = server.client(stored = session("old", expiresIn = (-5).minutes))
        val pending = launch { JobsRepository(client).latest() }
        advanceTimeBy(1.seconds)
        client.auth.clearSession()
        pending.join()
        assertTrue(client.auth.sessionStatus.value is SessionStatus.NotAuthenticated)
        assertNull(server.sessions.loadSessionOrNull())
    }

    @Test fun `leaving a page does not lose the renewed session`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { request ->
            if (request.isRenewal) {
                delay(5.seconds)
                json(sessionJson("new"))
            } else {
                json("[]")
            }
        }
        val client = server.client(stored = session("old", expiresIn = (-5).minutes))
        val page = launch { JobsRepository(client).latest() }
        advanceTimeBy(1.seconds)
        page.cancel()
        advanceTimeBy(10.seconds)
        assertEquals("new", client.auth.currentAccessTokenOrNull())
    }

    @Test fun `a slow answer is waited for`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) {
            delay(45.seconds)
            json("[]")
        }
        assertTrue(JobsRepository(server.client(stored = null)).latest() is AppResult.Success)
    }

    @Test fun `signing in on a slow connection is not cut off`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) {
            delay(45.seconds)
            json(sessionJson("new"))
        }
        val client = server.client(stored = null)
        client.auth.signInWith(Email) {
            email = "a@b.dj"
            password = "secret123"
        }
        assertEquals("new", client.auth.currentAccessTokenOrNull())
    }

    @Test fun `a look-up through a database function is tried again after a lost connection`() = runTest(timeout = 30.seconds) {
        var tries = 0
        val server = FakeServer(this) { if (++tries < 3) throw IOException("connection reset") else json("""{"workers":128}""") }
        assertTrue(StatsRepository(server.client(stored = null)).publicStats() is AppResult.Success)
        assertEquals(3, tries)
    }

    @Test fun `a change is never sent twice after a lost connection`() = runTest(timeout = 30.seconds) {
        val server = FakeServer(this) { throw IOException("connection reset") }
        val jobs = EmployerJobsRepository(server.client(stored = session("t", expiresIn = 50.minutes)), Seen())
        assertEquals(ErrorKind.Network, (jobs.delete("j1") as AppResult.Failure).error.kind)
        assertEquals(1, server.requests.count { it.method == HttpMethod.Delete })
    }
}
