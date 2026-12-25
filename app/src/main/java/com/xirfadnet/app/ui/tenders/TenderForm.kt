package com.xirfadnet.app.ui.tenders

import com.xirfadnet.app.R
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.model.BidInput
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.TenderBid
import com.xirfadnet.app.data.model.TenderInput
import kotlinx.serialization.Serializable

/** Limits of TenderNew.tsx and TenderDetail.tsx (zod) and the SQL checks. */
object TenderRules {
    const val TITLE_MIN = 5
    const val TITLE_MAX = 140
    const val DESCRIPTION_MIN = 20
    const val DESCRIPTION_MAX = 4000
    const val NAME_MIN = 2
    const val NAME_MAX = 120
    const val BUDGET_MAX = 1_000_000_000L
    const val QUOTE_MAX = Int.MAX_VALUE.toLong()
    const val QUOTE_DAYS_MAX = 3650L
    const val QUOTE_MESSAGE_MAX = 2000
}

/** The tender form as text fields hold it. */
@Serializable
data class TenderForm(
    val title: String = "",
    val description: String = "",
    val tradeId: Int? = null,
    val locationId: Int? = null,
    val budgetMin: String = "",
    val budgetMax: String = "",
    /** ISO date or empty. */
    val deadline: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val contactWhatsapp: String = "",
    val contactEmail: String = "",
) {
    fun validate(): Map<String, Int> = buildMap {
        Validators.text(title, TenderRules.TITLE_MIN, TenderRules.TITLE_MAX)?.let { put("title", it) }
        Validators.text(description, TenderRules.DESCRIPTION_MIN, TenderRules.DESCRIPTION_MAX)?.let { put("description", it) }
        if (locationId == null) put("location", R.string.validation_required)
        Validators.optionalInt(budgetMin, 0, TenderRules.BUDGET_MAX)?.let { put("budgetMin", it) }
        (Validators.optionalInt(budgetMax, 0, TenderRules.BUDGET_MAX) ?: budgetOrderError())?.let { put("budgetMax", it) }
        Validators.text(contactName, TenderRules.NAME_MIN, TenderRules.NAME_MAX)?.let { put("name", it) }
        Validators.phone(contactPhone)?.let { put("phone", it) }
        Validators.optionalPhone(contactWhatsapp)?.let { put("whatsapp", it) }
        if (contactEmail.isNotBlank()) Validators.email(contactEmail)?.let { put("email", it) }
    }

    /** validation.budgetOrder: the minimum must not exceed the maximum. */
    private fun budgetOrderError(): Int? {
        val min = budgetMin.trim().toLongOrNull() ?: return null
        val max = budgetMax.trim().toLongOrNull() ?: return null
        return if (min > max) R.string.validation_budgetOrder else null
    }

    /** With what the profile says [now] wherever the user has not typed over what it said [before]. */
    fun filledIn(before: TenderForm, now: TenderForm): TenderForm = copy(
        locationId = if (locationId == before.locationId) now.locationId else locationId,
        contactName = if (contactName == before.contactName) now.contactName else contactName,
        contactPhone = if (contactPhone == before.contactPhone) now.contactPhone else contactPhone,
        contactWhatsapp = if (contactWhatsapp == before.contactWhatsapp) now.contactWhatsapp else contactWhatsapp,
        contactEmail = if (contactEmail == before.contactEmail) now.contactEmail else contactEmail,
    )

    /** Call only when [validate] is empty. */
    fun toInput() = TenderInput(
        title = title.trim(),
        description = description.trim(),
        tradeId = tradeId,
        locationId = requireNotNull(locationId),
        budgetMin = budgetMin.trim().toLongOrNull(),
        budgetMax = budgetMax.trim().toLongOrNull(),
        deadline = deadline.ifBlank { null },
        contactName = contactName.trim(),
        contactPhone = contactPhone.trim(),
        contactWhatsapp = contactWhatsapp.trim().ifEmpty { null },
        contactEmail = contactEmail.trim().ifEmpty { null },
    )

    companion object {
        /**
         * Pre-filled from the signed-in profile, as TenderNew.tsx. Phone accounts have no real
         * e-mail: their internal login address is never shown.
         */
        fun of(user: AuthState.SignedIn): TenderForm {
            val p = user.profile
            return TenderForm(
                locationId = p?.locationId,
                contactName = p?.fullName.orEmpty(),
                contactPhone = p?.phone.orEmpty(),
                contactWhatsapp = p?.whatsapp.orEmpty(),
                contactEmail = if (user.isPhoneAccount) "" else user.login,
            )
        }
    }
}

/** A quote as text fields hold it. */
@Serializable
data class QuoteForm(val amount: String = "", val days: String = "", val message: String = "") {
    fun validate(): Map<String, Int> = buildMap {
        Validators.requiredInt(amount, 0, TenderRules.QUOTE_MAX)
            ?.let { put("amount", if (it == R.string.validation_tooBig) it else R.string.tenders_amountRequired) }
        Validators.optionalInt(days, Long.MIN_VALUE, TenderRules.QUOTE_DAYS_MAX)?.let { put("days", it) }
    }

    /** Null when [validate] is not empty. */
    fun toInput(): BidInput? {
        if (validate().isNotEmpty()) return null
        return BidInput(amount.trim().toLong(), days.trim().toLongOrNull()?.coerceAtLeast(1)?.toInt(), message.trim())
    }

    companion object {
        fun of(bid: TenderBid) = QuoteForm(bid.amount.toString(), bid.durationDays?.toString().orEmpty(), bid.message)
    }
}

/** canBid of TenderDetail.tsx: not suspended, and a worker or a company. */
fun canBid(role: Role?, suspended: Boolean, employerType: EmployerType?): Boolean =
    !suspended && (role == Role.Worker || (role == Role.Employer && employerType == EmployerType.Company))
