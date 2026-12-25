package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.session
import io.ktor.client.request.HttpRequestData
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The logged-in user's own profile. */
class ProfileRepositoryTest {
    private lateinit var server: FakeServer

    private suspend fun TestScope.repository(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): ProfileRepository {
        server = FakeServer(this) { answer(it) }
        return ProfileRepository(server.client(session("t", 50.minutes, "w1")), mockk(), SupabaseModule.json())
    }

    private val HttpRequestData.table get() = url.encodedPath.substringAfterLast('/')

    @Test fun `the profile and the other trades are asked for together`() = runTest {
        val profiles = repository {
            delay(5.seconds)
            if (it.table == "worker_trades") json("""[{"trade_id":3},{"trade_id":7}]""") else json("""[{"id":"w1","main_trade_id":1}]""")
        }
        val before = currentTime
        val mine = profiles.worker("w1").getOrNull()
        assertEquals(1 to listOf(3, 7), mine?.profile?.mainTradeId to mine?.secondaryTradeIds)
        assertEquals(5.seconds, (currentTime - before).milliseconds)
    }
}
