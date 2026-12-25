package com.xirfadnet.app.data.work

import android.net.Uri
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.market.Selects
import com.xirfadnet.app.data.model.Application
import com.xirfadnet.app.data.model.ApplicationStatus
import com.xirfadnet.app.data.model.Applicant
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.ContactInfo
import com.xirfadnet.app.data.model.DocKind
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobInput
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.MyApplication
import com.xirfadnet.app.data.model.MyJob
import com.xirfadnet.app.data.model.VerificationDocument
import com.xirfadnet.app.data.model.WorkerSummary
import com.xirfadnet.app.data.storage.Bucket
import com.xirfadnet.app.data.storage.UploadRepository
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

private fun mapError(e: Throwable) = e.toAppError()

/** Embedded job of "my applications" (MyApplications.tsx), with the employer's name and company. */
private const val MY_APPLICATIONS_SELECT =
    "id, status, created_at, updated_at, job:jobs(*, employer:profiles!jobs_employer_id_fkey(id, full_name, employer_profiles(employer_type, company_name)))"

@Serializable
private data class ApplicationRow(
    @SerialName("job_id") val jobId: String,
    @SerialName("worker_id") val workerId: String,
    val message: String,
)

@Serializable
private data class ReviewRow(
    @SerialName("job_id") val jobId: String,
    @SerialName("worker_id") val workerId: String,
    @SerialName("employer_id") val employerId: String,
    val rating: Int,
    val comment: String,
)

@Serializable
private data class ReviewRating(@SerialName("worker_id") val workerId: String, val rating: Int)

@Serializable
private data class Saved(val id: String, @SerialName("is_approved") val isApproved: Boolean = true)

@Serializable
private data class FavouriteId(@SerialName("worker_id") val workerId: String)

@Serializable
private data class PhoneRow(val id: String, val phone: String? = null, val whatsapp: String? = null)

@Serializable
private data class DocumentInsert(
    @SerialName("user_id") val userId: String,
    val kind: DocKind,
    @SerialName("file_path") val filePath: String,
    val note: String,
)

/** Result of saving a job: its id and whether it is already public (server decides from require_job_approval). */
data class SavedJob(val id: String, val isApproved: Boolean)

/** A worker's applications (JobDetail.tsx, MyApplications.tsx, Dashboard.tsx). */
@Singleton
class ApplicationsRepository @Inject constructor(private val supabase: SupabaseClient) {
    suspend fun forJob(jobId: String, workerId: String): AppResult<Application?> = runCatchingApp(::mapError) {
        supabase.from("applications").select {
            filter {
                eq("job_id", jobId)
                eq("worker_id", workerId)
            }
        }.decodeSingleOrNull<Application>()
    }

    /** The server forces status "sent", refuses jobs that are not open (job_not_open), and answers with the new application. */
    suspend fun apply(jobId: String, workerId: String, message: String): AppResult<Application> = runCatchingApp(::mapError) {
        supabase.from("applications").insert(ApplicationRow(jobId, workerId, message.trim())) { select() }.decodeSingle<Application>()
    }

    suspend fun withdraw(applicationId: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("applications").delete { filter { eq("id", applicationId) } }
    }

