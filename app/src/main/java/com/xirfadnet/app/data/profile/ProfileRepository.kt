package com.xirfadnet.app.data.profile

import android.net.Uri
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.model.Certificate
import com.xirfadnet.app.data.model.EmployerInput
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.PersonalInput
import com.xirfadnet.app.data.model.WorkerInput
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.model.WorkerProfileData
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.StoragePaths
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class TradeLink(@SerialName("worker_id") val workerId: String, @SerialName("trade_id") val tradeId: Int)

@Serializable
private data class Portfolio(@SerialName("portfolio_photos") val photos: List<String> = emptyList())

/**
 * The signed-in user's own profile (ProfileEdit.tsx). Only what was changed is sent: the page may show the copy on this
 * phone, and the rest may have been changed on the website since.
 */
@Singleton
class ProfileRepository @Inject constructor(private val supabase: SupabaseClient, private val uploads: UploadRepository) {
    private fun mapError(e: Throwable): AppError = e.toAppError()

    suspend fun worker(userId: String): AppResult<WorkerProfileData> = runCatchingApp(::mapError) {
        coroutineScope {
            val profile = async { supabase.from("worker_profiles").select { filter { eq("id", userId) } }.decodeSingle<WorkerProfile>() }
            val trades = supabase.from("worker_trades").select(Columns.list("trade_id")) { filter { eq("worker_id", userId) } }
                .decodeList<JsonObject>()
                .mapNotNull { (it["trade_id"] as? JsonPrimitive)?.content?.toIntOrNull() }
            WorkerProfileData(profile.await(), trades)
        }
    }

    suspend fun employer(userId: String): AppResult<EmployerProfile> = runCatchingApp(::mapError) {
        supabase.from("employer_profiles").select { filter { eq("id", userId) } }.decodeSingle<EmployerProfile>()
    }

    /** Saves what is different from [before]. */
    suspend fun saveWorker(userId: String, input: WorkerInput, before: WorkerInput): AppResult<Unit> = runCatchingApp(::mapError) {
        coroutineScope {
            launch { save("profiles", userId, input.personal.row(), before.personal.row()) }
            launch { save("worker_profiles", userId, input.row(), before.row()) }
            launch { addTrades(userId, input.otherTrades - before.otherTrades.toSet()) }
            launch { removeTrades(userId, before.otherTrades - input.otherTrades.toSet()) }
        }
    }

    /** Saves what is different from [before]. */
    suspend fun saveEmployer(userId: String, input: EmployerInput, before: EmployerInput): AppResult<Unit> = runCatchingApp(::mapError) {
        coroutineScope {
            launch { save("profiles", userId, input.personal.row(), before.personal.row()) }
            launch { save("employer_profiles", userId, input.row(), before.row()) }
        }
    }

    private suspend fun save(table: String, userId: String, now: JsonObject, before: JsonObject) {
        val changed = JsonObject(now.filter { (column, value) -> value != before[column] })
        if (changed.isNotEmpty()) supabase.from(table).update(changed) { filter { eq("id", userId) } }
    }

    private suspend fun addTrades(userId: String, trades: List<Int>) {
        if (trades.isNotEmpty()) supabase.from("worker_trades").upsert(trades.map { TradeLink(userId, it) }) { ignoreDuplicates = true }
    }

    private suspend fun removeTrades(userId: String, trades: List<Int>) {
        if (trades.isEmpty()) return
        supabase.from("worker_trades").delete {
            filter {
                eq("worker_id", userId)
                isIn("trade_id", trades)
            }
        }
    }

    /** Uploads a new photo of the user and saves it, then deletes the previous file. Gives the new address. */
    suspend fun changeAvatar(userId: String, uri: Uri, oldUrl: String?): AppResult<String> {
        val url = when (val r = uploads.upload(Bucket.Avatars, userId, uri)) {
            is AppResult.Failure -> return r
            is AppResult.Success -> uploads.publicUrl(Bucket.Avatars, r.value)
        }
        return runCatchingApp(::mapError) {
            supabase.from("profiles").update(buildJsonObject { put("avatar_url", url) }) { filter { eq("id", userId) } }
            oldUrl?.let { deleteFile(Bucket.Avatars, it) }
            url
        }
    }

    /** Uploads a picture of the worker's work and gives its address. Nobody sees it before [addPhoto]. */
    suspend fun uploadPhoto(userId: String, uri: Uri): AppResult<String> =
        uploads.upload(Bucket.Portfolio, userId, uri).map { uploads.publicUrl(Bucket.Portfolio, it) }

    /** Shows an uploaded picture after the others; gives them all. */
    suspend fun addPhoto(userId: String, url: String): AppResult<List<String>> = changePortfolio(userId) { it - url + url }

    /** Takes a picture away and deletes its file; gives those that are left. */
    suspend fun removePhoto(userId: String, url: String): AppResult<List<String>> =
        changePortfolio(userId) { it - url }.onSuccess { deleteFile(Bucket.Portfolio, url) }

    /** The list is kept as a whole on the server, so the [change] is made to the one that is there now. */
    private suspend fun changePortfolio(userId: String, change: (List<String>) -> List<String>): AppResult<List<String>> = runCatchingApp(::mapError) {
        val now = supabase.from("worker_profiles").select(Columns.list("portfolio_photos")) { filter { eq("id", userId) } }.decodeSingle<Portfolio>().photos
        change(now).also { next ->
            if (next != now) {
                val row = buildJsonObject { put("portfolio_photos", JsonArray(next.map(::JsonPrimitive))) }
                supabase.from("worker_profiles").update(row) { filter { eq("id", userId) } }
            }
        }
    }

    private fun deleteFile(bucket: Bucket, url: String) {
        StoragePaths.pathFromPublicUrl(url, bucket)?.let { uploads.removeLater(bucket, it) }
    }

    companion object {
        const val MAX_PORTFOLIO = 12
    }
}

// What the tables keep of a form, exactly as ProfileEdit.tsx writes it

private fun PersonalInput.row() = buildJsonObject {
    put("full_name", fullName)
    put("phone", phone)
    put("whatsapp", whatsapp)
    put("location_id", locationId)
}

private fun WorkerInput.row() = buildJsonObject {
    put("main_trade_id", mainTradeId)
    put("years_experience", yearsExperience)
    put("bio", bio)
    put("daily_rate", dailyRate)
    put("availability", availability.name.lowercase())
    put("certificates", JsonArray(certificates.map { it.row() }))
}

private fun Certificate.row() = buildJsonObject {
    put("title", title)
    issuer?.let { put("issuer", it) }
    put("year", year)
}

private fun EmployerInput.row() = buildJsonObject {
    put("employer_type", employerType.name.lowercase())
    put("company_name", companyName)
    put("description", description)
}
