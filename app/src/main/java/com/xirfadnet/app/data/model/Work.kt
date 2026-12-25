package com.xirfadnet.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class ApplicationStatus {
    @SerialName("sent") Sent,
    @SerialName("viewed") Viewed,
    @SerialName("accepted") Accepted,
    @SerialName("rejected") Rejected,
}

/** public.applications. */
@Serializable
data class Application(
    val id: String,
    @SerialName("job_id") val jobId: String,
    @SerialName("worker_id") val workerId: String,
    val message: String = "",
    val status: ApplicationStatus = ApplicationStatus.Sent,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

/** An application of the signed-in worker with its job (null when the job was deleted). */
@Serializable
data class MyApplication(
    val id: String,
    val status: ApplicationStatus = ApplicationStatus.Sent,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val job: Job? = null,
)

@Serializable
data class StatusOnly(val status: ApplicationStatus = ApplicationStatus.Sent)

/** A job of the signed-in employer with the statuses of its applications (`*, applications(status)`). */
@Serializable
data class MyJob(
    val id: String,
    val title: String = "",
    @SerialName("trade_id") val tradeId: Int? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("pay_type") val payType: PayType = PayType.Daily,
    @SerialName("pay_amount") val payAmount: Long = 0,
    val status: JobStatus = JobStatus.Open,
    @SerialName("is_approved") val isApproved: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    val applications: List<StatusOnly> = emptyList(),
) {
    val newApplicants: Int get() = applications.count { it.status == ApplicationStatus.Sent }
}

/** One applicant: the application, the worker's directory row and phone numbers (employer only; never saved on the phone). */
@Serializable
data class Applicant(val application: Application, val worker: WorkerSummary?, @Transient val contact: ContactInfo? = null)

/** What the job form writes (JobForm.tsx `row`). */
data class JobInput(
    val title: String,
    val tradeId: Int,
    val description: String,
    val locationId: Int,
    val workersNeeded: Int,
    val startDate: String?,
    val durationValue: Int?,
    val durationUnit: DurationUnit,
    val payType: PayType,
    val payAmount: Long,
    val status: JobStatus,
)

@Serializable
enum class DocKind {
    @SerialName("id") Id,
    @SerialName("certificate") Certificate,
    @SerialName("company_registration") CompanyRegistration,
}

@Serializable
enum class DocStatus {
    @SerialName("pending") Pending,
    @SerialName("approved") Approved,
    @SerialName("rejected") Rejected,
}

/** public.verification_documents (own rows). */
@Serializable
data class VerificationDocument(
    val id: String,
    val kind: DocKind = DocKind.Id,
    @SerialName("file_path") val filePath: String = "",
    val note: String? = null,
    val status: DocStatus = DocStatus.Pending,
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)
