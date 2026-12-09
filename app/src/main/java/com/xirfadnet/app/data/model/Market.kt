package com.xirfadnet.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class JobStatus {
    @SerialName("open") Open,
    @SerialName("filled") Filled,
    @SerialName("closed") Closed,
    @SerialName("completed") Completed,
}

@Serializable
enum class PayType {
    @SerialName("daily") Daily,
    @SerialName("fixed") Fixed,
}

@Serializable
enum class DurationUnit {
    @SerialName("days") Days,
    @SerialName("weeks") Weeks,
    @SerialName("months") Months,
}

@Serializable
enum class Availability {
    @SerialName("available") Available,
    @SerialName("busy") Busy,
}

@Serializable
enum class TenderStatus {
    @SerialName("open") Open,
    @SerialName("awarded") Awarded,
    @SerialName("closed") Closed,
}

@Serializable
enum class ReportReason {
    @SerialName("spam") Spam,
    @SerialName("fraud") Fraud,
    @SerialName("inappropriate") Inappropriate,
    @SerialName("fake_profile") FakeProfile,
    @SerialName("other") Other,
}

@Serializable
enum class ReportTarget {
    @SerialName("user") User,
    @SerialName("job") Job,
    @SerialName("tender") Tender,
}

@Serializable
data class EmployerSummary(
    @SerialName("employer_type") val employerType: EmployerType = EmployerType.Individual,
    @SerialName("company_name") val companyName: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
)

/** The employer embedded in a job (`employer:profiles!jobs_employer_id_fkey(...)`). */
@Serializable
data class JobEmployer(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("employer_profiles") val employerProfile: EmployerSummary? = null,
) {
    /** Company name for companies, the person's name otherwise (as JobCard on the website). */
    val displayName: String
        get() = employerProfile?.companyName?.takeIf { employerProfile.employerType == EmployerType.Company && it.isNotBlank() } ?: fullName
}

/** A job with its employer, as selected with [com.xirfadnet.app.data.market.Selects.JOB]. */
@Serializable
data class Job(
    val id: String,
    @SerialName("employer_id") val employerId: String,
    val title: String = "",
    @SerialName("trade_id") val tradeId: Int? = null,
    val description: String = "",
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("workers_needed") val workersNeeded: Int = 1,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("duration_value") val durationValue: Int? = null,
    @SerialName("duration_unit") val durationUnit: DurationUnit = DurationUnit.Days,
    @SerialName("pay_type") val payType: PayType = PayType.Daily,
    @SerialName("pay_amount") val payAmount: Long = 0,
    val status: JobStatus = JobStatus.Open,
    @SerialName("is_approved") val isApproved: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    val employer: JobEmployer? = null,
)

/** A row of the worker_directory view (active, non-suspended workers). */
@Serializable
data class WorkerSummary(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("main_trade_id") val mainTradeId: Int? = null,
    @SerialName("years_experience") val yearsExperience: Int = 0,
    val bio: String = "",
    @SerialName("daily_rate") val dailyRate: Long? = null,
    val availability: Availability = Availability.Available,
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("avg_rating") val avgRating: Double = 0.0,
    @SerialName("review_count") val reviewCount: Int = 0,
    @SerialName("trade_ids") val tradeIds: List<Int> = emptyList(),
)

@Serializable
data class Certificate(
    val title: String,
    val issuer: String? = null,
    val year: Int? = null,
)

/** Portfolio and certificates, read from worker_profiles (public columns). */
@Serializable
data class WorkerExtras(
    @SerialName("portfolio_photos") val portfolioPhotos: List<String> = emptyList(),
    val certificates: List<Certificate> = emptyList(),
)

/** Phone numbers; only signed-in users can read them (column grants), never shown signed out. */
@Serializable
data class ContactInfo(val phone: String? = null, val whatsapp: String? = null)

data class WorkerDetail(val summary: WorkerSummary, val extras: WorkerExtras)

@Serializable
data class ReviewAuthor(@SerialName("full_name") val fullName: String = "", @SerialName("avatar_url") val avatarUrl: String? = null)

@Serializable
data class ReviewJob(val title: String = "")

@Serializable
data class Review(
    val id: String,
    val rating: Int,
    val comment: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val employer: ReviewAuthor? = null,
    val job: ReviewJob? = null,
)

/** A tender with the columns anyone may read. */
@Serializable
data class Tender(
    val id: String,
    val title: String = "",
    val description: String = "",
    @SerialName("trade_id") val tradeId: Int? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("budget_min") val budgetMin: Long? = null,
    @SerialName("budget_max") val budgetMax: Long? = null,
    val deadline: String? = null,
    @SerialName("contact_name") val contactName: String = "",
    val status: TenderStatus = TenderStatus.Open,
    @SerialName("is_approved") val isApproved: Boolean = true,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

/** A page of results with the total count (`count: exact`). */
data class Page<T>(val rows: List<T>, val total: Long)
