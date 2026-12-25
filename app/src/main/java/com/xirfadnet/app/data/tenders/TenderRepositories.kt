package com.xirfadnet.app.data.tenders

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.market.Selects
import com.xirfadnet.app.data.model.BidInput
import com.xirfadnet.app.data.model.CreatedTender
import com.xirfadnet.app.data.model.ManagedTender
import com.xirfadnet.app.data.model.MyBid
import com.xirfadnet.app.data.model.MyTender
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.model.TenderDetail
import com.xirfadnet.app.data.model.TenderInput
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.prefs.SettingsFile
import com.xirfadnet.app.data.supabase.toAppError
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

private fun mapError(e: Throwable) = e.toAppError()

/** TENDER_AUTH_COLS: the public columns plus the poster's contact details (signed-in users only). */
const val TENDER_AUTH_COLS = Selects.TENDER_PUBLIC + ", contact_phone, contact_whatsapp, contact_email"

@Serializable
private data class BidRow(
    @SerialName("tender_id") val tenderId: String,
    @SerialName("bidder_id") val bidderId: String,
    val amount: Long,
    @SerialName("duration_days") val durationDays: Int?,
    val message: String,
)

/** Tender pages: detail and quotes, posting, management by private link, and "my tenders". */
@Singleton
class TenderRepository @Inject constructor(private val supabase: SupabaseClient) {
    /** Contact columns are selected only when [signedIn], as TenderDetail.tsx. */
    suspend fun tender(id: String, signedIn: Boolean): AppResult<TenderDetail?> = runCatchingApp(::mapError) {
        supabase.from("tenders").select(Columns.raw(if (signedIn) TENDER_AUTH_COLS else Selects.TENDER_PUBLIC)) {
            filter { eq("id", id) }
        }.decodeSingleOrNull<TenderDetail>()
    }

    suspend fun bidCount(tenderId: String): AppResult<Int> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("tender_bid_count", buildJsonObject { put("p_tender", tenderId) }).decodeAs<Int>()
    }

    suspend fun myBid(tenderId: String, userId: String): AppResult<TenderBid?> = runCatchingApp(::mapError) {
        supabase.from("tender_bids").select {
            filter {
                eq("tender_id", tenderId)
                eq("bidder_id", userId)
            }
        }.decodeSingleOrNull<TenderBid>()
    }

    /**
     * Inserts the quote, or updates [existingId] (one quote per bidder and tender); one that was withdrawn meanwhile, on
     * another phone, is sent as a new one. Returns it as the server has saved it.
     */
    suspend fun saveBid(tenderId: String, userId: String, existingId: String?, bid: BidInput): AppResult<TenderBid> = runCatchingApp(::mapError) {
        val row = BidRow(tenderId, userId, bid.amount, bid.durationDays, bid.message.trim())
        val changed = existingId?.let { id ->
            supabase.from("tender_bids").update(row) {
                select()
                filter { eq("id", id) }
            }.decodeSingleOrNull<TenderBid>()
        }
        changed ?: supabase.from("tender_bids").insert(row) { select() }.decodeSingle<TenderBid>()
    }

    suspend fun withdrawBid(bidId: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("tender_bids").delete { filter { eq("id", bidId) } }
        Unit
    }

    /** create_tender with the honeypot (p_website) always empty: people never fill it. */
    suspend fun create(input: TenderInput): AppResult<CreatedTender> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("create_tender", createArgs(input)).decodeAs<CreatedTender>()
    }

    /** null when the link is invalid or the tender was deleted. */
    suspend fun byToken(token: String): AppResult<ManagedTender?> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("get_tender_by_token", buildJsonObject { put("p_token", token) }).decodeAs<ManagedTender?>()
    }

    suspend fun setStatus(token: String, status: TenderStatus): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc(
            "update_tender_by_token",
            buildJsonObject {
                put("p_token", token)
                put("p_status", status.name.lowercase())
            },
        )
        Unit
    }

    suspend fun delete(token: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("delete_tender_by_token", buildJsonObject { put("p_token", token) })
        Unit
    }

    suspend fun myTenders(): AppResult<List<MyTender>> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("my_tenders").decodeList<MyTender>()
    }

    suspend fun myBids(userId: String): AppResult<List<MyBid>> = runCatchingApp(::mapError) {
        supabase.from("tender_bids").select(Columns.raw("id, amount, created_at, tender:tenders(id, title, status)")) {
            filter { eq("bidder_id", userId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<MyBid>()
    }

    companion object {
        fun createArgs(input: TenderInput) = buildJsonObject {
            put("p_title", input.title)
            put("p_description", input.description)
            put("p_trade_id", input.tradeId)
            put("p_location_id", input.locationId)
            put("p_budget_min", input.budgetMin)
            put("p_budget_max", input.budgetMax)
            put("p_deadline", input.deadline)
            put("p_contact_name", input.contactName)
            put("p_contact_phone", input.contactPhone)
            put("p_contact_whatsapp", input.contactWhatsapp)
            put("p_contact_email", input.contactEmail)
            put("p_website", JsonNull)
        }
    }
}

/**
 * Management links of tenders posted from this device (lib/tenderLinks.ts): anonymous posters
 * have no account, so the private link is their only way back. Newest first, at most 20.
 */
@Singleton
class SavedTendersStore internal constructor(private val links: SettingsFile, private val json: Json) {
    @Inject constructor(@ApplicationContext context: Context, json: Json) : this(SettingsFile(context, "tender_links"), json)

    private val key = stringPreferencesKey("xn-my-tenders")
    private val serializer = ListSerializer(SavedTender.serializer())

    val saved: Flow<List<SavedTender>> = links.data.map { decode(it[key]) }

    suspend fun save(tender: SavedTender) {
        links.edit { it[key] = json.encodeToString(serializer, add(decode(it[key]), tender)) }
    }

    /** The link does not lead anywhere any more. */
    suspend fun forget(token: String) {
        links.edit { prefs -> prefs[key] = json.encodeToString(serializer, decode(prefs[key]).filterNot { it.token == token }) }
    }

    private fun decode(raw: String?): List<SavedTender> =
        raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    companion object {
        const val MAX = 20

        /** saveTenderLink: the tender moves to the top, older duplicates go, the list keeps [MAX]. */
        fun add(list: List<SavedTender>, tender: SavedTender): List<SavedTender> = (listOf(tender) + list.filterNot { it.id == tender.id }).take(MAX)
    }
}
