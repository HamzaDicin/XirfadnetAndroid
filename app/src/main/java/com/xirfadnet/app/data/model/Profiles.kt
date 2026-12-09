package com.xirfadnet.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Role {
    @SerialName("worker") Worker,
    @SerialName("employer") Employer,
    @SerialName("admin") Admin,
}

@Serializable
enum class EmployerType {
    @SerialName("individual") Individual,
    @SerialName("company") Company,
}

/** A row of public.profiles as its owner can read it (phone and WhatsApp included). */
@Serializable
data class Profile(
    val id: String,
    val role: Role,
    @SerialName("full_name") val fullName: String = "",
    val phone: String? = null,
    val whatsapp: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("location_id") val locationId: Int? = null,
    @SerialName("preferred_language") val preferredLanguage: String = "fr",
    @SerialName("is_suspended") val isSuspended: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)
