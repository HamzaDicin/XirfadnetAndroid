package com.xirfadnet.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.supabase.toAppError
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** Uploads picked files; images are compressed to WebP first, other files (PDF) are sent as they are. */
@Singleton
class UploadRepository @Inject constructor(
    private val supabase: SupabaseClient,
    @param:ApplicationContext private val context: Context,
) {
    /** Uploads [uri] and returns its storage path. */
    suspend fun upload(bucket: Bucket, userId: String, uri: Uri): AppResult<String> = runCatchingApp({ it.toAppError() }) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty()
        val raw = withContext(Dispatchers.IO) { requireNotNull(resolver.openInputStream(uri)) { "unreadable" }.use { it.readBytes() } }
        val isImage = mime.startsWith("image/")
        val body = if (isImage) withContext(Dispatchers.Default) { ImageCompressor.compress(raw, bucket.maxDim, bucket.maxBytes) } else raw
        val ext = if (isImage) "webp" else StoragePaths.extension(displayName(uri), mime)
        val path = StoragePaths.newPath(userId, ext)
        supabase.storage.from(bucket.id).upload(path, body) {
            upsert = false
            contentType = if (isImage) ContentType("image", "webp") else ContentType.parse(mime.ifEmpty { "application/octet-stream" })
            httpOverride { headers.append("cache-control", "max-age=$CACHE_SECONDS") }
        }
        path
    }

    fun publicUrl(bucket: Bucket, path: String): String = supabase.storage.from(bucket.id).publicUrl(path)

    /** Best effort: a file left behind is harmless, a failed delete must not fail the user's action. */
    suspend fun removeQuietly(bucket: Bucket, path: String) {
        runCatchingApp({ it.toAppError() }) { supabase.storage.from(bucket.id).delete(path) }
    }

    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
