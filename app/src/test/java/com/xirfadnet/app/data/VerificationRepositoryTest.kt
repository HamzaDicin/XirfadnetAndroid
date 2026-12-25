package com.xirfadnet.app.data

import android.net.Uri
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.profile.VerificationRepository
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.session
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** The documents with which users show who they are, as they are written to the server. */
class VerificationRepositoryTest {
    private lateinit var server: FakeServer
    private val uploads = mockk<UploadRepository> {
        coEvery { upload(Bucket.Documents, any(), any()) } returns AppResult.Success("e1/1.webp")
        every { removeLater(any(), any()) } just Runs
    }
    private val file = mockk<Uri>()

    private suspend fun TestScope.repository(answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply): VerificationRepository {
        server = FakeServer(this, answer)
        return VerificationRepository(server.client(session("t", 50.minutes, "e1")), uploads)
    }

    private val HttpRequestData.table get() = url.encodedPath.substringAfterLast('/')
    private val sent get() = server.requests.map { "${it.method.value} ${it.table} ${(it.body as? TextContent)?.text.orEmpty()}".trim() }

    @Test fun `a document is given back as the server keeps it`() = runTest {
        val row = """{"id":"d1","kind":"certificate","file_path":"e1/1.webp","status":"pending","created_at":"2026-12-20T08:00:00Z"}"""
        val documents = repository { json("[$row]") }
        val document = documents.submit("e1", DocKind.Certificate, file, " CAP ").getOrNull()
        assertEquals("d1" to "2026-12-20T08:00:00Z", document?.let { it.id to it.createdAt })
        assertEquals(listOf("""POST verification_documents [{"user_id":"e1","kind":"certificate","file_path":"e1/1.webp","note":"CAP"}]"""), sent)
    }

    @Test fun `the registration of a company is named in its profile, and counts as sent when that fails`() = runTest {
        val documents = repository {
            if (it.table == "employer_profiles") json("""{"message":"down"}""", HttpStatusCode.InternalServerError)
            else json("""[{"id":"d1","kind":"company_registration"}]""")
        }
        assertEquals("d1", documents.submit("e1", DocKind.CompanyRegistration, file).getOrNull()?.id)
        assertTrue(sent.toString(), """PATCH employer_profiles {"registration_doc_path":"e1/1.webp"}""" in sent)
    }

    @Test fun `a document is taken back with its file`() = runTest {
        val documents = repository { json("""[{"id":"d1"}]""") }
        assertEquals(AppResult.Success(Unit), documents.delete(VerificationDocument("d1", filePath = "e1/1.webp")))
        assertEquals("eq.d1", server.requests.single().url.parameters["id"])
        verify { uploads.removeLater(Bucket.Documents, "e1/1.webp") }
    }

    @Test fun `the file of a document that was decided on meanwhile stays`() = runTest {
        val documents = repository { json("[]") } // the rules of the database let nobody take it back: no row was deleted
        val result = documents.delete(VerificationDocument("d1", filePath = "e1/1.webp"))
        assertEquals(ErrorKind.Forbidden, (result as AppResult.Failure).error.kind)
        verify(exactly = 0) { uploads.removeLater(any(), any()) }
    }
}
