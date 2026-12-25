package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.EmployerInput
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.PersonalInput
import com.xirfadnet.app.data.model.WorkerInput
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.session
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The logged-in user's own profile. */
class ProfileRepositoryTest {
    private lateinit var server: FakeServer
    private val uploads = mockk<UploadRepository>(relaxed = true)

    private suspend fun TestScope.repository(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): ProfileRepository {
        server = FakeServer(this) { answer(it) }
        return ProfileRepository(server.client(session("t", 50.minutes, "w1")), uploads)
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

    // --- saving

    private val mason = WorkerInput(
        PersonalInput("Ali", "77123456", null, 1), mainTradeId = 1, secondaryTradeIds = listOf(3, 7), yearsExperience = 4, bio = "Walls",
        dailyRate = 7000, availability = Availability.Available, certificates = emptyList(),
    )
    private val HttpRequestData.sent get() = (body as? TextContent)?.text.orEmpty()

    @Test fun `only the fields that have changed are sent, the others may have been changed elsewhere`() = runTest {
        val profiles = repository { json("[]") }
        profiles.saveWorker("w1", mason.copy(bio = "Walls and floors"), before = mason)
        profiles.saveWorker("w1", mason.copy(personal = mason.personal.copy(locationId = null)), before = mason)
        profiles.saveWorker("w1", mason, before = mason.copy(mainTradeId = null))
        val company = EmployerInput(mason.personal, EmployerType.Company, "ACME", "Roads")
        profiles.saveEmployer("e1", company.copy(employerType = EmployerType.Individual, companyName = null), before = company)
        assertEquals(
            listOf(
                """PATCH worker_profiles eq.w1 {"bio":"Walls and floors"}""",
                """PATCH profiles eq.w1 {"location_id":null}""",
                """PATCH worker_profiles eq.w1 {"main_trade_id":1}""",
                """PATCH employer_profiles eq.e1 {"employer_type":"individual","company_name":null}""",
            ),
            server.requests.map { "${it.method.value} ${it.table} ${it.url.parameters["id"]} ${it.sent}" },
        )
    }

    @Test fun `of the other trades only the new ones are added and only the old ones removed`() = runTest {
        val profiles = repository { json("[]") }
        profiles.saveWorker("w1", mason.copy(secondaryTradeIds = listOf(7, 9)), before = mason)
        val (added, removed) = server.requests.sortedBy { it.method.value == "DELETE" }
        assertEquals("""POST [{"worker_id":"w1","trade_id":9}]""", "${added.method.value} ${added.sent}")
        assertTrue("one that is there already is no error", "resolution=ignore-duplicates" in added.headers["Prefer"].orEmpty())
        assertEquals("DELETE eq.w1 in.(3)", "${removed.method.value} ${removed.url.parameters["worker_id"]} ${removed.url.parameters["trade_id"]}")
        assertEquals(2, server.requests.size)
    }

    @Test fun `everything is saved side by side`() = runTest {
        val profiles = repository {
            delay(5.seconds)
            json("[]")
        }
        val before = currentTime
        profiles.saveWorker("w1", mason.copy(PersonalInput("Ali Omar", "77123456", null, 1), bio = "Roofs", secondaryTradeIds = listOf(9)), before = mason)
        assertEquals(4, server.requests.size)
        assertEquals(5.seconds, (currentTime - before).milliseconds)
    }

    @Test fun `a part that is refused is told`() = runTest {
        val profiles = repository {
            if (it.table == "worker_profiles") json("""{"message":"no","code":"42501"}""", HttpStatusCode.Forbidden) else json("[]")
        }
        val result = profiles.saveWorker("w1", mason.copy(PersonalInput("Ali Omar", "77123456", null, 1), bio = "Roofs"), before = mason)
        assertEquals(ErrorKind.Forbidden, (result as AppResult.Failure).error.kind)
    }

    // --- pictures of the work

    private val photo = "https://example.supabase.co/storage/v1/object/public/portfolio/w1"

    @Test fun `pictures are added and removed starting from those the server has now`() = runTest {
        val profiles = repository { json("""[{"portfolio_photos":["$photo/1.webp","$photo/2.webp"]}]""") }
        assertEquals(listOf("$photo/1.webp", "$photo/2.webp", "$photo/3.webp"), profiles.addPhoto("w1", "$photo/3.webp").getOrNull())
        assertEquals(listOf("$photo/2.webp"), profiles.removePhoto("w1", "$photo/1.webp").getOrNull())
        assertEquals(
            listOf("""{"portfolio_photos":["$photo/1.webp","$photo/2.webp","$photo/3.webp"]}""", """{"portfolio_photos":["$photo/2.webp"]}"""),
            server.requests.filter { it.method.value == "PATCH" }.map { it.sent },
        )
        verify(exactly = 1) { uploads.removeLater(Bucket.Portfolio, "w1/1.webp") }
    }

    @Test fun `the file of a picture stays when it could not be taken away`() = runTest {
        val profiles = repository {
            if (it.method.value == "PATCH") json("""{"message":"no","code":"42501"}""", HttpStatusCode.Forbidden)
            else json("""[{"portfolio_photos":["$photo/1.webp"]}]""")
        }
        assertEquals(ErrorKind.Forbidden, (profiles.removePhoto("w1", "$photo/1.webp") as AppResult.Failure).error.kind)
        verify(exactly = 0) { uploads.removeLater(any(), any()) }
    }
}
