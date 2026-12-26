package com.xirfadnet.app.ui.profile

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.Txt
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.Toast
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.model.WorkerProfileData
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.testing.look
import com.xirfadnet.app.testing.pageTools
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.session
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.testing.userCache
import com.xirfadnet.app.ui.admin.errors
import com.xirfadnet.app.ui.navigation.shows
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The view models of the pages where users keep their profile and their pictures, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class ProfilePagesTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val changes = Changes()
    private val notices = Notices()
    private val cache = userCache()
    private val uploads = mockk<UploadRepository> {
        every { publicUrl(any(), any()) } answers { address(secondArg()) }
        every { removeLater(any(), any()) } just Runs
    }
    private lateinit var server: FakeServer

    /** What the server knows of the user; it remembers what it is sent. */
    private val rows = mutableMapOf(
        "worker_profiles" to row("""{"id":"w1","main_trade_id":1,"years_experience":4,"bio":"Walls","portfolio_photos":["${address("1.webp")}"]}"""),
        "employer_profiles" to row("""{"id":"e1","employer_type":"company","company_name":"ACME","description":"Roads"}"""),
    )

    private fun row(json: String) = Json.parseToJsonElement(json).jsonObject

    /** The worker's row was changed elsewhere, on the website for example. */
    private fun worker(columns: String) {
        rows["worker_profiles"] = JsonObject(rows.getValue("worker_profiles") + row(columns))
    }

    private fun portfolio(photos: List<String>) = worker("""{"portfolio_photos":[${photos.joinToString { "\"$it\"" }}]}""")

    private fun address(path: String) = "https://example.supabase.co/storage/v1/object/public/portfolio/$path"

    private val HttpRequestData.table get() = url.encodedPath.substringAfterLast('/')
    private val HttpRequestData.sent get() = (body as? TextContent)?.text.orEmpty()
    private val writes get() = server.requests.filter { it.method != HttpMethod.Get }.map { "${it.method.value} ${it.table} ${it.sent}" }

    private fun FakeServer.reply(request: HttpRequestData): FakeServer.Reply {
        val table = request.table
        if (request.method == HttpMethod.Patch) rows[table] = JsonObject(rows[table].orEmpty() + row(request.sent))
        return json(if (table == "worker_trades") """[{"trade_id":3}]""" else rows[table]?.let { "[$it]" } ?: "[]")
    }

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    private suspend fun TestScope.page(
        role: Role = Role.Worker, handle: SavedStateHandle = SavedStateHandle(),
        answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { reply(it) },
    ): ProfileEditViewModel {
        val id = if (role == Role.Worker) "w1" else "e1"
        if (auth.state.value.user == null) auth.user(id, role)
        server = FakeServer(this, answer)
        val profiles = ProfileRepository(server.client(session("t", 50.minutes, id)), uploads)
        return ProfileEditViewModel(handle, pageTools(auth, cache, changes, notices), profiles).also { look(it.state, it.details, it.photos) }
    }

    /** The messages of a page, or those shown after it was left. */
    private fun TestScope.said(messages: Flow<Toast>) = mutableListOf<UiText>().also { list ->
        backgroundScope.launch { messages.collect { list += it.text } }
        runCurrent()
    }

    private fun UiText.id() = (this as UiText.Res).id

    private suspend fun saved(bio: String = "Walls", photos: List<String> = emptyList()) = cache.of("w1").workerProfile
        .write(WorkerProfileData(WorkerProfile("w1", mainTradeId = 1, yearsExperience = 4, bio = bio, portfolioPhotos = photos), listOf(3)))

    // --- the form

    @Test fun `the profile is there from the last time while the connection is slow`() = runTest {
        saved(bio = "Floors")
        val page = page {
            delay(20.seconds)
            reply(it)
        }
        assertEquals("Ali Hassan" to "Floors", page.state.value.form?.let { it.fullName to it.bio })
        advanceTimeBy(41.seconds)
        assertEquals("and then as it is now", "Walls", page.state.value.form?.bio)
        assertFalse(page.state.value.changed)
    }

    @Test fun `what is typed stays while the rest follows the server`() = runTest {
        saved(bio = "Floors")
        val page = page {
            delay(20.seconds)
            worker("""{"years_experience":6}""")
            reply(it)
        }
        page.edit { it.copy(bio = "Roofs") }
        advanceTimeBy(41.seconds)
        assertEquals("Roofs" to "6", page.state.value.form?.let { it.bio to it.years })
        assertTrue(page.state.value.changed)
    }

    @Test fun `what is typed is still there when Android has closed the app`() = runTest {
        val handle = SavedStateHandle()
        page(handle = handle).edit { it.copy(bio = "Roofs") }
        val again = page(handle = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)) { awaitCancellation() }
        assertEquals("Roofs" to true, again.state.value.form?.bio to again.state.value.changed)
    }

    @Test fun `a trade that is taken away and chosen again is no change`() = runTest {
        worker("""{"main_trade_id":2}""")
        val page = page()
        page.edit { it.toggled(1) }
        assertEquals(listOf(1, 3) to true, page.state.value.form?.secondary to page.state.value.changed)
        listOf(3, 3, 1).forEach { trade -> page.edit { it.toggled(trade) } }
        assertEquals(listOf(3) to false, page.state.value.form?.secondary to page.state.value.changed)
    }

    @Test fun `a new name shows everywhere once it is saved, and only what was changed is sent`() = runTest {
        val before = changes.version(setOf(Topic.Profile))
        val page = page()
        val said = said(page.messages)
        page.edit { it.copy(fullName = " Ali Omar ") }
        assertTrue(page.state.value.changed)
        page.save()
        runCurrent()
        assertEquals(listOf("""PATCH profiles {"full_name":"Ali Omar"}"""), writes)
        assertEquals("Ali Omar", auth.state.value.user?.profile?.fullName)
        assertEquals("the profile is not asked for again", 0, auth.refreshes)
        assertEquals("Ali Omar" to false, page.state.value.form?.fullName to page.state.value.changed)
        assertEquals(listOf(R.string.common_saved), said.map { it.id() })
        assertTrue("other pages load it again", changes.version(setOf(Topic.Profile)) > before)
    }

    @Test fun `what is typed while saving is not taken for saved`() = runTest {
        val page = page {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            reply(it)
        }
        page.edit { it.copy(bio = "Walls and floors") }
        page.save()
        page.save()
        assertTrue(page.state.value.saving)
        page.edit { it.copy(bio = "Walls, floors and roofs") }
        advanceTimeBy(6.seconds)
        assertFalse(page.state.value.saving)
        assertEquals("Walls, floors and roofs" to true, page.state.value.form?.bio to page.state.value.changed)
        page.save()
        advanceTimeBy(6.seconds)
        assertEquals(
            listOf("""PATCH worker_profiles {"bio":"Walls and floors"}""", """PATCH worker_profiles {"bio":"Walls, floors and roofs"}"""), writes,
        )
        assertFalse(page.state.value.changed)
    }

    @Test fun `what is refused stays typed and can be sent again`() = runTest {
        var refuse = true
        val page = page { if (it.method == HttpMethod.Patch && refuse) refused() else reply(it) }
        val said = said(page.messages)
        page.edit { it.copy(bio = "Roofs") }
        page.save()
        runCurrent()
        assertEquals("Roofs" to true, page.state.value.form?.bio to page.state.value.changed)
        refuse = false
        page.save()
        runCurrent()
        assertEquals("Roofs" to false, page.state.value.form?.bio to page.state.value.changed)
        assertEquals(listOf(R.string.errors_forbidden, R.string.common_saved), said.map { it.id() })
    }

    @Test fun `what was asked for is saved and told although the page is left at once`() = runTest {
        val page = page {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            reply(it)
        }
        val later = said(notices.messages)
        val store = ViewModelStore().apply { put("page", page) }
        page.edit { it.copy(bio = "Roofs") }
        page.save()
        runCurrent()
        store.clear()
        advanceTimeBy(6.seconds)
        assertEquals(listOf(R.string.common_saved), later.map { it.id() })
        assertEquals("the next visit begins with it", "Roofs", cache.of("w1").workerProfile.read()?.profile?.bio)
    }

    @Test fun `a form with mistakes is not sent`() = runTest {
        val page = page()
        page.edit { it.copy(phone = "1", certificates = listOf(CertificateDraft(year = "1900"))) }
        assertEquals("nothing is red before it is sent", emptyMap<String, Int>(), page.state.value.errors)
        page.save()
        runCurrent()
        assertEquals(setOf("phone", "cert.0.title", "cert.0.year"), page.state.value.errors.keys)
        assertEquals(emptyList<String>() to false, writes to page.state.value.saving)
        page.edit { it.copy(phone = "77123456") }
        assertEquals("what is right again is not red any more", setOf("cert.0.title", "cert.0.year"), page.state.value.errors.keys)
    }

    @Test fun `a company saves only what it has changed`() = runTest {
        val page = page(Role.Employer)
        assertEquals("ACME" to "Roads", page.state.value.form?.let { it.companyName to it.description })
        page.edit { it.copy(description = "Roads and bridges") }
        page.save()
        runCurrent()
        assertEquals(listOf("""PATCH employer_profiles {"description":"Roads and bridges"}"""), writes)
        assertFalse(page.state.value.changed)
    }

    @Test fun `a profile that did not arrive can be asked for again`() = runTest {
        var down = true
        val page = page { if (down) json("""{"message":"down"}""", HttpStatusCode.InternalServerError) else reply(it) }
        advanceTimeBy(30.seconds)
        assertEquals(null to ErrorKind.Generic, page.state.value.form to page.details.value.error?.kind)
        down = false
        page.refresh()
        advanceTimeBy(1.seconds)
        assertEquals("Walls", page.state.value.form?.bio)
    }

    // --- pictures

    private fun picture(id: Int) = "content://pictures/$id".toUri()

    /** Uploads take 5 seconds each; [broken] ones fail as without a network. */
    private fun uploading(bucket: Bucket, broken: Set<Uri> = emptySet()) =
        coEvery { uploads.upload(bucket, "w1", any()) } coAnswers {
            delay(5.seconds)
            val file = thirdArg<Uri>()
            if (file in broken) FakeAuthRepository.failure("network") else AppResult.Success("${file.lastPathSegment}.webp")
        }

    @Test fun `picked pictures show at once, and those that were sent stay when a later one fails`() = runTest {
        uploading(Bucket.Portfolio, broken = setOf(picture(3)))
        val page = page()
        val said = said(page.messages)
        page.addPhotos(listOf(picture(2), picture(3), picture(4)))
        assertEquals(listOf(picture(2), picture(3), picture(4)), page.state.value.sending)
        advanceTimeBy(6.seconds)
        assertEquals(listOf(picture(3), picture(4)), page.state.value.sending)
        assertEquals(listOf(address("1.webp"), address("2.webp")), page.photos.value)
        assertEquals("it need not be loaded from the server", picture(2), page.state.value.picked[address("2.webp")])
        advanceTimeBy(6.seconds)
        assertEquals(emptyList<Uri>(), page.state.value.sending)
        assertEquals(listOf(address("1.webp"), address("2.webp")), page.photos.value)
        coVerify(exactly = 0) { uploads.upload(any(), any(), picture(4)) } // without a network it would fail as well
        assertEquals(listOf(Txt.profile_photosAdded(1), UiText.Res(R.string.errors_network)), said)
    }

    @Test fun `a picture the server does not take is left out, the others are sent`() = runTest {
        coEvery { uploads.upload(Bucket.Portfolio, "w1", any()) } answers {
            val file = thirdArg<Uri>()
            if (file == picture(2)) FakeAuthRepository.failure("mime type") else AppResult.Success("${file.lastPathSegment}.webp")
        }
        val page = page()
        val said = said(page.messages)
        page.addPhotos(listOf(picture(2), picture(3)))
        runCurrent()
        assertEquals(listOf(address("1.webp"), address("3.webp")), page.photos.value)
        assertEquals(listOf(Txt.profile_photosAdded(1), UiText.Res(R.string.errors_fileType)), said)
    }

    @Test fun `the next pictures wait when the server cannot answer`() = runTest {
        coEvery { uploads.upload(Bucket.Portfolio, "w1", any()) } returns AppResult.Failure(ErrorKind.Unavailable.toError())
        val page = page()
        val said = said(page.messages)
        page.addPhotos(listOf(picture(2), picture(3)))
        runCurrent()
        coVerify(exactly = 1) { uploads.upload(any(), any(), any()) }
        assertEquals(listOf(UiText.Res(R.string.errors_generic)), said)
    }

    @Test fun `there is room for twelve pictures, with those on their way`() = runTest {
        portfolio((1..9).map { address("$it") })
        uploading(Bucket.Portfolio)
        val page = page()
        page.addPhotos(listOf(picture(10), picture(11)))
        page.addPhotos(listOf(picture(12), picture(13)))
        assertEquals(listOf(picture(10), picture(11), picture(12)), page.state.value.sending)
        advanceTimeBy(16.seconds)
        assertEquals(12, page.photos.value.size)
        page.addPhotos(listOf(picture(13)))
        assertEquals(emptyList<Uri>(), page.state.value.sending)
    }

    @Test fun `a picture that was added on the website meanwhile is kept`() = runTest {
        saved(photos = listOf(address("1.webp")))
        portfolio(listOf(address("1.webp"), address("web.webp")))
        uploading(Bucket.Portfolio)
        val page = page {
            // The profile itself is slow to arrive
            if (it.url.parameters["select"].let { columns -> columns == null || columns == "*" } && it.method == HttpMethod.Get) delay(15.seconds)
            reply(it)
        }
        page.addPhotos(listOf(picture(2)))
        advanceTimeBy(6.seconds)
        assertEquals(listOf(address("1.webp"), address("web.webp"), address("2.webp")), page.photos.value)
        advanceTimeBy(30.seconds)
        assertEquals(listOf(address("1.webp"), address("web.webp"), address("2.webp")), page.photos.value)
    }

    @Test fun `removed pictures are gone at once, one after the other`() = runTest {
        portfolio(listOf("a", "b", "c"))
        val page = page {
            delay(1.seconds)
            reply(it)
        }
        advanceTimeBy(3.seconds)
        page.removePhoto("a")
        page.removePhoto("b")
        runCurrent()
        assertEquals(listOf("c"), page.photos.value)
        advanceTimeBy(10.seconds)
        assertEquals(listOf("""PATCH worker_profiles {"portfolio_photos":["b","c"]}""", """PATCH worker_profiles {"portfolio_photos":["c"]}"""), writes)
        assertEquals(listOf("c"), page.photos.value)
    }

    @Test fun `a picture that could not be removed comes back`() = runTest {
        val page = page {
            if (it.method == HttpMethod.Patch) delay(5.seconds)
            if (it.method == HttpMethod.Patch) refused() else reply(it)
        }
        val said = said(page.messages)
        page.removePhoto(address("1.webp"))
        runCurrent()
        assertEquals(emptyList<String>(), page.photos.value)
        advanceTimeBy(6.seconds)
        assertEquals(listOf(address("1.webp")), page.photos.value)
        assertEquals(listOf(R.string.errors_forbidden), said.map { it.id() })
    }

    @Test fun `a new picture of the user shows at once and goes when it is refused`() = runTest {
        uploading(Bucket.Avatars, broken = setOf(picture(3)))
        val page = page()
        val said = said(page.messages)
        page.changeAvatar(picture(2))
        page.changeAvatar(picture(9))
        assertEquals(picture(2), page.state.value.avatar)
        advanceTimeBy(6.seconds)
        assertNull(page.state.value.avatar)
        assertEquals(address("2.webp"), auth.state.value.user?.profile?.avatarUrl)
        assertEquals(picture(2), page.state.value.picked[address("2.webp")])
        page.changeAvatar(picture(3))
        assertEquals(picture(3), page.state.value.avatar)
        advanceTimeBy(6.seconds)
        assertNull(page.state.value.avatar)
        assertEquals("the one before is still there", address("2.webp"), auth.state.value.user?.profile?.avatarUrl)
        assertEquals(listOf(R.string.profile_photoUpdated, R.string.errors_network), said.map { it.id() })
        coVerify(exactly = 0) { uploads.upload(any(), any(), picture(9)) }
    }
}
