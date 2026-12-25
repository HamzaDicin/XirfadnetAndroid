package com.xirfadnet.app.data.model

import androidx.annotation.Keep
import com.xirfadnet.app.core.i18n.Named
import com.xirfadnet.app.core.phone.PhoneAccount
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WeekStat(
    val week: String,
    val workers: Long = 0,
    val employers: Long = 0,
    val jobs: Long = 0,
    val applications: Long = 0,
)

@Serializable
data class TradeStat(@SerialName("trade_id") val tradeId: Int? = null, val count: Long = 0)

@Serializable
data class LocationStat(@SerialName("location_id") val locationId: Int? = null, val count: Long = 0)

/** admin_stats(p_days) (admin/types.ts AdminStats). */
@Serializable
data class AdminStats(
    val workers: Long = 0,
    val employers: Long = 0,
    val admins: Long = 0,
    val jobs: Long = 0,
    @SerialName("open_jobs") val openJobs: Long = 0,
    val applications: Long = 0,
    @SerialName("new_signups_7d") val newSignups7d: Long = 0,
    @SerialName("new_signups_30d") val newSignups30d: Long = 0,
    @SerialName("pending_verifications") val pendingVerifications: Long = 0,
    @SerialName("open_reports") val openReports: Long = 0,
    @SerialName("unread_contact") val unreadContact: Long = 0,
    @SerialName("pending_jobs") val pendingJobs: Long = 0,
    @SerialName("signups_by_week") val signupsByWeek: List<WeekStat> = emptyList(),
    @SerialName("workers_by_trade") val workersByTrade: List<TradeStat> = emptyList(),
    @SerialName("jobs_by_trade") val jobsByTrade: List<TradeStat> = emptyList(),
    @SerialName("users_by_location") val usersByLocation: List<LocationStat> = emptyList(),
    @SerialName("jobs_by_location") val jobsByLocation: List<LocationStat> = emptyList(),
)

/** One bar pair of the "by trade" / "by location" charts. */
data class PairStat(val id: Int?, val first: Long, val second: Long)

/** Overview.tsx: pairs the two series by id, drops empty rows, keeps the first 10. */
fun pairStats(first: List<Pair<Int?, Long>>, second: List<Pair<Int?, Long>>, max: Int = 10): List<PairStat> =
    first.map { (id, n) -> PairStat(id, n, second.firstOrNull { it.first == id }?.second ?: 0) }
        .filter { it.first + it.second > 0 }
        .take(max)

/** A row of admin_list_users(). */
@Serializable
data class AdminUser(
    val id: String,
    val email: String = "",
    @SerialName("full_name") val fullName: String = "",
    val role: Role = Role.Worker,
    val phone: String? = null,
    val whatsapp: String? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("last_sign_in_at") val lastSignInAt: String? = null,
    @SerialName("total_count") val totalCount: Long = 0,
) {
    /** loginOf(): the phone number for phone accounts, never the internal address. */
    val login: String get() = PhoneAccount.phoneOfAccount(email) ?: email
}

/** What the admin may change on a user (EditUserDialog). */
@Serializable
data class AdminUserEdit(
    val fullName: String,
    val phone: String,
    val whatsapp: String,
    val locationId: Int?,
    val role: Role,
    val isSuspended: Boolean,
    val isVerified: Boolean,
) {
    companion object {
        fun of(user: AdminUser) = AdminUserEdit(
            user.fullName, user.phone.orEmpty(), user.whatsapp.orEmpty(), user.locationId, user.role, user.isSuspended, user.isVerified,
        )
    }
}

/** The user as they are once [edit] is saved. */
fun AdminUser.with(edit: AdminUserEdit) = copy(
    fullName = edit.fullName.trim(), phone = edit.phone.trim().ifEmpty { null }, whatsapp = edit.whatsapp.trim().ifEmpty { null },
    locationId = edit.locationId, role = edit.role, isSuspended = edit.isSuspended, isVerified = edit.isVerified,
)

