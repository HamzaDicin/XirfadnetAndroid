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
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.SettingsCodeVerifierCache
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.json.Json
import java.net.URI
import javax.inject.Singleton

/** Public connection values; only the anon (publishable) key ever ships in the app. */
data class SupabaseConfig(val url: String, val anonKey: String, val siteUrl: String) {
    val isConfigured: Boolean get() = url.isNotBlank() && anonKey.isNotBlank()
}

@Module
@InstallIn(SingletonComponent::class)
object SupabaseModule {
    private const val PLACEHOLDER_URL = "https://example.invalid"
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
    ): SupabaseClient = createSupabaseClient(
        supabaseUrl = config.url.ifBlank { PLACEHOLDER_URL },
        supabaseKey = config.anonKey.ifBlank { "missing" },
    ) {
        defaultSerializer = KotlinXSerializer(json)
        httpEngine = OkHttp.create()
        install(Auth) {
            // Same links as the website: e-mails point to https://xirfadnet.com/..., which the app
            // opens through App Links (the session is in the URL fragment, as on the website).
            flowType = FlowType.IMPLICIT
            scheme = "https"
            host = URI(config.siteUrl).host ?: "xirfadnet.com"
            // Session kept in the app's private preferences (excluded from backups, see backup_rules.xml)
            val settings = SharedPreferencesSettings(context.getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE))
            sessionManager = SettingsSessionManager(settings)
            codeVerifierCache = SettingsCodeVerifierCache(settings)
        }
        install(Postgrest)
        install(Storage)
        install(Realtime)
        install(Functions)
    }
}
