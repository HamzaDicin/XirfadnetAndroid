package com.xirfadnet.app.data.auth

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.FakeUserCacheDao
import com.xirfadnet.app.testing.bearer
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.sessionJson
import com.xirfadnet.app.testing.userCache
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Who is signed in, on a slow or missing connection. */
@OptIn(SupabaseInternal::class)
class SupabaseAuthRepositoryTest {
    private val dao = FakeUserCacheDao()
    private val cache = userCache(dao)
    private lateinit var server: FakeServer

    private suspend fun TestScope.repository(stored: UserSession?, answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): SupabaseAuthRepository {
        server = FakeServer(this, answer)
        val config = SupabaseConfig("https://example.supabase.co", FakeServer.ANON, "https://example.com")
        val client = server.client(stored)
        val phoneAccounts = PhoneAccountApi(config, SupabaseModule.json(), server.engine, server.keeper)
        return SupabaseAuthRepository(client, config, phoneAccounts, cache, backgroundScope, testScheduler.timeSource)
    }

    private val HttpRequestData.isProfile get() = url.encodedPath.endsWith("/profiles")
    private val HttpRequestData.isAdminCheck get() = url.encodedPath.endsWith("/rpc/is_admin")

    private fun FakeServer.account(request: HttpRequestData, admin: Boolean = false): FakeServer.Reply = when {
        request.isProfile -> json("""[{"id":"u1","role":"worker","full_name":"Ali Hassan"}]""")
        request.isAdminCheck -> json("$admin")
        else -> json("[]")
    }

    private val SupabaseAuthRepository.user get() = state.value as AuthState.SignedIn

    @Test fun `the app opens with the saved profile before the server has answered`() = runTest(timeout = 30.seconds) {
        cache.of("u1").profile.write(Profile("u1", Role.Employer, "Amina"))
        val auth = repository(session("t", 50.minutes)) { awaitCancellation() }
        runCurrent()
        assertEquals("Amina", auth.user.profile?.fullName)
        assertEquals("admin rights are never taken from a saved copy", false to false, auth.user.isAdmin to auth.user.adminChecked)
    }

    @Test fun `profile and admin rights are asked for at the same time`() = runTest(timeout = 30.seconds) {
        val auth = repository(session("t", 50.minutes)) { request ->
            delay(2.seconds)
            account(request, admin = true)
        }
        advanceTimeBy(2.5.seconds)
        assertEquals("Ali Hassan", auth.user.profile?.fullName)
        assertTrue(auth.user.isAdmin)
        assertEquals("the next start uses this copy", "Ali Hassan", cache.of("u1").profile.read()?.fullName)
    }

    @Test fun `the library losing track of the session does not hide the signed-in pages`() = runTest(timeout = 30.seconds) {
        val auth = repository(session("t", 50.minutes)) { account(it) }
        advanceTimeBy(1.seconds)
        server.supabase.auth.setSessionStatus(SessionStatus.Initializing)
        runCurrent()
        assertEquals("u1", auth.user.userId)
    }

    @Test fun `a profile that could not be loaded is asked for again`() = runTest(timeout = 30.seconds) {
        var online = false
        val auth = repository(session("t", 50.minutes)) { request -> if (online) account(request, admin = true) else throw IOException("no network") }
        advanceTimeBy(20.seconds)
        assertNull(auth.user.profile)
        online = true
        advanceTimeBy(40.seconds)
        assertEquals("Ali Hassan", auth.user.profile?.fullName)
        assertTrue(auth.user.isAdmin)
    }

    @Test fun `a failed refresh keeps the profile and the admin area`() = runTest(timeout = 30.seconds) {
        var online = true
        val auth = repository(session("t", 50.minutes)) { request -> if (online) account(request, admin = true) else throw IOException("no network") }
        advanceTimeBy(1.seconds)
        online = false
        advanceTimeBy(1.minutes)
        auth.keepCurrent()
        assertEquals("Ali Hassan", auth.user.profile?.fullName)
        assertTrue(auth.user.isAdmin)
    }

