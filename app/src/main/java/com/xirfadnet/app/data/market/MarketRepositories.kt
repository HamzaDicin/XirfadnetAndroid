package com.xirfadnet.app.data.market

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.model.ContactInfo
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.model.PayType
import com.xirfadnet.app.data.model.PublicStats
import com.xirfadnet.app.data.model.Review
import com.xirfadnet.app.data.model.Tender
import com.xirfadnet.app.data.model.TenderStatus
import com.xirfadnet.app.data.model.TradeCount
import com.xirfadnet.app.data.model.WorkerExtras
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import javax.inject.Inject
import javax.inject.Singleton

/** Column lists shared with the website (src/lib/supabase.ts). */
object Selects {
    const val JOB = "*, employer:profiles!jobs_employer_id_fkey(id, full_name, avatar_url, employer_profiles(employer_type, company_name, is_verified))"

    /** Tender columns readable by anonymous visitors (selecting `*` fails for them). */
    const val TENDER_PUBLIC = "id, title, description, trade_id, location_id, budget_min, budget_max, deadline, contact_name, " +
        "status, is_approved, created_by, created_at, updated_at"
    const val REVIEW = "id, rating, comment, created_at, is_hidden, employer:profiles!reviews_employer_id_fkey(id, full_name, avatar_url), job:jobs(title)"
}

const val PUBLIC_PAGE_SIZE = 12
private const val HOME_LIMIT = 6L
private const val HOME_TENDERS = 3L
private const val REVIEWS_LIMIT = 50L

/** The website strips these characters before building the PostgREST `or` filter. */
fun sanitizeSearch(q: String): String = q.replace(Regex("[%,()]"), " ").trim()

@Serializable
data class JobFilter(val q: String = "", val tradeId: Int? = null, val locationId: Int? = null, val pay: PayType? = null) {
    val isActive: Boolean get() = q.isNotBlank() || tradeId != null || locationId != null || pay != null
}

enum class WorkerSort { Rating, Experience, RateLow, Newest }

@Serializable
data class WorkerFilter(
    val tradeId: Int? = null,
    val locationId: Int? = null,
    val minYears: Int? = null,
    val minRating: Double? = null,
    val availableOnly: Boolean = false,
    val verifiedOnly: Boolean = false,
    val sort: WorkerSort = WorkerSort.Rating,
) {
    /** Sort is not a filter: the web's "clear filters" keeps showing only for real filters. */
    val isActive: Boolean
        get() = tradeId != null || locationId != null || minYears != null || minRating != null || availableOnly || verifiedOnly
}

/** [status] null means every status (the web's "all"). */
@Serializable
data class TenderFilter(val tradeId: Int? = null, val locationId: Int? = null, val status: TenderStatus? = TenderStatus.Open) {
    val isActive: Boolean get() = tradeId != null || locationId != null || status != TenderStatus.Open
}

private fun mapError(e: Throwable) = e.toAppError()

@Singleton
class JobsRepository @Inject constructor(private val supabase: SupabaseClient, private val seen: Seen = Seen()) {
    /** Open, approved jobs, newest first (Jobs.tsx). */
    suspend fun page(filter: JobFilter, offset: Int, limit: Int): AppResult<Page<Job>> = runCatchingApp(::mapError) {
        val search = sanitizeSearch(filter.q)
        val result = supabase.from("jobs").select(Columns.raw(Selects.JOB)) {
            count(Count.EXACT)
            filter {
                eq("status", "open")
                eq("is_approved", true)
                if (search.isNotEmpty()) {
                    or {
                        ilike("title", "%$search%")
                        ilike("description", "%$search%")
                    }
                }
                filter.tradeId?.let { eq("trade_id", it) }
                filter.locationId?.let { eq("location_id", it) }
                filter.pay?.let { eq("pay_type", if (it == PayType.Daily) "daily" else "fixed") }
            }
            order("created_at", Order.DESCENDING)
            range(offset.toLong(), (offset + limit - 1).toLong())
        }
        Page(result.decodeList<Job>().also(seen.jobs::add), result.countOrNull() ?: 0)
    }

    suspend fun latest(): AppResult<List<Job>> = runCatchingApp(::mapError) {
        supabase.from("jobs").select(Columns.raw(Selects.JOB)) {
            filter {
                eq("status", "open")
                eq("is_approved", true)
            }
            order("created_at", Order.DESCENDING)
            limit(HOME_LIMIT)
        }.decodeList<Job>().also(seen.jobs::add)
    }

    /** One job; null when it does not exist or RLS hides it (e.g. not approved and not the owner). */
    suspend fun job(id: String): AppResult<Job?> = runCatchingApp(::mapError) {
        supabase.from("jobs").select(Columns.raw(Selects.JOB)) { filter { eq("id", id) } }.decodeSingleOrNull<Job>()
    }
}

@Serializable
private data class FavouriteRow(@SerialName("employer_id") val employerId: String, @SerialName("worker_id") val workerId: String)

