package com.xirfadnet.app.data.admin

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.auth.PhoneAccountApi
import com.xirfadnet.app.data.market.Selects
import com.xirfadnet.app.data.model.AdminDocument
import com.xirfadnet.app.data.model.AdminJobEdit
import com.xirfadnet.app.data.model.AdminReport
import com.xirfadnet.app.data.model.AdminReview
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.AdminTender
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.AdminUserEdit
import com.xirfadnet.app.data.model.ContactMessage
import com.xirfadnet.app.data.model.DocStatus
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobStatus
import com.xirfadnet.app.data.model.NamedEdit
import com.xirfadnet.app.data.model.NamedRow
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.model.Page
import com.xirfadnet.app.data.model.ReportStatus
import com.xirfadnet.app.data.model.ReviewTab
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.data.model.TenderTab
import com.xirfadnet.app.data.supabase.toAppError
import com.xirfadnet.app.data.tenders.TENDER_AUTH_COLS
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.PostgrestRequestBuilder
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

private fun mapError(e: Throwable) = e.toAppError()

const val ADMIN_PAGE = 20
private const val STATS_DAYS = 182
private const val LIST_LIMIT = 200L
private const val INBOX_LIMIT = 300L
private const val EXPORT_LIMIT = 100_000L
private const val SIGNED_URL_SECONDS = 120
private const val LOW_RATING = 2

data class JobFilter(val search: String = "", val status: JobStatus? = null, val approved: Boolean? = null)

/**
 * Every admin query of the website's admin pages. Row-level security lets these through only
 * for is_admin() users; the app never grants or changes admin rights.
 */