    @Test fun `a lifted suspension shows when the user comes back after a while`() = runTest(timeout = 30.seconds) {
        var suspended = true
        val auth = repository(session("t", 50.minutes)) { request ->
            if (request.isProfile) json("""[{"id":"u1","role":"worker","full_name":"Ali Hassan","is_suspended":$suspended}]""") else account(request)
        }
        advanceTimeBy(1.seconds)
        assertEquals(true, auth.user.profile?.isSuspended)
        suspended = false
        server.requests.clear()
        advanceTimeBy(20.seconds)
        auth.keepCurrent()
        assertEquals("that was only a moment ago", emptyList<HttpRequestData>(), server.requests)
        advanceTimeBy(20.seconds)
        auth.keepCurrent()
        assertEquals(false, auth.user.profile?.isSuspended)
    }

    @Test fun `what is missing about the user is asked for at once when they or the network come back`() = runTest(timeout = 30.seconds) {
        var online = true
        val auth = repository(session("t", 50.minutes)) { request ->
            if (request.isProfile && !online) throw IOException("no network") else account(request, admin = true)
        }
        online = false
        advanceTimeBy(1.seconds)
        assertNull(auth.user.profile)
        online = true
        auth.keepCurrent()
        assertEquals("Ali Hassan", auth.user.profile?.fullName)
    }

    @Test fun `the answers for the user before do not count for the next one`() = runTest(timeout = 30.seconds) {
        var online = true
        var id = "u1"
        val auth = repository(session("t", 50.minutes)) { request ->
            if (!online) throw IOException("no network")
            if (request.isProfile) json("""[{"id":"$id","role":"worker","full_name":"Name of $id"}]""") else account(request)
        }
        advanceTimeBy(1.seconds)
        assertEquals("Name of u1", auth.user.profile?.fullName)
        id = "u2"
        online = false
        server.supabase.auth.importSession(session("t2", 50.minutes, userId = id), autoRefresh = false)
        advanceTimeBy(1.seconds)
        assertEquals("u2" to null, auth.user.userId to auth.user.profile)
        online = true
        auth.keepCurrent()
        assertEquals("Name of u2", auth.user.profile?.fullName)
    }

    @Test fun `nobody is asked for when nobody is logged in`() = runTest(timeout = 30.seconds) {
        val auth = repository(stored = null) { account(it) }
        advanceTimeBy(1.seconds)
        auth.keepCurrent()
        assertEquals(emptyList<HttpRequestData>(), server.requests)
    }

    @Test fun `a change of the profile shows at once and is there the next time`() = runTest(timeout = 30.seconds) {
        val auth = repository(session("t", 50.minutes)) { account(it) }
        runCurrent()
        server.requests.clear()
        auth.profileChanged { it.copy(fullName = "Ali Omar") }
        assertEquals("Ali Omar", auth.user.profile?.fullName)
        assertEquals("Ali Omar", cache.of("u1").profile.read()?.fullName)
        assertEquals("nothing is asked for again", emptyList<HttpRequestData>(), server.requests)
    }

    @Test fun `an answer from before a change does not undo it`() = runTest(timeout = 30.seconds) {
        cache.of("u1").profile.write(Profile("u1", Role.Worker, "Ali Hassan"))
        val auth = repository(session("t", 50.minutes)) { request ->
            delay(4.seconds)
            account(request)
        }
        advanceTimeBy(1.seconds)
        auth.profileChanged { it.copy(fullName = "Ali Omar") }
        advanceTimeBy(5.seconds)
        assertEquals("Ali Omar", auth.user.profile?.fullName)
        assertEquals("Ali Omar", cache.of("u1").profile.read()?.fullName)
        advanceTimeBy(1.minutes)
        auth.keepCurrent()
        assertEquals("what is asked for after it counts", "Ali Hassan", auth.user.profile?.fullName)
    }

