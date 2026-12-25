package com.xirfadnet.app.data.supabase

import android.content.Context
import com.russhwolf.settings.SharedPreferencesSettings
import com.xirfadnet.app.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.SettingsCodeVerifierCache
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.websocket.RealtimeWebsocketFactory
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.resumable.MemoryResumableCache
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import java.net.URI
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Public connection values; only the anon (publishable) key ever ships in the app. */
data class SupabaseConfig(val url: String, val anonKey: String, val siteUrl: String) {
    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()
}

@Module
@InstallIn(SingletonComponent::class)
object SupabaseModule {
    private const val SESSION_PREFS = "supabase_session"

    @Provides
    @Singleton
    fun config(): SupabaseConfig = SupabaseConfig(
        url = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
        siteUrl = BuildConfig.SITE_URL.trimEnd('/'),
    )

    @Provides
    @Singleton
    fun json(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun client(
        @ApplicationContext context: Context,
        config: SupabaseConfig,
        json: Json,
        engine: HttpClientEngine,
        keeper: SessionKeeper,
    ): SupabaseClient {
        // Session kept in the app's private preferences (excluded from backups, see backup_rules.xml)
        val settings = SharedPreferencesSettings(context.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE))
        return buildSupabaseClient(config, json, engine, SettingsSessionManager(settings), SettingsCodeVerifierCache(settings), keeper)
    }
}

/** The app's Supabase client. Tests build the same one on a mock [engine]. */
@OptIn(SupabaseInternal::class)
@Suppress("LongParameterList")
internal fun buildSupabaseClient(
    config: SupabaseConfig,
    json: Json,
    engine: HttpClientEngine,
    sessions: SessionManager,
    codes: CodeVerifierCache,
    keeper: SessionKeeper,
    dispatcher: CoroutineDispatcher? = null,
    live: RealtimeWebsocketFactory? = null,
): SupabaseClient = createSupabaseClient(
    supabaseUrl = config.url.ifBlank { PLACEHOLDER_URL },
    supabaseKey = config.anonKey.ifBlank { "missing" },
) {
    defaultSerializer = KotlinXSerializer(json)
    httpEngine = engine
    requestTimeout = ANSWER_TIMEOUT
    httpConfig { install(SessionRequests(keeper)) }
    if (dispatcher != null) coroutineDispatcher = dispatcher
    install(Auth) {
        // Same links as the website: e-mails point to https://xirfadnet.com/..., which the app
        // opens through App Links (the session is in the URL fragment, as on the website).
        flowType = FlowType.IMPLICIT
        scheme = "https"
        host = URI(config.siteUrl).host ?: "xirfadnet.com"
        sessionManager = sessions
        codeVerifierCache = codes
        // The session is restored and renewed by SessionKeeper
        autoLoadFromStorage = false
        alwaysAutoRefresh = false
        enableLifecycleCallbacks = false
        autoSetupPlatform = false
    }
    install(Postgrest) {
        timeout = ANSWER_TIMEOUT
        maxRetries = READ_RETRIES
    }
    install(Storage) {
        transferTimeout = UPLOAD_TIMEOUT
        resumable { cache = MemoryResumableCache() } // not used; the default opens a preferences file for every request
    }
    install(Realtime) {
        websocketFactory = live
        // LiveConnection says when there is to be a connection
        connectOnSubscribe = false
        disconnectOnNoSubscriptions = false
        disconnectOnSessionLoss = false
    }
    install(Functions)
}.also(keeper::attach)

private const val PLACEHOLDER_URL = "https://example.invalid"

/** For a whole answer; a connection that stays silent is given up earlier (see NetworkModule). */
private val ANSWER_TIMEOUT = 60.seconds
private val UPLOAD_TIMEOUT = 10.minutes
private const val READ_RETRIES = 2
