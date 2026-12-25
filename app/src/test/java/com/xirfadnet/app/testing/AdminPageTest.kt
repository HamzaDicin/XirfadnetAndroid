package com.xirfadnet.app.testing

import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.auth.PhoneAccountApi
import com.xirfadnet.app.data.model.Role
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.mockk.mockk
import kotlinx.coroutines.test.TestScope
import org.junit.Rule
import kotlin.time.Duration.Companion.minutes

/** What the tests of the admin pages share: an admin who is logged in, and a pretend server that may be slow or refuse. */
abstract class AdminPageTest {
    @get:Rule val main = MainDispatcherRule()

    protected val auth = FakeAuthRepository().apply { user("a1", Role.Admin, admin = true) }
    protected val changes = Changes()
    protected val notices = Notices()
    protected val cache = userCache()
    protected val accounts = mockk<PhoneAccountApi>(relaxed = true)
    protected lateinit var server: FakeServer

    protected fun TestScope.tools() = pageTools(auth, cache, changes, notices)

    protected suspend fun TestScope.repository(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): AdminRepository {
        server = FakeServer(this, answer)
        return AdminRepository(server.client(session("t", 50.minutes, "a1")), accounts)
    }

    /** The requests for a table or function. */
    protected fun asked(table: String) = server.requests.filter { it.table == table && it.method != HttpMethod.Patch && it.method != HttpMethod.Delete }

    /** The changes that were sent for a table. */
    protected fun changed(table: String) = server.requests.filter { it.table == table && it.method == HttpMethod.Patch }.map { it.sent }

    protected val HttpRequestData.changes: Boolean get() = method == HttpMethod.Patch || method == HttpMethod.Delete

    protected fun FakeServer.rows(vararg rows: String, total: Int = rows.size) = json(rows.joinToString(",", "[", "]"), range = "0-${rows.size}/$total")

    protected fun FakeServer.done() = json("[]")

    protected fun FakeServer.refused() = json("""{"code":"42501","message":"permission denied"}""", HttpStatusCode.Forbidden)
}
