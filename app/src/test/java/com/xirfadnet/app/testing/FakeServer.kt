package com.xirfadnet.app.testing

import com.xirfadnet.app.data.supabase.SessionKeeper
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.data.supabase.buildSupabaseClient
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** A Supabase server on the test's own clock, with the same client set-up as the app. */
class FakeServer(private val scope: TestScope, private val answer: suspend FakeServer.(HttpRequestData) -> Reply) {
    data class Reply(val body: String, val status: HttpStatusCode, val range: String)

    val requests = mutableListOf<HttpRequestData>()
    val sessions = MemorySessionManager()
    val keeper = SessionKeeper(scope.backgroundScope)

    private val dispatcher = StandardTestDispatcher(scope.testScheduler)

    val engine: HttpClientEngine = MockEngine(
        MockEngineConfig().apply {
            dispatcher = this@FakeServer.dispatcher
            addHandler { request -> handle(request) }
        },
    )
    lateinit var supabase: SupabaseClient
        private set

    fun json(body: String, status: HttpStatusCode = HttpStatusCode.OK, range: String = "*/*") = Reply(body, status, range)

    /** The app's client on this server; without [live], a live connection is only a request that leads nowhere. */
    suspend fun client(stored: UserSession?, live: FakeLive? = null): SupabaseClient {
        if (stored != null) sessions.saveSession(stored)
        val client = buildSupabaseClient(
            config = SupabaseConfig("https://example.supabase.co", ANON, "https://example.com"),
            json = SupabaseModule.json(),
            engine = engine,
            sessions = sessions,
            codes = MemoryCodeVerifierCache(),
            keeper = keeper,
            dispatcher = dispatcher,
            live = live,
        )
        // Stops the client's own jobs when the test ends
        scope.backgroundScope.launch {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) { client.close() }
            }
        }
        supabase = client
        return client
    }

    private suspend fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
        requests += request
        val reply = answer(request)
        return respond(
            reply.body,
            reply.status,
            headersOf(HttpHeaders.ContentType to listOf("application/json"), HttpHeaders.ContentRange to listOf(reply.range)),
        )
    }

    companion object {
        const val ANON = "anon"
    }
}

/** The table or database function a request is for. */
val HttpRequestData.table: String get() = url.encodedPath.substringAfterLast('/')

/** What a request brings. */
val HttpRequestData.sent: String get() = (body as? TextContent)?.text.orEmpty()

val HttpRequestData.bearer: String? get() = headers[HttpHeaders.Authorization]

/** A request for a new access token in exchange for the refresh token. */
val HttpRequestData.isRenewal: Boolean get() = url.parameters["grant_type"] == "refresh_token"

fun session(token: String, expiresIn: Duration, userId: String = "u1", email: String = "a@b.dj") = UserSession(
    accessToken = token,
    refreshToken = "refresh-$token",
    expiresIn = 3600,
    tokenType = "bearer",
    user = UserInfo(aud = "authenticated", id = userId, email = email),
    expiresAt = Clock.System.now() + expiresIn,
)

/** An access token as the server writes them; the library for the live connection reads when it ends. */
fun accessToken(expiresIn: Duration = 50.minutes): String {
    val end = (Clock.System.now() + expiresIn).epochSeconds
    return listOf("""{"alg":"HS256","typ":"JWT"}""", """{"sub":"u1","exp":$end}""", "signature")
        .joinToString(".") { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(it.encodeToByteArray()) }
}

/** What the server answers to a sign-in or a renewal. */
fun sessionJson(token: String, userId: String = "u1", email: String = "a@b.dj", life: Duration = 60.minutes) = """
    {"access_token":"$token","refresh_token":"refresh-$token","expires_in":${life.inWholeSeconds},"token_type":"bearer",
     "user":{"id":"$userId","aud":"authenticated","email":"$email"}}
"""
