package com.xirfadnet.app.data.support

import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.runCatchingApp
import com.xirfadnet.app.data.model.ReportReason
import com.xirfadnet.app.data.model.ReportTarget
import com.xirfadnet.app.data.supabase.toAppError
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class ContactRow(
    val name: String,
    val email: String,
    val phone: String? = null,
    val message: String,
)

@Serializable
private data class ReportRow(
    @SerialName("reporter_id") val reporterId: String,
    @SerialName("target_type") val targetType: ReportTarget,
    @SerialName("target_user_id") val targetUserId: String? = null,
    @SerialName("target_job_id") val targetJobId: String? = null,
    @SerialName("target_tender_id") val targetTenderId: String? = null,
    val reason: ReportReason,
    val details: String,
)

/** Contact form and abuse reports: plain inserts, the server applies its rate limits and RLS. */
@Singleton
class SupportRepository @Inject constructor(private val supabase: SupabaseClient) {
    suspend fun sendContact(name: String, email: String, phone: String?, message: String): AppResult<Unit> =
        runCatchingApp({ it.toAppError() }) {
            supabase.from("contact_messages").insert(ContactRow(name.trim(), email.trim(), phone?.trim()?.ifEmpty { null }, message.trim()))
        }

    suspend fun report(reporterId: String, target: ReportTarget, targetId: String, reason: ReportReason, details: String): AppResult<Unit> =
        runCatchingApp({ it.toAppError() }) {
            supabase.from("reports").insert(
                ReportRow(
                    reporterId = reporterId,
                    targetType = target,
                    targetUserId = targetId.takeIf { target == ReportTarget.User },
                    targetJobId = targetId.takeIf { target == ReportTarget.Job },
                    targetTenderId = targetId.takeIf { target == ReportTarget.Tender },
                    reason = reason,
                    details = details.trim(),
                ),
            )
        }
}
