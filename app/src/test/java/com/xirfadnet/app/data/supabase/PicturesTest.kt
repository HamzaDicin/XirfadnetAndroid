package com.xirfadnet.app.data.supabase

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ColorImage
import coil3.PlatformContext
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class PicturesTest {
    private val context: PlatformContext = ApplicationProvider.getApplicationContext()

    @Test fun `pictures use the app's client, a few at a time, and only once`() = runBlocking {
        val now = AtomicInteger()
        val most = AtomicInteger()
        val asked = AtomicInteger()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            asked.incrementAndGet()
            most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
            Thread.sleep(30)
            now.decrementAndGet()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_2).code(200).message("OK")
                .body("a picture".toResponseBody("image/png".toMediaType())).build()
        }.build()
        val images = NetworkModule.images(context, http)
        images.diskCache?.clear()
        // Only the way of a picture to the phone matters here, not what is in it
        val anyPicture = Decoder.Factory { result, _, _ ->
            Decoder {
                result.source.close()
                DecodeResult(ColorImage(), isSampled = false)
            }
        }
        suspend fun show(i: Int) = images.execute(
            ImageRequest.Builder(context).data("https://example.test/avatar-$i.png").decoderFactory(anyPicture).build(),
        )
        val shown = (1..12).map { async { show(it) } }.awaitAll()
        assertTrue(shown.toString(), shown.all { it is SuccessResult })
        assertTrue("at the same time: $most", most.get() in 2..4)
        images.memoryCache?.clear()
        assertTrue(show(1) is SuccessResult)
        assertEquals("the copy on the phone is used", 12, asked.get())
        images.shutdown()
    }
}
