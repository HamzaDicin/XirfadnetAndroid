package com.xirfadnet.app.ui.verification

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Changes
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.Toast
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.user
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.model.WorkerProfileData
import com.xirfadnet.app.data.profile.ProfileRepository
import com.xirfadnet.app.data.profile.VerificationRepository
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
import com.xirfadnet.app.ui.theme.note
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
import io.mockk.verify
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Users send documents that show who they are, on a pretend server that may be slow or refuse. */
@RunWith(AndroidJUnit4::class)
class VerificationTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val changes = Changes()
    private val notices = Notices()
    private val cache = userCache()
    private val uploads = mockk<UploadRepository> {
        every { displayName(any()) } answers { firstArg<Uri>().lastPathSegment }
        every { removeLater(any(), any()) } just Runs
    }
    private lateinit var server: FakeServer

    /** What the server has; the newest comes first. */
    private val rows = mutableListOf(document("d1", "id", "pending"))

    private fun document(id: String, kind: String, status: String) =
        """{"id":"$id","kind":"$kind","file_path":"w1/$id.webp","status":"$status","created_at":"2026-12-20T08:00:00Z"}"""

    private val HttpRequestData.table get() = url.encodedPath.substringAfterLast('/')
    private val HttpRequestData.sent get() = (body as? TextContent)?.text.orEmpty()
    private val writes get() = server.requests.filter { it.method != HttpMethod.Get }.map { "${it.method.value} ${it.table} ${it.sent}".trim() }

    private fun FakeServer.reply(request: HttpRequestData): FakeServer.Reply = when (request.table) {
        "worker_profiles" -> json("""[{"id":"w1","is_verified":true}]""")
        "employer_profiles" -> json("""[{"id":"e1"}]""")
        "verification_documents" -> when (request.method) {
            HttpMethod.Post -> json("[" + document("d2", "certificate", "pending").also { rows.add(0, it) } + "]")
            HttpMethod.Delete -> json("[" + rows.removeAt(0) + "]")
            else -> json("[" + rows.joinToString() + "]")
        }
        else -> json("[]")
    }

    private fun FakeServer.refused() = json("""{"message":"new row violates row-level security policy","code":"42501"}""", HttpStatusCode.Forbidden)

    private suspend fun TestScope.page(
        role: Role = Role.Worker, handle: SavedStateHandle = SavedStateHandle(),
        answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply = { reply(it) },
    ): VerificationViewModel {
        val id = if (role == Role.Worker) "w1" else "e1"
        if (auth.state.value.user == null) auth.user(id, role)
        server = FakeServer(this, answer)
        val supabase = server.client(session("t", 50.minutes, id))
        val repository = VerificationRepository(supabase, uploads)
        return VerificationViewModel(handle, pageTools(auth, cache, changes, notices), repository, ProfileRepository(supabase, uploads), uploads)
            .also { look(it.documents, it.verified) }
    }

    /** Sending a file takes 5 seconds. */
    private fun uploading(result: () -> AppResult<String> = { AppResult.Success("w1/new.webp") }) =
        coEvery { uploads.upload(Bucket.Documents, any(), any()) } coAnswers {
            delay(5.seconds)
            result()
        }

    /** The messages of a page, or those shown after it was left. */
    private fun TestScope.said(messages: Flow<Toast>) = mutableListOf<UiText>().also { list ->
        backgroundScope.launch { messages.collect { list += it.text } }
        runCurrent()
    }

    private fun UiText.id() = (this as UiText.Res).id
    private val VerificationViewModel.shown get() = documents.value.value?.map { it.id }

    private val picture = "content://files/cap.jpg".toUri()

    private fun VerificationViewModel.fill() {
        choose(DocKind.Certificate)
        choose(picture)
        note("CAP Maçonnerie")
    }

    @Test fun `companies send their registration and workers their certificates`() = runTest {
        assertEquals(listOf(DocKind.Id, DocKind.Certificate), page().run { kinds.also { assertEquals(it.first(), form.value.kind) } })
        auth.user("e1", Role.Employer)
        assertEquals(listOf(DocKind.CompanyRegistration, DocKind.Id), page(Role.Employer).run { kinds.also { assertEquals(it.first(), form.value.kind) } })
    }

    @Test fun `the documents and the badge are there from the last time while the connection is slow`() = runTest {
        cache.of("w1").documents.write(listOf(VerificationDocument("d0", status = DocStatus.Approved)))
        cache.of("w1").workerProfile.write(WorkerProfileData(WorkerProfile("w1", isVerified = true), emptyList()))
        val page = page {
            delay(20.seconds)
            reply(it)
        }
        assertEquals(listOf("d0") to true, page.shown to page.verified.value)
        advanceTimeBy(21.seconds)
        assertEquals("and then as they are now", listOf("d1"), page.shown)
    }

    @Test fun `a document is in the list as soon as it is sent, and the form is empty again`() = runTest {
        uploading()
        var slow = false
        val page = page {
            if (slow && it.method == HttpMethod.Get) delay(20.seconds)
            reply(it)
        }
        val said = said(page.messages)
        slow = true
        page.fill()
        assertEquals(DocumentForm(DocKind.Certificate, picture.toString(), "cap.jpg", "CAP Maçonnerie"), page.form.value)
        page.submit()
        page.submit()
        assertTrue(page.sending.value)
        advanceTimeBy(6.seconds)
        assertFalse(page.sending.value)
        assertEquals(listOf("d2", "d1"), page.shown)
        assertEquals(DocumentForm(DocKind.Certificate), page.form.value)
        assertEquals(
            listOf("""POST verification_documents [{"user_id":"w1","kind":"certificate","file_path":"w1/new.webp","note":"CAP Maçonnerie"}]"""), writes,
        )
        assertEquals(listOf(R.string.verification_submitted), said.map { it.id() })
    }

    @Test fun `what could not be sent stays in the form and can be sent again`() = runTest {
        var result: AppResult<String> = FakeAuthRepository.failure("network")
        uploading { result }
        val page = page()
        val said = said(page.messages)
        page.fill()
        val filled = page.form.value
        page.submit()
        advanceTimeBy(6.seconds)
        assertEquals(filled to false, page.form.value to page.sending.value)
        result = AppResult.Success("w1/new.webp")
        page.submit()
        advanceTimeBy(6.seconds)
        assertEquals(listOf(R.string.errors_network, R.string.verification_submitted), said.map { it.id() })
    }

    @Test fun `what is changed while a document is sent is kept for the next one`() = runTest {
        uploading()
        val page = page()
        page.fill()
        page.submit()
        runCurrent()
        page.note("Permis")
        advanceTimeBy(6.seconds)
        assertEquals(DocumentForm(DocKind.Certificate, note = "Permis"), page.form.value)
    }

    @Test fun `without a file nothing is sent`() = runTest {
        val page = page()
        page.note("CAP")
        page.submit()
        assertFalse(page.sending.value)
        coVerify(exactly = 0) { uploads.upload(any(), any(), any()) }
    }

    @Test fun `the form is still filled in when Android has closed the app`() = runTest {
        val handle = SavedStateHandle()
        val filled = page(handle = handle).apply { fill() }.form.value
        val again = page(handle = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)) { awaitCancellation() }
        assertEquals("cap.jpg" to filled, again.form.value.name to again.form.value)
    }

    @Test fun `a document is sent and that is told although the page is left at once`() = runTest {
        uploading()
        val page = page()
        val later = said(notices.messages)
        val store = ViewModelStore().apply { put("page", page) }
        page.fill()
        page.submit()
        runCurrent()
        store.clear()
        advanceTimeBy(6.seconds)
        assertEquals(1, writes.size)
        assertEquals(listOf(R.string.verification_submitted), later.map { it.id() })
        assertEquals("the next visit begins with it", listOf("d2", "d1"), cache.of("w1").documents.read()?.map { it.id })
    }

    @Test fun `a document that is taken back is gone at once`() = runTest {
        val page = page {
            if (it.method == HttpMethod.Delete) delay(5.seconds)
            reply(it)
        }
        page.delete(page.documents.value.value.orEmpty().single())
        runCurrent()
        assertEquals(emptyList<String>(), page.shown)
        advanceTimeBy(6.seconds)
        assertEquals(emptyList<String>(), page.shown)
        verify(exactly = 1) { uploads.removeLater(Bucket.Documents, "w1/d1.webp") }
    }

    @Test fun `a document that was decided on meanwhile comes back as it is now`() = runTest {
        val page = page { if (it.method == HttpMethod.Delete) json("[]") else reply(it) }
        val said = said(page.messages)
        val pending = page.documents.value.value.orEmpty().single()
        rows[0] = document("d1", "id", "approved")
        page.delete(pending)
        runCurrent()
        assertEquals(listOf(DocStatus.Approved), page.documents.value.value?.map { it.status })
        assertEquals(listOf(R.string.errors_forbidden), said.map { it.id() })
    }

    @Test fun `what is refused is told`() = runTest {
        uploading()
        val page = page { if (it.method == HttpMethod.Post) refused() else reply(it) }
        val said = said(page.messages)
        page.fill()
        page.submit()
        advanceTimeBy(6.seconds)
        assertEquals(listOf("d1"), page.shown)
        assertEquals(listOf(R.string.errors_forbidden), said.map { it.id() })
    }
}
