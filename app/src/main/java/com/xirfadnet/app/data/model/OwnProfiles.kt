package com.xirfadnet.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** public.worker_profiles as its owner reads it. */
@Serializable
data class WorkerProfile(
    val id: String,
    @SerialName("main_trade_id") val mainTradeId: Int? = null,
    @SerialName("years_experience") val yearsExperience: Int = 0,
    val bio: String = "",
    @SerialName("daily_rate") val dailyRate: Long? = null,
    val availability: Availability = Availability.Available,
    @SerialName("portfolio_photos") val portfolioPhotos: List<String> = emptyList(),
    val certificates: List<Certificate> = emptyList(),
    @SerialName("is_verified") val isVerified: Boolean = false,
    @SerialName("avg_rating") val avgRating: Double = 0.0,
    @SerialName("review_count") val reviewCount: Int = 0,
)

/** public.employer_profiles as its owner reads it. */
@Serializable
data class EmployerProfile(
    val id: String,
    @SerialName("employer_type") val employerType: EmployerType = EmployerType.Individual,
    @SerialName("company_name") val companyName: String? = null,
    val description: String = "",
    @SerialName("registration_doc_path") val registrationDocPath: String? = null,
    @SerialName("is_verified") val isVerified: Boolean = false,
)

/** Fields of profiles that both roles edit on the profile screen. */
data class PersonalInput(val fullName: String, val phone: String, val whatsapp: String?, val locationId: Int?)

data class WorkerInput(
    val personal: PersonalInput,
    val mainTradeId: Int,
    val secondaryTradeIds: List<Int>,
    val yearsExperience: Int,
    val bio: String,
    val dailyRate: Long?,
    val availability: Availability,
    val certificates: List<Certificate>,
)

data class EmployerInput(
    val personal: PersonalInput,
    val employerType: EmployerType,
    val companyName: String?,
    val description: String,
)
