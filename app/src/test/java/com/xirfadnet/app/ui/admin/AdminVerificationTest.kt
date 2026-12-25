package com.xirfadnet.app.ui.admin

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.testing.AdminPageTest
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.reopened
import io.ktor.client.request.HttpRequestData
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.time.Duration.Companion.seconds

private const val DOCUMENTS = "verification_documents"

/** The documents that wait for a decision, on a pretend server. */
@RunWith(AndroidJUnit4::class)
class AdminVerificationTest : AdminPageTest() {
    private val phone: Context = ApplicationProvider.getApplicationContext()

    private fun document(id: String, status: String = "pending", file: String = "u1/$id.jpg") =
        """{"id":"$id","kind":"id","file_path":"$file","status":"$status","user":{"id":"u1","full_name":"Ali","role":"worker"}}"""

    private val HttpRequestData.tab get() = url.parameters["status"].orEmpty().removePrefix("eq.")

    private suspend fun TestScope.page(
        handle: SavedStateHandle = SavedStateHandle(), answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): OpenPage<AdminVerificationViewModel> {
        val page = AdminVerificationViewModel(handle, tools(), repository(answer), DocumentReader(phone))
        return OpenPage(this, page, page.messages, page.documents)
    }

    private val AdminVerificationViewModel.ids get() = documents.value.items.map { it.id }

    @Test fun `documents of the tab before do not appear under the new tab`() = runTest {
        val page = page { request ->
            if (request.tab == "approved") delay(5.seconds) else delay(10.seconds)
            rows(document(if (request.tab == "approved") "a1" else "p1", request.tab))
        }.model
        page.select(DocStatus.Approved)
        advanceTimeBy(6.seconds)
        assertEquals(listOf("a1"), page.ids)
        advanceTimeBy(6.seconds)
        assertEquals(listOf("a1"), page.ids)
    }

    @Test fun `each tab is there from the last time`() = runTest {
        val first = page { rows(document("${it.tab}1", it.tab)) }
        first.model.select(DocStatus.Rejected)
        runCurrent()
        first.leave()
        val offline = page { throw IOException("no network") }.model
        assertEquals(listOf("pending1"), offline.ids)
        offline.select(DocStatus.Rejected)
        runCurrent()
        assertEquals(listOf("rejected1"), offline.ids)
    }

    @Test fun `a second tap does not approve a document twice`() = runTest {
        val page = page { if (it.changes) done().also { delay(5.seconds) } else rows(document("p1"), document("p2")) }.model
        val first = page.documents.value.items.first()
        page.approve(first)
        page.approve(first)
        advanceTimeBy(6.seconds)
        assertEquals(1, changed(DOCUMENTS).size)
    }

    @Test fun `an approved document stays until the server has it, so that no tap hits the next one`() = runTest {
        var approved = false
        val open = page { request ->
            when {
                request.changes -> done().also { delay(5.seconds) }.also { approved = true }
                approved -> rows(document("p2")).also { delay(5.seconds) }
                else -> rows(document("p1"), document("p2"), total = 2)
            }
        }
        val page = open.model
        page.approve(page.documents.value.items.first())
        runCurrent()
        assertEquals(listOf("p1", "p2"), page.ids)
        assertEquals("its new state shows at once", DocStatus.Approved, page.documents.value.items.first().status)
        assertEquals(setOf("p1"), page.busy.value)
        advanceTimeBy(6.seconds)
        assertEquals(listOf("p2") to 1L, page.ids to page.documents.value.total)
        assertEquals(listOf(R.string.admin_verification_approvedToast), open.said.map { it.id() })
    }

    @Test fun `an approved document does not come back when its tab is opened again`() = runTest {
        var slow = 0
        val page = page { request ->
            if (request.changes) return@page done().also { delay(3.seconds) }
            delay(slow.seconds)
            rows(document("${request.tab}1", request.tab), document("${request.tab}2", request.tab))
        }.model
        page.approve(page.documents.value.items.first())
        runCurrent()
        page.select(DocStatus.Approved)
        advanceTimeBy(4.seconds)
        slow = 10
        page.select(DocStatus.Pending)
        runCurrent()
        assertEquals("while the tab is loaded again", listOf("pending2"), page.ids)
    }

    @Test fun `a refused decision leaves the document as it was`() = runTest {
        val open = page { if (it.changes) refused().also { delay(3.seconds) } else rows(document("p1")) }
        open.model.approve(open.model.documents.value.items.single())
        advanceTimeBy(4.seconds)
        assertEquals(DocStatus.Pending, open.model.documents.value.items.single().status)
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
        assertEquals(emptySet<String>(), open.model.busy.value)
    }

    @Test fun `the users and the public list of workers follow a decision`() = runTest {
        val page = page { if (it.changes) done() else rows(document("p1")) }.model
        val before = listOf(Topic.Documents, Topic.Users, Topic.Profile).map { changes.version(setOf(it)) }
        page.approve(page.documents.value.items.single())
        runCurrent()
        assertEquals(before.map { it + 1 }, listOf(Topic.Documents, Topic.Users, Topic.Profile).map { changes.version(setOf(it)) })
    }

