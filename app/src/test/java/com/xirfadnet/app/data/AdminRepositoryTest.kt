package com.xirfadnet.app.data

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.admin.JobFilter
import com.xirfadnet.app.data.admin.everything
import com.xirfadnet.app.data.auth.PhoneAccountApi
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.AdminUserEdit
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.NamedEdit
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.data.supabase.SupabaseConfig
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
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 6: the admin queries send what the website's admin pages send. */
class AdminRepositoryTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    private fun repo(vararg bodies: String): AdminRepository {
        val client: SupabaseClient = createSupabaseClient("https://example.supabase.co", "anon") {
            defaultSerializer = KotlinXSerializer(json)
            httpEngine = MockEngine { request ->
                val body = bodies.getOrElse(requests.size) { "[]" }
                requests += request
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType to listOf("application/json")))
            }
            install(Postgrest)
        }
        val config = SupabaseConfig("https://example.supabase.co", "anon", "https://xirfadnet.com")
        return AdminRepository(client, PhoneAccountApi(config, json, MockEngine { error("unused") }, mockk()))
    }

    private fun HttpRequestData.query(): String = java.net.URLDecoder.decode(url.encodedQuery, "UTF-8")
    private fun HttpRequestData.text(): String = (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    @Test fun `admin_stats asks for 182 days and decodes every counter`() = runTest {
        val body = """{"workers":12,"employers":4,"pending_verifications":2,"open_reports":1,"unread_contact":3,"pending_jobs":5,
            "signups_by_week":[{"week":"2026-11-30","workers":2,"employers":1}],"workers_by_trade":[{"trade_id":1,"count":7}]}"""
        val s = (repo(body).stats() as AppResult.Success).value
        assertEquals(12L, s.workers)
        assertEquals(5L, s.pendingJobs)
        assertEquals(2L, s.signupsByWeek.single().workers)
        assertEquals(7L, s.workersByTrade.single().count)
        assertEquals(182, Json.parseToJsonElement(requests.single().text()).jsonObject["p_days"]!!.jsonPrimitive.int)
    }

    @Test fun `user list arguments match the website`() {
        val args = AdminRepository.usersArgs("  ali ", null, 40, 20)
        assertEquals("ali", args["p_search"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, args["p_role"])
        assertEquals(40, args["p_offset"]!!.jsonPrimitive.int)
        assertEquals("employer", AdminRepository.usersArgs("", Role.Employer, 0, 20)["p_role"]!!.jsonPrimitive.content)
    }

    @Test fun `phone accounts show their number, never the internal address`() {
        val u = AdminUser(id = "u1", email = "hamzamoud084+w25377123456@gmail.com")
        assertFalse(u.login, u.login.contains("@"))
        assertEquals("real@example.com", AdminUser(id = "u2", email = "real@example.com").login)
    }

    @Test fun `saving a user updates the profile, then Verified on the role's table only when it changed`() = runTest {
        val user = AdminUser(id = "u1", role = Role.Employer, isVerified = false)
        repo().saveUser(user, AdminUserEdit("  Ali ", "", "77", 2, Role.Employer, isSuspended = false, isVerified = true))
        assertEquals(2, requests.size)
        val profile = Json.parseToJsonElement(requests[0].text()).jsonObject
        assertEquals("Ali", profile["full_name"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, profile["phone"])
        assertEquals("employer", profile["role"]!!.jsonPrimitive.content)
        assertTrue(requests[1].url.encodedPath.endsWith("/employer_profiles"))
        requests.clear()
        repo().saveUser(user, AdminUserEdit("Ali", "", "", null, Role.Employer, isSuspended = true, isVerified = false))
        assertEquals(1, requests.size)
    }

    @Test fun `pending documents come oldest first, others newest first`() = runTest {
        repo().documents(DocStatus.Pending)
        repo().documents(DocStatus.Rejected)
        assertTrue(requests[0].query(), requests[0].query().contains("status=eq.pending") && requests[0].query().contains("created_at.asc"))
        assertTrue(requests[1].query(), requests[1].query().contains("created_at.desc"))
    }

    @Test fun `approving clears the reason, rejecting keeps it`() = runTest {
        repo().decide("d1", true, "ignored")
        repo().decide("d1", false, "Blurry")
        val approve = Json.parseToJsonElement(requests[0].text()).jsonObject
        assertEquals(JsonNull, approve["rejection_reason"])
        assertEquals("rejected", Json.parseToJsonElement(requests[1].text()).jsonObject["status"]!!.jsonPrimitive.content)
    }

    @Test fun `job filters become title search, status and approval`() = runTest {
        repo().jobs(JobFilter("plomb", JobStatus.Open, false), 20)
        val q = requests.single().query()
        assertTrue(q, q.contains("title=ilike.%plomb%") && q.contains("status=eq.open") && q.contains("is_approved=eq.false"))
        assertEquals(HttpMethod.Get, requests.single().method)
        assertTrue(q, q.contains("offset=20") && q.contains("limit=20"))
    }

    @Test fun `job edits clamp pay and workers like the website`() {
        val patch = AdminRepository.jobPatch(AdminJobEdit(" T ", "D", null, 1, "-5", "0", JobStatus.Closed))
        assertEquals(0L, patch["pay_amount"]!!.jsonPrimitive.long)
        assertEquals(1, patch["workers_needed"]!!.jsonPrimitive.int)
        assertEquals("closed", patch["status"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, patch["trade_id"])
    }

    @Test fun `tender tabs filter on approval and include the quote count`() = runTest {
        repo().tenders(TenderTab.Pending, 0)
        repo().tenders(TenderTab.All, 0)
        assertTrue(requests[0].query(), requests[0].query().contains("is_approved=eq.false") && requests[0].query().contains("tender_bids(count)"))
        assertFalse(requests[1].query(), requests[1].query().contains("is_approved=eq"))
    }

    @Test fun `hiding a reported job or tender closes and unpublishes it`() {
        assertEquals("closed", AdminRepository.HIDE["status"]!!.jsonPrimitive.content)
        assertFalse(AdminRepository.HIDE["is_approved"]!!.jsonPrimitive.boolean)
    }

    @Test fun `a report keeps its saved note when no new one is typed`() = runTest {
        val report = AdminReport(id = "r1", adminNote = "first")
        repo().setReportStatus(report, ReportStatus.Resolved, "  ")
        repo().setReportStatus(report, ReportStatus.Dismissed, "second")
        assertEquals("first", Json.parseToJsonElement(requests[0].text()).jsonObject["admin_note"]!!.jsonPrimitive.content)
        assertEquals("second", Json.parseToJsonElement(requests[1].text()).jsonObject["admin_note"]!!.jsonPrimitive.content)
    }

    @Test fun `low ratings are two stars or fewer`() = runTest {
        repo().reviews(ReviewTab.Low)
        assertTrue(requests.single().query(), requests.single().query().contains("rating=lte.2"))
    }

    @Test fun `a new trade copies French into Somali and gets a slug, an edit leaves both alone`() {
        val insert = AdminRepository.namedRow(NamedTable.Trades, NamedEdit(nameFr = "Électricité", nameEn = "Électrical Work!", nameAr = "كهرباء"))
        assertEquals("Électricité", insert["name_so"]!!.jsonPrimitive.content)
        assertEquals("electrical-work", insert["slug"]!!.jsonPrimitive.content)
        assertEquals("hammer", insert["icon"]!!.jsonPrimitive.content)
        assertNull(insert["region"])
        val edit = AdminRepository.namedRow(NamedTable.Locations, NamedEdit(id = 4, nameFr = "Arta", nameEn = "Arta", nameAr = "عرتا", region = "arta"))
        assertNull(edit["name_so"])
        assertNull(edit["slug"])
        assertEquals("arta", edit["region"]!!.jsonPrimitive.content)
    }

    @Test fun `settings never write the Somali announcement`() {
        val patch = AdminRepository.settingsPatch(SiteSettings(contactEmail = " a@b.dj ", announcementEnabled = true, announcementFr = "Bonjour"))
        assertNull(patch["announcement_so"])
        assertNull(patch["id"])
        assertEquals("a@b.dj", patch["contact_email"]!!.jsonPrimitive.content)
        assertTrue(patch["announcement_enabled"]!!.jsonPrimitive.boolean)
    }

    @Test fun `deleting a user goes through admin_delete_user`() = runTest {
        repo("null").deleteUser("u9")
        assertTrue(requests.single().url.encodedPath.endsWith("/rpc/admin_delete_user"))
        assertTrue(requests.single().text().contains(""""p_user":"u9""""))
    }

    @Test fun `every row of the user list tells how many users there are`() = runTest {
        val page = (repo("""[{"id":"u1","total_count":45},{"id":"u2","total_count":45}]""").users("", null, 0, 2) as AppResult.Success).value
        assertEquals(listOf("u1", "u2"), page.rows.map { it.id })
        assertEquals(45L, page.total)
        assertEquals(2, Json.parseToJsonElement(requests.single().text()).jsonObject["p_limit"]!!.jsonPrimitive.int)
    }

    @Test fun `after the last user the number of users is still known`() = runTest {
        assertEquals(40L, (repo("[]").users("", null, 40, 20) as AppResult.Success).value.total)
        requests.clear()
        assertEquals(0L, (repo("[]").users("nobody", null, 0, 20) as AppResult.Success).value.total)
    }

    @Test fun `lists are asked for in pieces`() = runTest {
        repo().jobs(JobFilter(), 40, 60)
        repo().tenders(TenderTab.All, 20, 20)
        repo().documents(DocStatus.Approved, 20, 20)
        repo().reports(ReportStatus.Open, 20, 20)
        repo().reviews(ReviewTab.All, 20, 20)
        repo().inbox(20, 20)
        assertTrue(requests[0].query(), requests[0].query().contains("offset=40") && requests[0].query().contains("limit=60"))
        requests.drop(1).forEach { assertTrue(it.url.toString(), it.query().contains("offset=20") && it.query().contains("limit=20")) }
        requests.forEach { assertEquals(it.url.toString(), "count=exact", it.headers["Prefer"]) }
    }

    @Test fun `an export goes on until everything is there`() = runTest {
        val asked = mutableListOf<Int>()
        // The server gives no more than 1000 rows at once, however many are asked for; a row that moves meanwhile comes twice
        val all = everything(id = { n: Int -> n }) { offset, _ ->
            asked += offset
            AppResult.Success(Page((offset until minOf(offset + 1000, 2300)).map { if (it == 1000) 999 else it }, 2300L))
        }
        assertEquals(listOf(0, 1000, 2000), asked)
        assertEquals(2299, (all as AppResult.Success).value.size)
    }

    @Test fun `an export without one of its pieces is none`() = runTest {
        val failure = AppResult.Failure(ErrorKind.Network.toError())
        assertEquals(failure, everything(id = { n: Int -> n }) { offset, _ -> if (offset == 0) AppResult.Success(Page(listOf(1), 2L)) else failure })
    }

    @Test fun `an export ends when rows are deleted meanwhile`() = runTest {
        val all = everything(id = { n: Int -> n }) { offset, _ -> AppResult.Success(Page(if (offset == 0) listOf(1, 2) else emptyList(), 5L)) }
        assertEquals(listOf(1, 2), (all as AppResult.Success).value)
    }

    @Test fun `only the settings that were changed are sent`() {
        val before = SiteSettings(contactEmail = "a@b.dj", address = "Djibouti", announcementFr = "Bonjour")
        assertEquals(setOf("address"), AdminRepository.settingsPatch(before.copy(address = "Balbala"), before).keys)
        assertEquals(emptySet<String>(), AdminRepository.settingsPatch(before.copy(address = "Djibouti "), before).keys)
    }
}