@Singleton
class WorkersRepository @Inject constructor(private val supabase: SupabaseClient, private val seen: Seen = Seen()) {
    suspend fun page(filter: WorkerFilter, offset: Int, limit: Int): AppResult<Page<WorkerSummary>> = runCatchingApp(::mapError) {
        val result = supabase.from("worker_directory").select(Columns.ALL) {
            count(Count.EXACT)
            filter {
                filter.tradeId?.let { contains("trade_ids", listOf(it)) }
                filter.locationId?.let { eq("location_id", it) }
                filter.minYears?.let { gte("years_experience", it) }
                filter.minRating?.let { gte("avg_rating", it) }
                if (filter.availableOnly) eq("availability", "available")
                if (filter.verifiedOnly) eq("is_verified", true)
            }
            when (filter.sort) {
                WorkerSort.Rating -> {
                    order("avg_rating", Order.DESCENDING)
                    order("review_count", Order.DESCENDING)
                }
                WorkerSort.Experience -> order("years_experience", Order.DESCENDING)
                WorkerSort.RateLow -> order("daily_rate", Order.ASCENDING, nullsFirst = false)
                WorkerSort.Newest -> order("created_at", Order.DESCENDING)
            }
            order("id", Order.ASCENDING)
            range(offset.toLong(), (offset + limit - 1).toLong())
        }
        Page(result.decodeList<WorkerSummary>().also(seen.workers::add), result.countOrNull() ?: 0)
    }

    /** Verified first, then best rated (Home.tsx "featured"). */
    suspend fun featured(): AppResult<List<WorkerSummary>> = runCatchingApp(::mapError) {
        supabase.from("worker_directory").select(Columns.ALL) {
            order("is_verified", Order.DESCENDING)
            order("avg_rating", Order.DESCENDING)
            order("review_count", Order.DESCENDING)
            limit(HOME_LIMIT)
        }.decodeList<WorkerSummary>().also(seen.workers::add)
    }

    /** One worker as in the directory; null when there is none or the account is not active. */
    suspend fun worker(id: String): AppResult<WorkerSummary?> = runCatchingApp(::mapError) {
        supabase.from("worker_directory").select(Columns.ALL) { filter { eq("id", id) } }.decodeSingleOrNull<WorkerSummary>()
    }

    /** Pictures of the worker's jobs and certificates. */
    suspend fun extras(id: String): AppResult<WorkerExtras> = runCatchingApp(::mapError) {
        supabase.from("worker_profiles").select(Columns.list("portfolio_photos", "certificates")) { filter { eq("id", id) } }
            .decodeSingleOrNull<WorkerExtras>() ?: WorkerExtras()
    }

    /** Phone and WhatsApp. Call only for signed-in users: anonymous visitors have no grant on these columns. */
    suspend fun contact(id: String): AppResult<ContactInfo?> = runCatchingApp(::mapError) {
        supabase.from("profiles").select(Columns.list("phone", "whatsapp")) { filter { eq("id", id) } }.decodeSingleOrNull<ContactInfo>()
    }

    suspend fun reviews(workerId: String): AppResult<List<Review>> = runCatchingApp(::mapError) {
        supabase.from("reviews").select(Columns.raw(Selects.REVIEW)) {
            filter {
                eq("worker_id", workerId)
                eq("is_hidden", false)
            }
            order("created_at", Order.DESCENDING)
            limit(REVIEWS_LIMIT)
        }.decodeList<Review>()
    }

    suspend fun isFavourite(employerId: String, workerId: String): AppResult<Boolean> = runCatchingApp(::mapError) {
        supabase.from("favourites").select(Columns.list("worker_id")) {
            filter {
                eq("employer_id", employerId)
                eq("worker_id", workerId)
            }
        }.decodeList<Map<String, String>>().isNotEmpty()
    }

    suspend fun setFavourite(employerId: String, workerId: String, favourite: Boolean): AppResult<Unit> = runCatchingApp(::mapError) {
        if (favourite) {
            supabase.from("favourites").insert(FavouriteRow(employerId, workerId))
        } else {
            supabase.from("favourites").delete {
                filter {
                    eq("employer_id", employerId)
                    eq("worker_id", workerId)
                }
            }
        }
    }
}

@Singleton
class TendersRepository @Inject constructor(private val supabase: SupabaseClient, private val seen: Seen = Seen()) {
    suspend fun page(filter: TenderFilter, offset: Int, limit: Int): AppResult<Page<Tender>> = runCatchingApp(::mapError) {
        val result = supabase.from("tenders").select(Columns.raw(Selects.TENDER_PUBLIC)) {
            count(Count.EXACT)
            filter {
                eq("is_approved", true)
                filter.status?.let { eq("status", it.name.lowercase()) }
                filter.tradeId?.let { eq("trade_id", it) }
                filter.locationId?.let { eq("location_id", it) }
            }
            order("created_at", Order.DESCENDING)
            range(offset.toLong(), (offset + limit - 1).toLong())
        }
        Page(result.decodeList<Tender>().also(seen.tenders::add), result.countOrNull() ?: 0)
    }

    suspend fun latestOpen(): AppResult<List<Tender>> = runCatchingApp(::mapError) {
        supabase.from("tenders").select(Columns.raw(Selects.TENDER_PUBLIC)) {
            filter {
                eq("is_approved", true)
                eq("status", "open")
            }
            order("created_at", Order.DESCENDING)
            limit(HOME_TENDERS)
        }.decodeList<Tender>().also(seen.tenders::add)
    }
}

@Singleton
class StatsRepository @Inject constructor(private val supabase: SupabaseClient) {
    suspend fun publicStats(): AppResult<PublicStats> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("public_stats").decodeAs<PublicStats>()
    }

    suspend fun tradeCounts(): AppResult<List<TradeCount>> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("trade_job_counts").decodeList<TradeCount>()
    }
}
