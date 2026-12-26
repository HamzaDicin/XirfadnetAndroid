package com.xirfadnet.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.getOrNull
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.session
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowBitmapFactory
import java.io.File
import kotlin.time.Duration.Companion.minutes

/** Files the user picks, on their way to the server. */
@RunWith(AndroidJUnit4::class)
class UploadRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var server: FakeServer

    /** Another app with files, as the phone's picker opens it. */
    class Files : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = if (uri.toString().endsWith("pdf")) "application/pdf" else "image/heic"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (uri.lastPathSegment == "locked.pdf") throw SecurityException()
            return ParcelFileDescriptor.open(File(requireNotNull(context).cacheDir, uri.lastPathSegment.orEmpty()), ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor =
            MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(uri.lastPathSegment)) }

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
    }

    private fun file(name: String, size: Int): Uri {
        File(context.cacheDir, name).writeBytes(ByteArray(size))
        return "content://files/$name".toUri()
    }

    private val sent get() = server.requests.filter { it.url.encodedPath.startsWith("/storage/") }

    private suspend fun TestScope.uploads(): UploadRepository {
        Robolectric.setupContentProvider(Files::class.java, "files")
        server = FakeServer(this) { json("""{"Id":"1","Key":"documents/w1/1.pdf"}""") }
        return UploadRepository(server.client(session("t", 50.minutes, "w1")), context, backgroundScope)
    }

    @Test fun `a pdf is sent as it is`() = runTest {
        val path = uploads().upload(Bucket.Documents, "w1", file("cin.pdf", FIVE_MB)).getOrNull().orEmpty()
        assertTrue(path, path.matches(Regex("w1/\\d+-[a-z0-9]{6}\\.pdf")))
        val request = sent.single()
        assertEquals("/storage/v1/object/documents/$path", request.url.encodedPath)
        assertEquals("application/pdf" to FIVE_MB.toLong(), request.body.contentType.toString() to request.body.contentLength)
    }

    @Test fun `a file that the server would not take is refused before it is sent`() = runTest {
        val result = uploads().upload(Bucket.Documents, "w1", file("plan.pdf", FIVE_MB + 1))
        assertEquals(ErrorKind.FileTooLarge, (result as AppResult.Failure).error.kind)
        assertEquals(0, sent.size)
    }

    @Test fun `a picture this phone cannot read is refused with the reason`() = runTest {
        ShadowBitmapFactory.setAllowInvalidImageData(false)
        val result = uploads().upload(Bucket.Portfolio, "w1", file("photo.heic", 100))
        assertEquals(ErrorKind.FileType, (result as AppResult.Failure).error.kind)
    }

    @Test fun `a file that is gone or locked is not told as a missing connection`() = runTest {
        val uploads = uploads()
        for (name in listOf("gone.pdf", "locked.pdf")) {
            val result = uploads.upload(Bucket.Documents, "w1", "content://files/$name".toUri())
            assertEquals(name, ErrorKind.FileUnreadable, (result as AppResult.Failure).error.kind)
        }
        assertEquals(0, sent.size)
    }

    private companion object {
        /** The limit of the website's "documents" bucket. */
        const val FIVE_MB = 5_242_880
    }
}