    /** Newest first, as MyApplications.tsx. */
    suspend fun mine(workerId: String): AppResult<List<MyApplication>> = runCatchingApp(::mapError) {
        supabase.from("applications").select(Columns.raw(MY_APPLICATIONS_SELECT)) {
            filter { eq("worker_id", workerId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<MyApplication>()
    }
}

/** An employer's jobs, applicants and reviews (MyJobs.tsx, JobForm.tsx, Applicants.tsx). */
@Singleton
class EmployerJobsRepository @Inject constructor(private val supabase: SupabaseClient) {
    suspend fun mine(employerId: String): AppResult<List<MyJob>> = runCatchingApp(::mapError) {
        supabase.from("jobs").select(Columns.raw("*, applications(status)")) {
            filter { eq("employer_id", employerId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<MyJob>()
    }

    /** Only the owner's job: another employer's id gives null, like the website. */
    suspend fun own(jobId: String, employerId: String): AppResult<Job?> = runCatchingApp(::mapError) {
        supabase.from("jobs").select {
            filter {
                eq("id", jobId)
                eq("employer_id", employerId)
            }
        }.decodeSingleOrNull<Job>()
    }

    suspend fun save(jobId: String?, employerId: String, input: JobInput): AppResult<SavedJob> = runCatchingApp(::mapError) {
        val row = buildJsonObject {
            put("title", input.title)
            put("trade_id", input.tradeId)
            put("description", input.description)
            put("location_id", input.locationId)
            put("workers_needed", input.workersNeeded)
            put("start_date", input.startDate?.let(::JsonPrimitive) ?: JsonNull)
            put("duration_value", input.durationValue?.let(::JsonPrimitive) ?: JsonNull)
            put("duration_unit", input.durationUnit.serialName())
            put("pay_type", input.payType.serialName())
            put("pay_amount", input.payAmount)
            put("status", input.status.serialName())
            if (jobId == null) put("employer_id", employerId)
        }
        val saved = if (jobId == null) {
            supabase.from("jobs").insert(row) { select(Columns.list("id", "is_approved")) }.decodeSingle<Saved>()
        } else {
            supabase.from("jobs").update(row) {
                select(Columns.list("id", "is_approved"))
                filter { eq("id", jobId) }
            }.decodeSingle<Saved>()
        }
        SavedJob(saved.id, saved.isApproved)
    }

    suspend fun setStatus(jobId: String, status: JobStatus): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("jobs").update(buildJsonObject { put("status", status.serialName()) }) { filter { eq("id", jobId) } }
    }

    suspend fun delete(jobId: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("jobs").delete { filter { eq("id", jobId) } }
    }

    /** Applications newest first, joined with the worker directory and the workers' phone numbers. */
    suspend fun applicants(jobId: String): AppResult<List<Applicant>> = runCatchingApp(::mapError) {
        val list = supabase.from("applications").select {
            filter { eq("job_id", jobId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<Application>()
        val ids = list.map { it.workerId }.distinct()
        if (ids.isEmpty()) return@runCatchingApp emptyList()
        coroutineScope {
            val workers = async { supabase.from("worker_directory").select { filter { isIn("id", ids) } }.decodeList<WorkerSummary>() }
            val phones = async {
                supabase.from("profiles").select(Columns.list("id", "phone", "whatsapp")) { filter { isIn("id", ids) } }.decodeList<PhoneRow>()
            }
            val wm = workers.await().associateBy { it.id }
            val pm = phones.await().associateBy { it.id }
            list.map { a -> Applicant(a, wm[a.workerId], pm[a.workerId]?.let { ContactInfo(it.phone, it.whatsapp) }) }
        }
    }

    /** Opening the list marks new applications as viewed; the worker is notified by the database. */
    suspend fun markViewed(applicationIds: List<String>): AppResult<Unit> = runCatchingApp(::mapError) {
        if (applicationIds.isEmpty()) return@runCatchingApp
        supabase.from("applications").update(buildJsonObject { put("status", ApplicationStatus.Viewed.serialName()) }) {
            filter { isIn("id", applicationIds) }
        }
    }

    suspend fun setApplicationStatus(applicationId: String, status: ApplicationStatus): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("applications").update(buildJsonObject { put("status", status.serialName()) }) { filter { eq("id", applicationId) } }
    }

    /** worker id → rating already given for this job. */
    suspend fun ratings(jobId: String): AppResult<Map<String, Int>> = runCatchingApp(::mapError) {
        supabase.from("reviews").select(Columns.list("worker_id", "rating")) { filter { eq("job_id", jobId) } }
            .decodeList<ReviewRating>().associate { it.workerId to it.rating }
    }

    /** Allowed once per (job, worker), for an accepted worker of a completed job (review_not_allowed otherwise). */
    suspend fun review(jobId: String, workerId: String, employerId: String, rating: Int, comment: String): AppResult<Unit> =
        runCatchingApp(::mapError) {
            supabase.from("reviews").insert(ReviewRow(jobId, workerId, employerId, rating, comment.trim()))
        }

    suspend fun favouritesCount(employerId: String): AppResult<Long> = runCatchingApp(::mapError) {
        supabase.from("favourites").select(Columns.list("worker_id")) {
            count(Count.EXACT)
            filter { eq("employer_id", employerId) }
            limit(1)
        }.countOrNull() ?: 0
    }

    /** Saved workers, newest saved first (Favourites.tsx). */
    suspend fun favourites(employerId: String): AppResult<List<WorkerSummary>> = runCatchingApp(::mapError) {
        val ids = supabase.from("favourites").select(Columns.list("worker_id")) {
            filter { eq("employer_id", employerId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<FavouriteId>().map { it.workerId }
        if (ids.isEmpty()) return@runCatchingApp emptyList()
        val byId = supabase.from("worker_directory").select { filter { isIn("id", ids) } }.decodeList<WorkerSummary>().associateBy { it.id }
        ids.mapNotNull { byId[it] }
    }
}

/** Worker dashboard calls (Dashboard.tsx). */
@Singleton
class DashboardRepository @Inject constructor(private val supabase: SupabaseClient) {
    suspend fun suggestedJobs(tradeId: Int): AppResult<List<Job>> = runCatchingApp(::mapError) {
        supabase.from("jobs").select(Columns.raw(Selects.JOB)) {
            filter {
                eq("status", "open")
                eq("is_approved", true)
                eq("trade_id", tradeId)
            }
            order("created_at", Order.DESCENDING)
            limit(SUGGESTED_LIMIT)
        }.decodeList<Job>()
    }

    /** Latest applications with their job title, ordered by last change. */
    suspend fun recentApplications(workerId: String): AppResult<List<MyApplication>> = runCatchingApp(::mapError) {
        supabase.from("applications").select(Columns.raw("id, status, created_at, updated_at, job:jobs(id, employer_id, title)")) {
            filter { eq("worker_id", workerId) }
            order("updated_at", Order.DESCENDING)
        }.decodeList<MyApplication>()
    }

    suspend fun setAvailability(workerId: String, availability: Availability): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("worker_profiles").update(buildJsonObject { put("availability", availability.serialName()) }) {
            filter { eq("id", workerId) }
        }
    }

    suspend fun unreadMessages(): AppResult<Long> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("unread_message_count").decodeAs<Long>()
    }

    private companion object {
        const val SUGGESTED_LIMIT = 4L
    }
}

/** Verification documents (Verification.tsx). */
@Singleton
class VerificationRepository @Inject constructor(
    private val supabase: SupabaseClient,
    private val uploads: UploadRepository,
) {
    suspend fun mine(userId: String): AppResult<List<VerificationDocument>> = runCatchingApp(::mapError) {
        supabase.from("verification_documents").select {
            filter { eq("user_id", userId) }
            order("created_at", Order.DESCENDING)
        }.decodeList<VerificationDocument>()
    }

    suspend fun submit(userId: String, kind: DocKind, uri: Uri, note: String): AppResult<Unit> {
        val path = when (val r = uploads.upload(Bucket.Documents, userId, uri)) {
            is AppResult.Failure -> return r
            is AppResult.Success -> r.value
        }
        return runCatchingApp(::mapError) {
            supabase.from("verification_documents").insert(DocumentInsert(userId, kind, path, note.trim()))
            if (kind == DocKind.CompanyRegistration) {
                supabase.from("employer_profiles").update(buildJsonObject { put("registration_doc_path", path) }) { filter { eq("id", userId) } }
            }
        }
    }

    /** Pending documents only (RLS): the row, then the file. */
    suspend fun delete(doc: VerificationDocument): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("verification_documents").delete { filter { eq("id", doc.id) } }
        uploads.removeQuietly(Bucket.Documents, doc.filePath)
    }
}

/** The value PostgREST stores for an enum (its @SerialName). */
internal inline fun <reified T : Enum<T>> T.serialName(): String =
    kotlinx.serialization.serializer<T>().descriptor.getElementName(ordinal)
