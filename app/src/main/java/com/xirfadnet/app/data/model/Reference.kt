package com.xirfadnet.app.data.model

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Named
import com.xirfadnet.app.core.i18n.pickLocalized
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A row of public.trades. The Somali name is never read or written by the app. */
@Serializable
data class Trade(
    val id: Int,
    val slug: String = "",
    @SerialName("name_fr") override val nameFr: String = "",
    @SerialName("name_en") override val nameEn: String = "",
    @SerialName("name_ar") override val nameAr: String = "",
    val icon: String = "",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
) : Named

/** A row of public.locations. */
@Serializable
data class Location(
    val id: Int,
    val slug: String = "",
    @SerialName("name_fr") override val nameFr: String = "",
    @SerialName("name_en") override val nameEn: String = "",
    @SerialName("name_ar") override val nameAr: String = "",
    val region: String = "",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("sort_order") val sortOrder: Int = 0,
) : Named

/** The single row of public.site_settings (id = 1). */
@Serializable
data class SiteSettings(
    @SerialName("contact_email") val contactEmail: String = "",
    @SerialName("contact_phone") val contactPhone: String = "",
    @SerialName("contact_whatsapp") val contactWhatsapp: String = "",
    val address: String = "",
    @SerialName("announcement_enabled") val announcementEnabled: Boolean = false,
    @SerialName("announcement_fr") val announcementFr: String = "",
    @SerialName("announcement_en") val announcementEn: String = "",
    @SerialName("announcement_ar") val announcementAr: String = "",
    @SerialName("require_job_approval") val requireJobApproval: Boolean = false,
    @SerialName("require_tender_approval") val requireTenderApproval: Boolean = false,
) {
    /** The announcement in [lang] (French when that one is empty), or "" when switched off. */
    fun announcement(lang: AppLanguage): String =
        if (announcementEnabled) pickLocalized(lang, announcementFr, announcementEn, announcementAr) else ""
}

/** Result of the public_stats() RPC. */
@Serializable
data class PublicStats(
    val workers: Long = 0,
    val employers: Long = 0,
    @SerialName("open_jobs") val openJobs: Long = 0,
    @SerialName("completed_jobs") val completedJobs: Long = 0,
    @SerialName("verified_workers") val verifiedWorkers: Long = 0,
)

/** A row of the trade_job_counts() RPC. */
@Serializable
data class TradeCount(
    @SerialName("trade_id") val tradeId: Int,
    @SerialName("open_jobs") val openJobs: Long = 0,
    val workers: Long = 0,
)
