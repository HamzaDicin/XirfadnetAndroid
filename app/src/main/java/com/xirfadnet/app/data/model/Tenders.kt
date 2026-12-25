package com.xirfadnet.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A tender as TenderDetail.tsx loads it. The contact fields are only selected for signed-in
 * users (TENDER_AUTH_COLS): visitors never receive the poster's phone, WhatsApp or e-mail.
 */
@Serializable
data class TenderDetail(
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
    @SerialName("contact_whatsapp") val contactWhatsapp: String? = null,
    @SerialName("contact_email") val contactEmail: String? = null,
    val status: TenderStatus = TenderStatus.Open,
    @SerialName("is_approved") val isApproved: Boolean = true,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("created_at") val createdAt: String = "",
) {
    /** WhatsApp number, falling back to the phone (as the website). */
    val whatsappNumber: String? get() = contactWhatsapp?.takeIf { it.isNotBlank() } ?: contactPhone?.takeIf { it.isNotBlank() }

    /** As visitors see it. */
    fun withoutContact(): TenderDetail = copy(contactPhone = null, contactWhatsapp = null, contactEmail = null)
}

/** What a list already knows of a tender; the lists never have contact details. */
fun Tender.toDetail() = TenderDetail(
    id, title, description, tradeId, locationId, budgetMin, budgetMax, deadline, contactName,
    status = status, isApproved = isApproved, createdBy = createdBy, createdAt = createdAt,
)

/** The signed-in user's own quote (tender_bids row). */
@Serializable
data class TenderBid(
    val id: String,
    @SerialName("tender_id") val tenderId: String,
    @SerialName("bidder_id") val bidderId: String,
    val amount: Long = 0,
    @SerialName("duration_days") val durationDays: Int? = null,
    val message: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

/** A quote as the tender's poster sees it, with the bidder's contact details (get_tender_by_token). */
@Serializable
data class ManagedBid(
    val id: String,
    val amount: Long = 0,
    @SerialName("duration_days") val durationDays: Int? = null,
    val message: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("bidder_id") val bidderId: String,
    @SerialName("full_name") val fullName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    val role: Role = Role.Worker,
    @SerialName("company_name") val companyName: String? = null,
    @SerialName("main_trade_id") val mainTradeId: Int? = null,
    @SerialName("avg_rating") val avgRating: Double? = null,
    @SerialName("review_count") val reviewCount: Int? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
) {
    val displayName: String get() = companyName?.takeIf { it.isNotBlank() } ?: fullName
    val whatsappNumber: String? get() = whatsapp?.takeIf { it.isNotBlank() } ?: phone?.takeIf { it.isNotBlank() }
}

/** Result of get_tender_by_token: the tender and every quote. */
@Serializable
data class ManagedTender(val tender: TenderDetail, val bids: List<ManagedBid> = emptyList())

/** Row of my_tenders(): tenders posted while signed in. */
@Serializable
data class MyTender(
    val id: String,
    val title: String = "",
    val status: TenderStatus = TenderStatus.Open,
    @SerialName("is_approved") val isApproved: Boolean = true,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("manage_token") val manageToken: String,
    @SerialName("bid_count") val bidCount: Int = 0,
)

@Serializable
data class BidTender(val id: String, val title: String = "", val status: TenderStatus = TenderStatus.Open)

/** One of the signed-in user's quotes; [tender] is null once the tender was deleted. */
@Serializable
data class MyBid(val id: String, val amount: Long = 0, @SerialName("created_at") val createdAt: String = "", val tender: BidTender? = null)

/** What create_tender returns. */
@Serializable
data class CreatedTender(val id: String, @SerialName("manage_token") val manageToken: String, @SerialName("is_approved") val isApproved: Boolean)

/** A management link remembered on this device (lib/tenderLinks.ts SavedTender). */
@Serializable
data class SavedTender(val id: String, val token: String, val title: String, @SerialName("created_at") val createdAt: String)

/** Arguments of create_tender, already validated and trimmed. */
data class TenderInput(
    val title: String,
    val description: String,
    val tradeId: Int?,
    val locationId: Int,
    val budgetMin: Long?,
    val budgetMax: Long?,
    val deadline: String?,
    val contactName: String,
    val contactPhone: String,
    val contactWhatsapp: String?,
    val contactEmail: String?,
)

/** A quote to send or update. */
data class BidInput(val amount: Long, val durationDays: Int?, val message: String)
