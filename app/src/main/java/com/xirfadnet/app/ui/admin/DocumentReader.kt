package com.xirfadnet.app.ui.admin

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import com.xirfadnet.app.core.result.AppError
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.math.roundToInt

/** What is shown of a document. */
sealed interface Preview {
    data object Loading : Preview

    /** A picture as it was sent; it is decoded where it is shown, as large as it is needed there. */
    class Picture(val bytes: ByteArray) : Preview

    class Pages(val pages: List<ImageBitmap>) : Preview

    /** Another app has to open it. */
    data object Unsupported : Preview

    data class Failed(val error: AppError) : Preview
}

/** Makes a downloaded document ready to be shown. Nothing of it stays on the phone. */
class DocumentReader @Inject constructor(@param:ApplicationContext private val context: Context) {
    suspend fun read(bytes: ByteArray, pdf: Boolean): Preview =
        if (pdf) withContext(Dispatchers.IO) { runCatching { pages(bytes) }.getOrDefault(Preview.Unsupported) } else Preview.Picture(bytes)

    /** Android reads a PDF from a file only. It is deleted as soon as it is open: what is open can still be read. */
    private fun pages(bytes: ByteArray): Preview {
        val file = File.createTempFile("document", null, context.cacheDir)
        val open = try {
            file.writeBytes(bytes)
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            file.delete()
        }
        val pages = open.use { PdfRenderer(it).use(::draw) }
        return if (pages.isEmpty()) Preview.Unsupported else Preview.Pages(pages)
    }

    private fun draw(document: PdfRenderer): List<ImageBitmap> {
        val count = minOf(document.pageCount, MAX_PAGES)
        val side = if (count <= FEW_PAGES) LARGE else SMALL
        return List(count) { index ->
            document.openPage(index).use { page ->
                val scale = side / maxOf(page.width, page.height)
                val picture = createBitmap((page.width * scale).roundToInt(), (page.height * scale).roundToInt())
                picture.eraseColor(Color.WHITE)
                page.render(picture, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                picture.asImageBitmap()
            }
        }
    }

    private companion object {
        const val MAX_PAGES = 10

        /** Few pages are drawn large enough to read small print; of many, all together would not fit into the memory of a small phone. */
        const val FEW_PAGES = 3
        const val LARGE = 1800f
        const val SMALL = 1000f
    }
}