    @Test fun `signing in is done once the server has said yes, and asks for the profile once`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { request ->
            if (request.url.encodedPath.endsWith("/token")) {
                json(sessionJson("t"))
            } else {
                delay(20.seconds)
                account(request)
            }
        }
        assertTrue(auth.signIn("77 12 34 56", "secret123") is AppResult.Success)
        assertEquals("u1", auth.user.userId)
        assertTrue("the slow profile does not hold the user back", testScheduler.currentTime < 5_000)
        advanceTimeBy(60.seconds)
        assertEquals("Ali Hassan", auth.user.profile?.fullName)
        assertEquals(1, server.requests.count { it.isProfile })
    }

    @Test fun `signing out works without a network and removes the saved copies`() = runTest(timeout = 30.seconds) {
        cache.of("u1").profile.write(Profile("u1", Role.Employer, "Amina"))
        val auth = repository(session("t", 50.minutes)) { throw IOException("no network") }
        runCurrent()
        auth.signOut()
        assertEquals(AuthState.SignedOut, auth.state.value)
        assertNull("the next start must not sign the user in again", server.sessions.loadSessionOrNull())
        assertTrue(dao.rows.isEmpty())
    }

    @Test fun `signing out also ends the session on the server`() = runTest(timeout = 30.seconds) {
        val auth = repository(session("t", 50.minutes)) { account(it) }
        runCurrent()
        auth.signOut()
        advanceTimeBy(1.seconds)
        assertEquals("Bearer t", server.requests.single { it.url.encodedPath.endsWith("/logout") }.bearer)
    }

    @Test fun `a recovery link signs its own account in, not the one already signed in`() = runTest(timeout = 30.seconds) {
        val auth = repository(session("mine", 50.minutes)) { request ->
            if (request.url.encodedPath.endsWith("/auth/v1/user")) {
                delay(8.seconds)
                json("""{"id":"u2","aud":"authenticated","email":"boss@example.com"}""")
            } else {
                account(request)
            }
        }
        advanceTimeBy(1.seconds)
        val opened = auth.importRecoveryFragment("#access_token=abc&refresh_token=def&expires_in=3600&type=recovery")
        assertEquals(AppResult.Success(true), opened)
        assertEquals("u2" to "boss@example.com", auth.user.userId to auth.user.login)
        assertEquals("abc", server.supabase.auth.currentAccessTokenOrNull())
    }

    @Test fun `a recovery link opened without a network can be tried again`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { throw IOException("no network") }
        val opened = auth.importRecoveryFragment("access_token=abc&refresh_token=def&expires_in=3600")
        assertEquals(ErrorKind.Network, (opened as AppResult.Failure).error.kind)
    }

    @Test fun `an ended or empty recovery link is refused`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { json("""{"code":"bad_jwt","message":"invalid JWT"}""", HttpStatusCode.Forbidden) }
        assertEquals(AppResult.Success(false), auth.importRecoveryFragment("error=access_denied&error_code=otp_expired"))
        assertEquals(AppResult.Success(false), auth.importRecoveryFragment("access_token=abc&refresh_token=def&expires_in=3600"))
        assertEquals(AuthState.SignedOut, auth.state.value)
    }

    @Test fun `a sign-up whose answer was lost can be sent again`() = runTest(timeout = 30.seconds) {
        var created = false
        val auth = repository(null) { request ->
            when {
                request.url.encodedPath.endsWith("/phone-account") ->
                    if (created) {
                        json("""{"error":"phone_taken"}""", HttpStatusCode.Conflict)
                    } else {
                        created = true // the server did its work, but the answer never arrived
                        throw IOException("connection reset")
                    }
                request.url.encodedPath.endsWith("/token") -> json(sessionJson("t"))
                else -> account(request)
            }
        }
        val first = auth.signUpWorker("Ali Hassan", "77 12 34 56", "secret123", AppLanguage.FR)
        assertEquals(ErrorKind.Network, (first as AppResult.Failure).error.kind)
        assertTrue(auth.signUpWorker("Ali Hassan", "77 12 34 56", "secret123", AppLanguage.FR) is AppResult.Success)
        assertEquals("u1", auth.user.userId)
    }

    private val employer = EmployerSignup("Amina", "77 12 34 56", "amina@example.com", "secret123", EmployerType.Individual, null, AppLanguage.FR)

    @Test fun `an employer sign-up whose answer was lost can be sent again`() = runTest(timeout = 30.seconds) {
        var created = false
        val auth = repository(null) { request ->
            when {
                request.url.encodedPath.endsWith("/signup") ->
                    if (created) {
                        json("""{"code":"user_already_exists","message":"User already registered"}""", HttpStatusCode.UnprocessableEntity)
                    } else {
                        created = true
                        throw IOException("connection reset")
                    }
                request.url.encodedPath.endsWith("/token") -> json(sessionJson("t"))
                else -> account(request)
            }
        }
        assertEquals(ErrorKind.Network, (auth.signUpEmployer(employer) as AppResult.Failure).error.kind)
        assertEquals(AppResult.Success(SignupOutcome.SignedIn), auth.signUpEmployer(employer))
        assertEquals("u1", auth.user.userId)
    }

    /** Within a minute after an e-mail was sent to the same address, the server refuses to send another one. */
    private fun FakeServer.justSent() = json(
        """{"code":429,"error_code":"over_email_send_rate_limit","msg":"For security purposes, you can only request this after 54 seconds."}""",
        HttpStatusCode.TooManyRequests,
    )

    @Test fun `an employer who signs up again at once is told of the e-mail that was sent`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { request ->
            if (request.url.encodedPath.endsWith("/token")) {
                json("""{"code":400,"error_code":"email_not_confirmed","msg":"Email not confirmed"}""", HttpStatusCode.BadRequest)
            } else {
                justSent()
            }
        }
        assertEquals(AppResult.Success(SignupOutcome.CheckEmail("amina@example.com")), auth.signUpEmployer(employer))
    }

    @Test fun `too many sign-ups are still too many`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { request ->
            if (request.url.encodedPath.endsWith("/token")) {
                json("""{"code":"invalid_credentials","message":"Invalid login credentials"}""", HttpStatusCode.BadRequest)
            } else {
                justSent()
            }
        }
        assertEquals(ErrorKind.RateLimited, (auth.signUpEmployer(employer) as AppResult.Failure).error.kind)
    }

    @Test fun `an e-mail used by someone else is still refused`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { request ->
            if (request.url.encodedPath.endsWith("/token")) {
                json("""{"code":"invalid_credentials","message":"Invalid login credentials"}""", HttpStatusCode.BadRequest)
            } else {
                json("""{"code":"user_already_exists","message":"User already registered"}""", HttpStatusCode.UnprocessableEntity)
            }
        }
        assertEquals(ErrorKind.EmailTaken, (auth.signUpEmployer(employer) as AppResult.Failure).error.kind)
    }

    @Test fun `nobody is told that a number or an e-mail is taken while the server cannot say whose it is`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { request ->
            when {
                request.url.encodedPath.endsWith("/token") -> json("""{"message":"Service unavailable"}""", HttpStatusCode.ServiceUnavailable)
                request.url.encodedPath.endsWith("/phone-account") -> json("""{"error":"phone_taken"}""", HttpStatusCode.Conflict)
                else -> json("""{"code":"user_already_exists","message":"User already registered"}""", HttpStatusCode.UnprocessableEntity)
            }
        }
        val worker = auth.signUpWorker("Ali Hassan", "77 12 34 56", "secret123", AppLanguage.FR)
        assertEquals(ErrorKind.Unavailable, (worker as AppResult.Failure).error.kind)
        assertEquals(ErrorKind.Unavailable, (auth.signUpEmployer(employer) as AppResult.Failure).error.kind)
    }

    @Test fun `a phone number used by someone else is still refused`() = runTest(timeout = 30.seconds) {
        val auth = repository(null) { json("""{"error":"phone_taken"}""", HttpStatusCode.Conflict) }
        val r = auth.signUpWorker("Ali Hassan", "77 12 34 56", "secret123", AppLanguage.FR)
        assertEquals(ErrorKind.PhoneTaken, (r as AppResult.Failure).error.kind)
    }
}
