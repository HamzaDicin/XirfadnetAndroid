package com.xirfadnet.app.ui.profile

import com.xirfadnet.app.R
import com.xirfadnet.app.core.validation.Validators
import com.xirfadnet.app.data.model.Availability
import com.xirfadnet.app.data.model.Certificate
import com.xirfadnet.app.data.model.EmployerInput
import com.xirfadnet.app.data.model.EmployerProfile
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.PersonalInput
import com.xirfadnet.app.data.model.Profile
import com.xirfadnet.app.data.model.WorkerInput
import com.xirfadnet.app.data.model.WorkerProfileData
import kotlinx.serialization.Serializable

/** Limits of ProfileEdit.tsx (zod schemas) and the SQL checks. */
object ProfileRules {
    const val YEARS_MAX = 60L
    const val RATE_MAX = 1_000_000L
    const val BIO_MAX = 1000
    const val DESCRIPTION_MAX = 1000
    const val CERT_TITLE_MIN = 2
    const val CERT_TITLE_MAX = 120
    const val CERT_ISSUER_MAX = 120
    const val CERT_YEAR_MIN = 1950L
    const val CERT_YEAR_MAX = 2100L
    const val CERTIFICATES_MAX = 20
}

@Serializable
data class CertificateDraft(val title: String = "", val issuer: String = "", val year: String = "")

/** Everything the profile form edits, as text fields hold it. Compared with the loaded copy to enable "Save". */
@Serializable
data class ProfileForm(
    val fullName: String = "",
    val phone: String = "",
    val whatsapp: String = "",
    val locationId: Int? = null,
    // worker
    val mainTradeId: Int? = null,
    val secondary: List<Int> = emptyList(),
    val years: String = "",
    val dailyRate: String = "",
    val availability: Availability = Availability.Available,
    val bio: String = "",
    val certificates: List<CertificateDraft> = emptyList(),
    // employer
    val employerType: EmployerType = EmployerType.Individual,
    val companyName: String = "",
    val description: String = "",
) {
    companion object {
        fun ofWorker(p: Profile, w: WorkerProfileData) = base(p).copy(
            mainTradeId = w.profile.mainTradeId,
            secondary = w.secondaryTradeIds.sorted(),
            years = w.profile.yearsExperience.toString(),
            dailyRate = w.profile.dailyRate?.toString().orEmpty(),
            availability = w.profile.availability,
            bio = w.profile.bio,
            certificates = w.profile.certificates.map { CertificateDraft(it.title, it.issuer.orEmpty(), it.year?.toString().orEmpty()) },
        )

        fun ofEmployer(p: Profile, e: EmployerProfile) = base(p).copy(
            employerType = e.employerType,
            companyName = e.companyName.orEmpty(),
            description = e.description,
        )

        private fun base(p: Profile) = ProfileForm(
            fullName = p.fullName,
            phone = p.phone.orEmpty(),
            whatsapp = p.whatsapp.orEmpty(),
            locationId = p.locationId,
        )
    }

    /** What was changed in this form since [before], on top of the profile as it is [now]. */
    fun rebased(before: ProfileForm, now: ProfileForm): ProfileForm {
        fun <V> of(field: (ProfileForm) -> V): V = field(if (field(this) == field(before)) now else this)
        return ProfileForm(
            fullName = of { it.fullName }, phone = of { it.phone }, whatsapp = of { it.whatsapp }, locationId = of { it.locationId },
            mainTradeId = of { it.mainTradeId }, secondary = of { it.secondary }, years = of { it.years }, dailyRate = of { it.dailyRate },
            availability = of { it.availability }, bio = of { it.bio }, certificates = of { it.certificates },
            employerType = of { it.employerType }, companyName = of { it.companyName }, description = of { it.description },
        )
    }

    /** Chooses another trade, or takes it away again. */
    fun toggled(trade: Int) = copy(secondary = (if (trade in secondary) secondary - trade else secondary + trade).sorted())

    /** Field key → message resource. Certificate keys are "cert.<index>.title" and "cert.<index>.year". */
    fun validateWorker(): Map<String, Int> = buildMap {
        personalErrors(this)
        if (mainTradeId == null) put("mainTrade", R.string.validation_required)
        Validators.optionalInt(years, 0, ProfileRules.YEARS_MAX)?.let { put("years", it) }
        Validators.optionalInt(dailyRate, 0, ProfileRules.RATE_MAX)?.let { put("dailyRate", it) }
        Validators.text(bio, 0, ProfileRules.BIO_MAX)?.let { put("bio", it) }
        certificates.forEachIndexed { i, c ->
            Validators.text(c.title, ProfileRules.CERT_TITLE_MIN, ProfileRules.CERT_TITLE_MAX)?.let { put("cert.$i.title", it) }
            Validators.text(c.issuer, 0, ProfileRules.CERT_ISSUER_MAX)?.let { put("cert.$i.issuer", it) }
            Validators.optionalInt(c.year, ProfileRules.CERT_YEAR_MIN, ProfileRules.CERT_YEAR_MAX)?.let { put("cert.$i.year", it) }
        }
    }

    fun validateEmployer(): Map<String, Int> = buildMap {
        personalErrors(this)
        if (employerType == EmployerType.Company) {
            Validators.name(companyName, max = Validators.COMPANY_MAX)?.let { put("companyName", it) }
        }
        Validators.text(description, 0, ProfileRules.DESCRIPTION_MAX)?.let { put("description", it) }
    }

    private fun personalErrors(into: MutableMap<String, Int>) {
        Validators.name(fullName)?.let { into["fullName"] = it }
        Validators.phone(phone)?.let { into["phone"] = it }
        Validators.optionalPhone(whatsapp)?.let { into["whatsapp"] = it }
    }

    fun personal() = PersonalInput(fullName.trim(), phone.trim(), whatsapp.trim().ifEmpty { null }, locationId)

    fun toWorkerInput() = WorkerInput(
        personal = personal(),
        mainTradeId = mainTradeId,
        secondaryTradeIds = secondary.filter { it != mainTradeId },
        yearsExperience = years.trim().toIntOrNull() ?: 0,
        bio = bio.trim(),
        dailyRate = dailyRate.trim().toLongOrNull(),
        availability = availability,
        certificates = certificates.map { Certificate(it.title.trim(), it.issuer.trim().ifEmpty { null }, it.year.trim().toIntOrNull()) },
    )

    fun toEmployerInput() = EmployerInput(
        personal = personal(),
        employerType = employerType,
        companyName = companyName.trim().takeIf { employerType == EmployerType.Company },
        description = description.trim(),
    )
}