@Serializable
data class DocUser(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val role: Role = Role.Worker,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

/** verification_documents with the uploader. */
@Serializable
data class AdminDocument(
    val id: String,
    val kind: DocKind = DocKind.Id,
    @SerialName("file_path") val filePath: String = "",
    val note: String? = null,
    val status: DocStatus = DocStatus.Pending,
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    val user: DocUser? = null,
) {
    val isPdf: Boolean get() = filePath.lowercase().endsWith(".pdf")
}

@Serializable
data class BidCount(val count: Int = 0)

/** A tender as the admin list selects it (contact columns and the quote count). */
@Serializable
data class AdminTender(
    val id: String,
    val title: String = "",
    val description: String = "",
    @SerialName("trade_id") val tradeId: Int? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("budget_min") val budgetMin: Long? = null,
    @SerialName("budget_max") val budgetMax: Long? = null,
    val deadline: String? = null,
    @SerialName("contact_name") val contactName: String = "",
    @SerialName("contact_phone") val contactPhone: String? = null,
    @SerialName("contact_email") val contactEmail: String? = null,
    val status: TenderStatus = TenderStatus.Open,
    @SerialName("is_approved") val isApproved: Boolean = true,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("tender_bids") val bids: List<BidCount> = emptyList(),
) {
    val bidCount: Int get() = bids.firstOrNull()?.count ?: 0
}

@Serializable
enum class ReportStatus {
    @SerialName("open") Open,
    @SerialName("resolved") Resolved,
    @SerialName("dismissed") Dismissed,
}

@Serializable
data class ReportUser(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    val role: Role = Role.Worker,
    @SerialName("is_suspended") val isSuspended: Boolean = false,
)

@Serializable
data class ReportItem(val id: String, val title: String = "", val status: String = "")

@Serializable
data class ReporterName(@SerialName("full_name") val fullName: String = "")

@Serializable
data class AdminReport(
    val id: String,
    @SerialName("target_type") val targetType: ReportTarget = ReportTarget.User,
    val reason: ReportReason = ReportReason.Other,
    val details: String? = null,
    val status: ReportStatus = ReportStatus.Open,
    @SerialName("admin_note") val adminNote: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    val reporter: ReporterName? = null,
    @SerialName("target_user") val targetUser: ReportUser? = null,
    @SerialName("target_job") val targetJob: ReportItem? = null,
    @SerialName("target_tender") val targetTender: ReportItem? = null,
)

@Serializable
data class ReviewWorker(val id: String, @SerialName("full_name") val fullName: String = "")

@Serializable
data class AdminReview(
    val id: String,
    val rating: Int = 0,
    val comment: String? = null,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    val worker: ReviewWorker? = null,
    val employer: ReporterName? = null,
    val job: ReviewJob? = null,
)

@Serializable
enum class ReviewTab { All, Low, Hidden }

@Serializable
enum class TenderTab { Pending, Approved, All }

@Serializable
data class ContactMessage(
    val id: String,
    val name: String = "",
    val email: String = "",
    val phone: String? = null,
    val message: String = "",
    @SerialName("is_read") val isRead: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)

/** A trades / locations row with every name, active or not (NamedManager.tsx). */
@Serializable
data class NamedRow(
    val id: Int,
    val slug: String = "",
    @SerialName("name_fr") override val nameFr: String = "",
    @SerialName("name_en") override val nameEn: String = "",
    @SerialName("name_ar") override val nameAr: String = "",
    @SerialName("name_so") val nameSo: String = "",
    val icon: String? = null,
    val region: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
) : Named

/** Route argument of the trades / locations page; kept so its serializer survives minification. */
@Keep
@Serializable
enum class NamedTable(val table: String) { Trades("trades"), Locations("locations") }

/** The editor's fields; Somali is never edited in the app (see README). */
@Serializable
data class NamedEdit(
    val id: Int? = null,
    val nameFr: String = "",
    val nameEn: String = "",
    val nameAr: String = "",
    val icon: String = "hammer",
    val region: String = "djibouti_ville",
    val sortOrder: String = "0",
    val isActive: Boolean = true,
) {
    companion object {
        fun of(r: NamedRow) = NamedEdit(
            r.id,
            r.nameFr,
            r.nameEn,
            r.nameAr,
            r.icon ?: "hammer",
            r.region ?: "djibouti_ville",
            r.sortOrder.toString(),
            r.isActive,
        )
    }
}

/** Admin edit of a job (EditJobDialog). */
@Serializable
data class AdminJobEdit(
    val title: String,
    val description: String,
    val tradeId: Int?,
    val locationId: Int?,
    val payAmount: String,
    val workersNeeded: String,
    val status: JobStatus,
) {
    companion object {
        fun of(job: Job) = AdminJobEdit(
            job.title, job.description, job.tradeId, job.locationId, job.payAmount.toString(), job.workersNeeded.toString(), job.status,
        )
    }
}
