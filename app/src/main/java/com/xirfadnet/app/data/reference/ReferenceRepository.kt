package com.xirfadnet.app.data.reference

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.db.CachedJson
import com.xirfadnet.app.data.db.LocationEntity
import com.xirfadnet.app.data.db.ReferenceDao
import com.xirfadnet.app.data.db.TradeEntity
import com.xirfadnet.app.data.model.Location
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.model.Trade
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Trades and locations with name look-ups (the website's useNames()). */
data class ReferenceData(val trades: List<Trade> = emptyList(), val locations: List<Location> = emptyList()) {
    private val tradeById = trades.associateBy { it.id }
    private val locationById = locations.associateBy { it.id }

    fun trade(id: Int?): Trade? = id?.let { tradeById[it] }
    fun tradeName(id: Int?, lang: AppLanguage): String = trade(id)?.localName(lang).orEmpty()
    fun locationName(id: Int?, lang: AppLanguage): String = id?.let { locationById[it] }?.localName(lang).orEmpty()
}

/**
 * Reference data is read from Room and refreshed from the server (same filters and order as
 * the website's useReference.ts), so pickers and names keep working offline.
 */
@Singleton
class ReferenceRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val dao: ReferenceDao,
    private val json: Json,
) {
    val trades: Flow<List<Trade>> = dao.trades().map { list -> list.map { it.toModel() } }
    val locations: Flow<List<Location>> = dao.locations().map { list -> list.map { it.toModel() } }
    val data: Flow<ReferenceData> = combine(trades, locations) { t, l -> ReferenceData(t, l) }
    val settings: Flow<SiteSettings?> = dao.json(SETTINGS_KEY).map { row ->
        row?.let { runCatching { json.decodeFromString(SiteSettings.serializer(), it.json) }.getOrNull() }
    }

    internal var now: () -> Long = System::currentTimeMillis
    private var loadedAt: Long? = null

    /**
     * Loads the three lists until each of them has arrived, unless that was only a few minutes ago; what cannot be
     * loaded stays as it was.
     */
    suspend fun keepCurrent() {
        if (loadedAt?.let { now() - it in 0..FRESH_FOR.inWholeMilliseconds } == true) return
        for (pause in RETRY_PAUSES) {
            if (refresh()) return
            delay(pause)
        }
    }

    /** Loads the three lists once; false when something could not be loaded. */
    suspend fun refresh(): Boolean = coroutineScope {
        listOf<suspend () -> Unit>(::loadTrades, ::loadLocations, ::loadSettings)
            .map { load -> async { runCatchingApp({ it.toAppError() }) { load() } is AppResult.Success } }
            .awaitAll().all { it }
            .also { if (it) loadedAt = now() }
    }

    private suspend fun loadTrades() = dao.replaceTrades(
        supabase.from("trades").select {
            filter { eq("is_active", true) }
            order("sort_order", Order.ASCENDING)
            order("id", Order.ASCENDING)
        }.decodeList<Trade>().map(TradeEntity::of),
    )

    private suspend fun loadLocations() = dao.replaceLocations(
        supabase.from("locations").select {
            filter { eq("is_active", true) }
            order("sort_order", Order.ASCENDING)
            order("id", Order.ASCENDING)
        }.decodeList<Location>().map(LocationEntity::of),
    )

    private suspend fun loadSettings() {
        val settings = supabase.from("site_settings").select { filter { eq("id", 1) } }.decodeSingleOrNull<SiteSettings>() ?: return
        dao.putJson(CachedJson(SETTINGS_KEY, json.encodeToString(SiteSettings.serializer(), settings), System.currentTimeMillis()))
    }

    private companion object {
        val RETRY_PAUSES = listOf(5, 10, 20, 40, 60, 120).map { it.seconds }
        val FRESH_FOR = 10.minutes
        const val SETTINGS_KEY = "site_settings"
    }
}