@Suppress("TooManyFunctions")
@Singleton
class AdminRepository @Inject constructor(private val supabase: SupabaseClient, private val phoneAccount: PhoneAccountApi) {
    suspend fun stats(): AppResult<AdminStats> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("admin_stats", buildJsonObject { put("p_days", STATS_DAYS) }).decodeAs<AdminStats>()
    }

    suspend fun pendingTenders(): AppResult<Int> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("pending_tender_count").decodeAs<Int>()
    }

    // --- users ---

    suspend fun users(search: String, role: Role?, offset: Int, limit: Int = ADMIN_PAGE): AppResult<List<AdminUser>> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("admin_list_users", usersArgs(search, role, offset, limit)).decodeList<AdminUser>()
    }

    suspend fun allUsers(search: String, role: Role?): AppResult<List<AdminUser>> = users(search, role, 0, EXPORT_LIMIT.toInt())

    suspend fun setSuspended(userId: String, suspended: Boolean): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("profiles").update(buildJsonObject { put("is_suspended", suspended) }) { filter { eq("id", userId) } }
        Unit
    }

    /** EditUserDialog.save: the profile, then the Verified flag of the role's own table when it changed. */
    suspend fun saveUser(user: AdminUser, edit: AdminUserEdit): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("profiles").update(
            buildJsonObject {
                put("full_name", edit.fullName.trim())
                put("phone", edit.phone.trim().ifEmpty { null })
                put("whatsapp", edit.whatsapp.trim().ifEmpty { null })
                put("location_id", edit.locationId)
                put("role", edit.role.name.lowercase())
                put("is_suspended", edit.isSuspended)
            },
        ) { filter { eq("id", user.id) } }
        if (edit.isVerified != user.isVerified && edit.role != Role.Admin) {
            val table = if (edit.role == Role.Employer) "employer_profiles" else "worker_profiles"
            supabase.from(table).update(buildJsonObject { put("is_verified", edit.isVerified) }) { filter { eq("id", user.id) } }
        }
        Unit
    }

    suspend fun deleteUser(userId: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.postgrest.rpc("admin_delete_user", buildJsonObject { put("p_user", userId) })
        Unit
    }

    suspend fun setPassword(userId: String, password: String): AppResult<Unit> = runCatchingApp(::mapError) {
        phoneAccount.adminSetPassword(token(), userId, password)
    }

    suspend fun createWorker(fullName: String, phone: String, password: String, lang: String): AppResult<Unit> = runCatchingApp(::mapError) {
        phoneAccount.adminCreate(token(), phone, password, fullName, lang)
    }

    private fun token(): String = requireNotNull(supabase.auth.currentAccessTokenOrNull()) { "forbidden" }

    // --- verification ---

    /** Pending documents oldest first (a queue), the others newest first. */
    suspend fun documents(status: DocStatus): AppResult<List<AdminDocument>> = runCatchingApp(::mapError) {
        supabase.from("verification_documents")
            .select(Columns.raw("*, user:profiles!verification_documents_user_id_fkey(id, full_name, role, avatar_url)")) {
                filter { eq("status", status.name.lowercase()) }
                order("created_at", if (status == DocStatus.Pending) Order.ASCENDING else Order.DESCENDING)
                limit(LIST_LIMIT)
            }.decodeList<AdminDocument>()
    }

    suspend fun signedUrl(path: String): AppResult<String> = runCatchingApp(::mapError) {
        supabase.storage.from("documents").createSignedUrl(path, SIGNED_URL_SECONDS.seconds)
    }

    /** The file itself, for the in-app preview (images and PDFs). */
    suspend fun download(path: String): AppResult<ByteArray> = runCatchingApp(::mapError) {
        supabase.storage.from("documents").downloadAuthenticated(path)
    }

    suspend fun decide(docId: String, approve: Boolean, reason: String?): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("verification_documents").update(
            buildJsonObject {
                put("status", if (approve) "approved" else "rejected")
                put("rejection_reason", if (approve) null else reason)
            },
        ) { filter { eq("id", docId) } }
        Unit
    }

    // --- jobs ---

    suspend fun jobs(filter: JobFilter, offset: Int): AppResult<Page<Job>> = runCatchingApp(::mapError) {
        val r = supabase.from("jobs").select(Columns.raw(Selects.JOB)) {
            count(Count.EXACT)
            jobFilter(filter)
            range(offset.toLong(), (offset + ADMIN_PAGE - 1).toLong())
        }
        Page(r.decodeList<Job>(), r.countOrNull() ?: 0)
    }

    suspend fun allJobs(filter: JobFilter): AppResult<List<Job>> = runCatchingApp(::mapError) {
        supabase.from("jobs").select(Columns.raw(Selects.JOB)) {
            jobFilter(filter)
            limit(EXPORT_LIMIT)
        }.decodeList<Job>()
    }

    private fun PostgrestRequestBuilder.jobFilter(f: JobFilter) {
        filter {
            if (f.search.isNotBlank()) ilike("title", "%${f.search.trim()}%")
            f.status?.let { eq("status", it.name.lowercase()) }
            f.approved?.let { eq("is_approved", it) }
        }
        order("created_at", Order.DESCENDING)
    }

    suspend fun updateJob(id: String, patch: JsonObject): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("jobs").update(patch) { filter { eq("id", id) } }
        Unit
    }

    suspend fun saveJob(id: String, e: AdminJobEdit): AppResult<Unit> = updateJob(id, jobPatch(e))

    suspend fun deleteJob(id: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("jobs").delete { filter { eq("id", id) } }
        Unit
    }

    // --- tenders ---

    suspend fun tenders(tab: TenderTab, offset: Int): AppResult<Page<AdminTender>> = runCatchingApp(::mapError) {
        val r = supabase.from("tenders").select(Columns.raw("$TENDER_AUTH_COLS, tender_bids(count)")) {
            count(Count.EXACT)
            tenderFilter(tab)
            range(offset.toLong(), (offset + ADMIN_PAGE - 1).toLong())
        }
        Page(r.decodeList<AdminTender>(), r.countOrNull() ?: 0)
    }

    suspend fun allTenders(tab: TenderTab): AppResult<List<AdminTender>> = runCatchingApp(::mapError) {
        supabase.from("tenders").select(Columns.raw("$TENDER_AUTH_COLS, tender_bids(count)")) {
            tenderFilter(tab)
            limit(EXPORT_LIMIT)
        }.decodeList<AdminTender>()
    }

    private fun PostgrestRequestBuilder.tenderFilter(tab: TenderTab) {
        filter {
            when (tab) {
                TenderTab.Pending -> eq("is_approved", false)
                TenderTab.Approved -> eq("is_approved", true)
                TenderTab.All -> Unit
            }
        }
        order("created_at", Order.DESCENDING)
    }

    suspend fun updateTender(id: String, patch: JsonObject): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("tenders").update(patch) { filter { eq("id", id) } }
        Unit
    }

    suspend fun deleteTender(id: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("tenders").delete { filter { eq("id", id) } }
        Unit
    }

    // --- reports ---

    suspend fun reports(status: ReportStatus): AppResult<List<AdminReport>> = runCatchingApp(::mapError) {
        supabase.from("reports").select(Columns.raw(REPORT_SELECT)) {
            filter { eq("status", status.name.lowercase()) }
            order("created_at", Order.DESCENDING)
            limit(LIST_LIMIT)
        }.decodeList<AdminReport>()
    }

    /** The note typed now, or the one already saved (Reports.tsx setStatus). */
    suspend fun setReportStatus(report: AdminReport, status: ReportStatus, note: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("reports").update(
            buildJsonObject {
                put("status", status.name.lowercase())
                put("admin_note", note.trim().ifEmpty { report.adminNote })
            },
        ) { filter { eq("id", report.id) } }
        Unit
    }

    // --- reviews ---

    suspend fun reviews(tab: ReviewTab): AppResult<List<AdminReview>> = runCatchingApp(::mapError) {
        supabase.from("reviews").select(Columns.raw(REVIEW_SELECT)) {
            filter {
                when (tab) {
                    ReviewTab.Hidden -> eq("is_hidden", true)
                    ReviewTab.Low -> lte("rating", LOW_RATING)
                    ReviewTab.All -> Unit
                }
            }
            order("created_at", Order.DESCENDING)
            limit(LIST_LIMIT)
        }.decodeList<AdminReview>()
    }

    suspend fun setReviewHidden(id: String, hidden: Boolean): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("reviews").update(buildJsonObject { put("is_hidden", hidden) }) { filter { eq("id", id) } }
        Unit
    }

    suspend fun deleteReview(id: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("reviews").delete { filter { eq("id", id) } }
        Unit
    }

    // --- trades / locations ---

    /** Active and inactive rows, in the website's order. */
    suspend fun named(table: NamedTable): AppResult<List<NamedRow>> = runCatchingApp(::mapError) {
        supabase.from(table.table).select {
            order("sort_order", Order.ASCENDING)
            order("id", Order.ASCENDING)
        }.decodeList<NamedRow>()
    }

    suspend fun saveNamed(table: NamedTable, edit: NamedEdit): AppResult<Unit> = runCatchingApp(::mapError) {
        val row = namedRow(table, edit)
        if (edit.id != null) {
            supabase.from(table.table).update(row) { filter { eq("id", edit.id) } }
        } else {
            supabase.from(table.table).insert(row)
        }
        Unit
    }

    suspend fun setNamedActive(table: NamedTable, id: Int, active: Boolean): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from(table.table).update(buildJsonObject { put("is_active", active) }) { filter { eq("id", id) } }
        Unit
    }

    // --- inbox and settings ---

    suspend fun inbox(): AppResult<List<ContactMessage>> = runCatchingApp(::mapError) {
        supabase.from("contact_messages").select {
            order("created_at", Order.DESCENDING)
            limit(INBOX_LIMIT)
        }.decodeList<ContactMessage>()
    }

    suspend fun setMessageRead(id: String, read: Boolean): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("contact_messages").update(buildJsonObject { put("is_read", read) }) { filter { eq("id", id) } }
        Unit
    }

    suspend fun deleteMessage(id: String): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("contact_messages").delete { filter { eq("id", id) } }
        Unit
    }

    suspend fun settings(): AppResult<SiteSettings> = runCatchingApp(::mapError) {
        supabase.from("site_settings").select { filter { eq("id", 1) } }.decodeSingle<SiteSettings>()
    }

    /** Every setting the app shows; announcement_so is left as it is. */
    suspend fun saveSettings(s: SiteSettings): AppResult<Unit> = runCatchingApp(::mapError) {
        supabase.from("site_settings").update(settingsPatch(s)) { filter { eq("id", 1) } }
        Unit
    }

    companion object {
        const val REPORT_SELECT = "*, reporter:profiles!reports_reporter_id_fkey(full_name), " +
            "target_user:profiles!reports_target_user_id_fkey(id, full_name, role, is_suspended), " +
            "target_job:jobs(id, title, status), target_tender:tenders(id, title, status)"
        const val REVIEW_SELECT = "*, worker:profiles!reviews_worker_id_fkey(id, full_name), " +
            "employer:profiles!reviews_employer_id_fkey(full_name), job:jobs(title)"

        fun usersArgs(search: String, role: Role?, offset: Int, limit: Int) = buildJsonObject {
            put("p_search", search.trim())
            put("p_role", role?.name?.lowercase())
            put("p_limit", limit)
            put("p_offset", offset)
        }

        /** Hides a reported job or tender: closed and no longer approved. */
        val HIDE = buildJsonObject {
            put("status", "closed")
            put("is_approved", false)
        }

        fun jobPatch(e: AdminJobEdit) = buildJsonObject {
            put("title", e.title.trim())
            put("description", e.description.trim())
            put("trade_id", e.tradeId)
            put("location_id", e.locationId)
            put("pay_amount", (e.payAmount.trim().toLongOrNull() ?: 0).coerceAtLeast(0))
            put("workers_needed", (e.workersNeeded.trim().toIntOrNull() ?: 1).coerceAtLeast(1))
            put("status", e.status.name.lowercase())
        }

        /** slug as NamedManager.tsx: lower-case English name without accents or symbols, spaces → "-". */
        fun slug(nameEn: String): String =
            Normalizer.normalize(nameEn.trim().lowercase(), Normalizer.Form.NFD)
                .replace(Regex("[^\\w\\s-]"), "")
                .replace(Regex("\\s+"), "-")

        /**
         * The row to write. A new row copies the French name into name_so (NOT NULL); an edit
         * leaves name_so and the slug untouched.
         */
        fun namedRow(table: NamedTable, e: NamedEdit) = buildJsonObject {
            put("name_fr", e.nameFr.trim())
            put("name_en", e.nameEn.trim())
            put("name_ar", e.nameAr.trim())
            put("is_active", e.isActive)
            put("sort_order", e.sortOrder.trim().toIntOrNull() ?: 0)
            if (e.id == null) {
                put("name_so", e.nameFr.trim())
                put("slug", slug(e.nameEn))
            }
            if (table == NamedTable.Trades) put("icon", e.icon.ifBlank { "hammer" }) else put("region", e.region.ifBlank { "djibouti_ville" })
        }

        fun settingsPatch(s: SiteSettings) = buildJsonObject {
            put("contact_email", s.contactEmail.trim())
            put("contact_phone", s.contactPhone.trim())
            put("contact_whatsapp", s.contactWhatsapp.trim())
            put("address", s.address.trim())
            put("announcement_enabled", s.announcementEnabled)
            put("announcement_fr", s.announcementFr)
            put("announcement_en", s.announcementEn)
            put("announcement_ar", s.announcementAr)
            put("require_job_approval", s.requireJobApproval)
            put("require_tender_approval", s.requireTenderApproval)
        }
    }
}