    // --- a rejection

    @Test fun `a document is rejected with a reason of at least three characters`() = runTest {
        val open = page { request ->
            if (request.changes) return@page done().also { delay(3.seconds) }
            if (asked(DOCUMENTS).size > 1) delay(20.seconds)
            rows(document("p1"), document("p2"))
        }
        val page = open.model
        page.reject(page.documents.value.items.first())
        page.rejecting.edit { it.copy(reason = " ab ") }
        page.sendRejection()
        runCurrent()
        assertEquals("too short", 0, changed(DOCUMENTS).size)
        page.rejecting.edit { it.copy(reason = " Too blurry ") }
        page.sendRejection()
        page.sendRejection()
        advanceTimeBy(4.seconds)
        assertEquals(listOf("""{"status":"rejected","rejection_reason":"Too blurry"}"""), changed(DOCUMENTS))
        assertNull(page.rejecting.state.value.form)
        assertEquals(listOf(R.string.admin_verification_rejectedToast), open.said.map { it.id() })
        assertEquals(listOf("p2"), page.ids)
    }

    @Test fun `the reason stays in the sheet when the server refuses, and when Android closes the app`() = runTest {
        val handle = SavedStateHandle()
        val open = page(handle) { if (it.changes) refused() else rows(document("p1")) }
        val page = open.model
        page.reject(page.documents.value.items.single())
        page.rejecting.edit { it.copy(reason = "Too blurry") }
        page.sendRejection()
        runCurrent()
        assertEquals("Too blurry" to R.string.errors_forbidden, page.rejecting.state.value.let { it.form?.reason to it.error?.id() })
        assertEquals("the sheet says it", emptyList<UiText>(), open.said)
        val again = page(handle.reopened()) { rows(document("p1")) }.model
        assertEquals("Too blurry" to "p1", again.rejecting.state.value.form?.let { it.reason to it.document.id })
    }

    // --- looking at a document

    private fun HttpRequestData.isFile() = "/storage/v1/object/" in url.encodedPath

    @Test fun `a document that comes after it was closed is not shown`() = runTest {
        val page = page { if (it.isFile()) json("no picture").also { delay(5.seconds) } else rows(document("p1"), document("p2")) }.model
        val (first, second) = page.documents.value.items
        page.view(first)
        runCurrent()
        assertEquals(Preview.Loading, page.preview.value?.content)
        page.closePreview()
        page.view(second)
        advanceTimeBy(3.seconds)
        assertEquals("p2" to Preview.Loading, page.preview.value?.let { it.document.id to it.content })
        advanceTimeBy(3.seconds)
        assertEquals("p2", page.preview.value?.document?.id)
        assertTrue(page.preview.value?.content is Preview.Picture)
        page.view(first)
        runCurrent()
        page.closePreview()
        advanceTimeBy(10.seconds)
        assertNull("nothing opens by itself", page.preview.value)
    }

    @Test fun `a document that was just looked at is not downloaded again`() = runTest {
        val page = page { if (it.isFile()) json("no picture") else rows(document("p1")) }.model
        val document = page.documents.value.items.single()
        repeat(2) {
            page.view(document)
            runCurrent()
            assertTrue(page.preview.value?.content is Preview.Picture)
            page.closePreview()
        }
        assertEquals(1, server.requests.count { it.isFile() })
    }

    @Test fun `why a document cannot be loaded is said in its place, and it can be tried again`() = runTest {
        var offline = true
        val page = page { request ->
            if (!request.isFile()) return@page rows(document("p1"))
            if (offline) throw IOException("no network")
            json("no picture")
        }.model
        page.view(page.documents.value.items.single())
        advanceTimeBy(30.seconds)
        assertEquals(R.string.errors_network, (page.preview.value?.content as Preview.Failed).error.message.id())
        offline = false
        page.view(page.documents.value.items.single())
        runCurrent()
        assertTrue(page.preview.value?.content is Preview.Picture)
    }

    @Test fun `a PDF that cannot be read leaves nothing on the phone`() = runTest {
        assertEquals(Preview.Unsupported, DocumentReader(phone).read("not a PDF".toByteArray(), pdf = true))
        assertEquals(emptyList<String>(), phone.cacheDir.walk().filter { it.isFile }.map { it.name }.toList())
    }

    @Test fun `a link for another app is asked for once and forgotten when it was used`() = runTest {
        val page = page { request ->
            if ("/object/sign/" !in request.url.encodedPath) return@page rows(document("p1"))
            delay(3.seconds)
            json("""{"signedURL":"/object/sign/documents/u1/p1.jpg?token=x"}""")
        }.model
        val document = page.documents.value.items.single()
        page.openElsewhere(document)
        page.openElsewhere(document)
        advanceTimeBy(4.seconds)
        assertTrue(page.link.value.orEmpty(), page.link.value.orEmpty().endsWith("/object/sign/documents/u1/p1.jpg?token=x"))
        assertEquals(1, server.requests.count { "/object/sign/" in it.url.encodedPath })
        page.linkOpened()
        assertNull(page.link.value)
        assertFalse(document.isPdf)
    }
}
