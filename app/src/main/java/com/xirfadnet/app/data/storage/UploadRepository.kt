package com.xirfadnet.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.data.supabase.ApplicationScope
import com.xirfadnet.app.data.supabase.toAppError
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** Buckets and image limits of the website's src/lib/upload.ts. */
@Suppress("MagicNumber")
enum class Bucket(val id: String, val maxBytes: Long, val maxDim: Int) {
    Avatars("avatars", (0.3 * MB).toLong(), 512),
    Portfolio("portfolio", (0.6 * MB).toLong(), 1600),
    Documents("documents", (1.5 * MB).toLong(), 2000),
}

private const val MB = 1024.0 * 1024.0

/** The most the server takes for a document. Pictures are made smaller than that. */
private const val MAX_FILE = 5 * 1024 * 1024

/** A larger picture may not fit into the memory of a phone. */
private const val MAX_PICTURE = 50 * 1024 * 1024
private const val CACHE_SECONDS = 31_536_000
private const val RANDOM_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
private const val RANDOM_LENGTH = 6

object StoragePaths {
    private const val MAX_EXTENSION_LENGTH = 5

    /** `<uid>/<epoch ms>-<6 random chars>.<ext>`, the website's naming. */
    fun newPath(userId: String, ext: String, nowMs: Long = System.currentTimeMillis(), random: Random = Random.Default): String {
        val suffix = (1..RANDOM_LENGTH).map { RANDOM_CHARS[random.nextInt(RANDOM_CHARS.length)] }.joinToString("")
        return "$userId/$nowMs-$suffix.${ext.lowercase()}"
    }

    /** Storage path of a public URL of one of our buckets, or null for any other URL. */
    fun pathFromPublicUrl(url: String, bucket: Bucket): String? {
        val marker = "/storage/v1/object/public/${bucket.id}/"
        val i = url.indexOf(marker)
        return if (i >= 0) URLDecoder.decode(url.substring(i + marker.length), "UTF-8") else null
    }

    /** Extension of a picked file: from its name, else from its MIME type ("bin" when unknown). */
    fun extension(fileName: String?, mime: String?): String =
        fileName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= MAX_EXTENSION_LENGTH }?.lowercase()
            ?: when (mime) {
                "application/pdf" -> "pdf"
                else -> "bin"
            }
}

/** A file that would not be taken; the user need not wait until it is sent to know. */
private class Refused(val kind: ErrorKind) : Exception()

/** Uploads picked files; images are compressed to WebP first, other files (PDF) are sent as they are. */
@Singleton
class UploadRepository @Inject constructor(
    private val supabase: SupabaseClient,
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    /** Uploads [uri] and returns its storage path. */
    suspend fun upload(bucket: Bucket, userId: String, uri: Uri): AppResult<String> = runCatchingApp(::mapError) {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val isImage = mime.startsWith("image/")
        val file = withContext(Dispatchers.IO) { read(uri, if (isImage) MAX_PICTURE else MAX_FILE) }
        val body = if (isImage) withContext(Dispatchers.Default) { ImageCompressor.compress(file, bucket.maxDim, bucket.maxBytes) } else file
        val path = StoragePaths.newPath(userId, if (isImage) "webp" else StoragePaths.extension(displayName(uri), mime))
        if (body == null) throw Refused(ErrorKind.FileType)
        supabase.storage.from(bucket.id).upload(path, body) {
            upsert = false
            contentType = if (isImage) ContentType("image", "webp") else ContentType.parse(mime.ifEmpty { "application/octet-stream" })
            httpOverride { headers.append("cache-control", "max-age=$CACHE_SECONDS") }
        }
        path
    }

    /** The file, as long as it has no more than [limit] bytes: a larger one might not even fit into the memory. */
    private fun read(uri: Uri, limit: Int): ByteArray = try {
        context.contentResolver.openInputStream(uri)?.use { it.readUpTo(limit) }
    } catch (_: IOException) {
        null // gone, or in a cloud that cannot be reached
    } catch (_: SecurityException) {
        null // the app it comes from does not hand it out any more
    } ?: throw Refused(ErrorKind.FileUnreadable)

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val file = ByteArrayOutputStream()
        val part = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val size = read(part)
            if (size < 0) return file.toByteArray()
            file.write(part, 0, size)
            if (file.size() > limit) throw Refused(ErrorKind.FileTooLarge)
        }
    }

    private fun mapError(e: Throwable): AppError = if (e is Refused) e.kind.toError() else e.toAppError()

    fun publicUrl(bucket: Bucket, path: String): String = supabase.storage.from(bucket.id).publicUrl(path)

    /** Deletes a file that is not used any more. Nobody waits for it, and one that is left behind does no harm. */
    fun removeLater(bucket: Bucket, path: String) {
        scope.launch { runCatchingApp(::mapError) { supabase.storage.from(bucket.id).delete(path) } }
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
