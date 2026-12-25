package com.xirfadnet.app.data.profile

import android.net.Uri
import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.model.EmployerInput
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.PersonalInput
import com.xirfadnet.app.data.model.WorkerInput
import com.xirfadnet.app.data.model.WorkerProfile
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.StoragePaths
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class TradeLink(@SerialName("worker_id") val workerId: String, @SerialName("trade_id") val tradeId: Int)

@Serializable
private data class DocumentRow(@SerialName("user_id") val userId: String, val kind: String, @SerialName("file_path") val filePath: String)

@Serializable
data class WorkerProfileData(val profile: WorkerProfile, val secondaryTradeIds: List<Int>)

/** The signed-in user's own profile: reads and writes exactly what ProfileEdit.tsx does. */
@Singleton
class ProfileRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val uploads: UploadRepository,
    private val json: Json,
) {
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

    private suspend fun savePersonal(userId: String, p: PersonalInput) {
        supabase.from("profiles").update(
            buildJsonObject {
                put("full_name", p.fullName.trim())
                put("phone", p.phone.trim())
                put("whatsapp", p.whatsapp?.trim()?.ifEmpty { null }?.let(::JsonPrimitive) ?: JsonNull)
                put("location_id", p.locationId?.let(::JsonPrimitive) ?: JsonNull)
            },
        ) { filter { eq("id", userId) } }
    }

    /** Profile, worker profile, then secondary trades by delete-all + insert (main trade excluded), as on the website. */
    suspend fun saveWorker(userId: String, input: WorkerInput): AppResult<Unit> = runCatchingApp(::mapError) {
        savePersonal(userId, input.personal)
        supabase.from("worker_profiles").update(
            buildJsonObject {
                put("main_trade_id", input.mainTradeId)
                put("years_experience", input.yearsExperience)
                put("bio", input.bio.trim())
                put("daily_rate", input.dailyRate?.let(::JsonPrimitive) ?: JsonNull)
                put("availability", input.availability.name.lowercase())
                put(
                    "certificates",
                    buildJsonArray {
                        input.certificates.forEach { c ->
                            add(
                                buildJsonObject {
                                    put("title", c.title.trim())
                                    c.issuer?.trim()?.takeIf { it.isNotEmpty() }?.let { put("issuer", it) }
                                    put("year", c.year?.let(::JsonPrimitive) ?: JsonNull)
                                },
                            )
                        }
                    },
                )
            },
        ) { filter { eq("id", userId) } }
        val secondary = input.secondaryTradeIds.filter { it != input.mainTradeId }.distinct()
        supabase.from("worker_trades").delete { filter { eq("worker_id", userId) } }
        if (secondary.isNotEmpty()) supabase.from("worker_trades").insert(secondary.map { TradeLink(userId, it) })
    }

    suspend fun saveEmployer(userId: String, input: EmployerInput): AppResult<Unit> = runCatchingApp(::mapError) {
        savePersonal(userId, input.personal)
        supabase.from("employer_profiles").update(
            buildJsonObject {
                put("employer_type", if (input.employerType == EmployerType.Company) "company" else "individual")
                put("company_name", input.companyName?.trim()?.takeIf { input.employerType == EmployerType.Company }?.let(::JsonPrimitive) ?: JsonNull)
                put("description", input.description.trim())
            },
        ) { filter { eq("id", userId) } }
    }

    /** Uploads a new avatar, saves its URL, then deletes the previous file. Returns the new URL. */
    suspend fun changeAvatar(userId: String, uri: Uri, oldUrl: String?): AppResult<String> {
        val path = when (val r = uploads.upload(Bucket.Avatars, userId, uri)) {
            is AppResult.Failure -> return r
            is AppResult.Success -> r.value
        }
        val url = uploads.publicUrl(Bucket.Avatars, path)
        val saved = runCatchingApp(::mapError) {
            supabase.from("profiles").update(buildJsonObject { put("avatar_url", url) }) { filter { eq("id", userId) } }
        }
        if (saved is AppResult.Failure) return saved
        oldUrl?.let { StoragePaths.pathFromPublicUrl(it, Bucket.Avatars) }?.let { uploads.removeQuietly(Bucket.Avatars, it) }
        return AppResult.Success(url)
    }

    private suspend fun savePortfolio(userId: String, photos: List<String>) {
        supabase.from("worker_profiles").update(
            buildJsonObject { put("portfolio_photos", json.parseToJsonElement(json.encodeToString(photos))) },
        ) { filter { eq("id", userId) } }
    }

    /** Uploads up to the free slots (max [MAX_PORTFOLIO]) and appends their URLs. Returns the new list. */
    suspend fun addPortfolio(userId: String, current: List<String>, uris: List<Uri>): AppResult<List<String>> {
        val room = (MAX_PORTFOLIO - current.size).coerceAtLeast(0)
        val urls = mutableListOf<String>()
        for (uri in uris.take(room)) {
            when (val r = uploads.upload(Bucket.Portfolio, userId, uri)) {
                is AppResult.Failure -> return r
                is AppResult.Success -> urls += uploads.publicUrl(Bucket.Portfolio, r.value)
            }
        }
        val next = current + urls
        return runCatchingApp(::mapError) {
            savePortfolio(userId, next)
            next
        }
    }

    suspend fun removePortfolio(userId: String, current: List<String>, url: String): AppResult<List<String>> {
        val next = current - url
        return runCatchingApp(::mapError) {
            savePortfolio(userId, next)
            StoragePaths.pathFromPublicUrl(url, Bucket.Portfolio)?.let { uploads.removeQuietly(Bucket.Portfolio, it) }
            next
        }
    }

    /** Company registration document sent at sign-up (Signup.tsx): file, verification row, profile path. */
    suspend fun sendRegistrationDocument(userId: String, uri: Uri): AppResult<Unit> {
        val path = when (val r = uploads.upload(Bucket.Documents, userId, uri)) {
            is AppResult.Failure -> return r
            is AppResult.Success -> r.value
        }
        return runCatchingApp(::mapError) {
            supabase.from("verification_documents").insert(DocumentRow(userId, "company_registration", path))
            supabase.from("employer_profiles").update(buildJsonObject { put("registration_doc_path", path) }) { filter { eq("id", userId) } }
        }
    }

    companion object {
        const val MAX_PORTFOLIO = 12
        const val MAX_CERTIFICATES = 20
    }
}
