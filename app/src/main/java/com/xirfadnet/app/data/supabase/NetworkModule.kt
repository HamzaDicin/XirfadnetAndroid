package com.xirfadnet.app.data.supabase

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

/** One HTTP client for data, sign-up and pictures, so they share the connection to the server. */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val CONNECT_SECONDS = 20L

    /** How long a connection may stay silent. OkHttp's usual 10 seconds are too short for a slow mobile network. */
    private const val SILENCE_SECONDS = 30L

    /** Requests at the same time; they travel over one connection. */
    private const val PARALLEL_REQUESTS = 16

    /** Pictures at the same time: few, so that they don't take the whole of a slow connection from the texts. */
    private const val PARALLEL_PICTURES = 4
    private const val FADE_MS = 150

    @Provides
    @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(SILENCE_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(SILENCE_SECONDS, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun engine(okHttp: OkHttpClient): HttpClientEngine = OkHttp.create {
        preconfigured = okHttp
        config { dispatcher(Dispatcher().apply { maxRequestsPerHost = PARALLEL_REQUESTS }) }
    }

    /** Pictures stay on the phone once loaded: their address changes when the picture does. */
    @Provides
    @Singleton
    fun images(@ApplicationContext context: Context, okHttp: OkHttpClient): ImageLoader {
        val client = okHttp.newBuilder().dispatcher(Dispatcher().apply { maxRequestsPerHost = PARALLEL_PICTURES }).build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .crossfade(FADE_MS)
            .build()
    }
}
