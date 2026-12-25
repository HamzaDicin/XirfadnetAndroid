package com.xirfadnet.app.data.supabase

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** One HTTP client for data, sign-up and pictures, so they share the connection to the server. */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    private const val CONNECT_SECONDS = 20L

    /** How long a connection may stay silent. OkHttp's usual 10 seconds are too short for a slow mobile network. */
    private const val SILENCE_SECONDS = 30L

    /** Requests at the same time; they travel over one connection. */
    private const val PARALLEL_REQUESTS = 16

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
}
