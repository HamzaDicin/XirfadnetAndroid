package com.xirfadnet.app.data.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Same result as the website's browser-image-compression call: WebP, longest side at most
 * [maxDim], quality 0.8 lowered (then the size reduced) until the file is under [maxBytes].
 */
object ImageCompressor {
    const val START_QUALITY = 80
    private const val MIN_QUALITY = 30
    private const val QUALITY_STEP = 10
    private const val SHRINK = 0.85
    private const val MIN_SIDE = 64

    /** Size that fits [w]×[h] in a [maxDim] square without enlarging it. */
    fun fit(w: Int, h: Int, maxDim: Int): Pair<Int, Int> {
        val longest = max(w, h)
        if (longest <= maxDim) return w to h
        val scale = maxDim.toDouble() / longest
        return (w * scale).roundToInt().coerceAtLeast(1) to (h * scale).roundToInt().coerceAtLeast(1)
    }

    /** Power-of-two decode step so large photos are not fully decoded in memory. */
    fun sampleSize(w: Int, h: Int, maxDim: Int): Int {
        var sample = 1
        while (max(w, h) / (sample * 2) >= maxDim) sample *= 2
        return sample
    }

    /** Null when [input] is no picture that this phone can read. */
    fun compress(input: ByteArray, maxDim: Int, maxBytes: Long): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(input, 0, input.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDim) }
        val decoded = BitmapFactory.decodeByteArray(input, 0, input.size, opts) ?: return null
        var bitmap = rotate(decoded, orientation(input))
        var dim = maxDim
        while (true) {
            val (w, h) = fit(bitmap.width, bitmap.height, dim)
            val scaled = if (w == bitmap.width && h == bitmap.height) bitmap else bitmap.scale(w, h)
            var quality = START_QUALITY
            while (true) {
                val bytes = encode(scaled, quality)
                if (bytes.size <= maxBytes) return bytes
                if (quality - QUALITY_STEP < MIN_QUALITY) break
                quality -= QUALITY_STEP
            }
            if (max(w, h) <= MIN_SIDE) return encode(scaled, MIN_QUALITY)
            dim = (max(w, h) * SHRINK).roundToInt()
            bitmap = scaled
        }
    }

    @Suppress("DEPRECATION") // WEBP is lossy below quality 100 on API < 30
    private fun encode(bitmap: Bitmap, quality: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(format, quality, out)
            out.toByteArray()
        }
    }

    private fun orientation(input: ByteArray): Int =
        runCatching { ExifInterface(ByteArrayInputStream(input)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
            .getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    @Suppress("MagicNumber") // rotation angles
    private fun rotate(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return bitmap
        }
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
