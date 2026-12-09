package com.xirfadnet.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object LoginRoute
@Serializable data class SignupRoute(val employer: Boolean = false)
@Serializable data object ForgotPasswordRoute

/** [fragment] is the URL fragment of a password-recovery link (holds the recovery session). */
@Serializable data class ResetPasswordRoute(val fragment: String? = null)
@Serializable data object DashboardRoute
@Serializable data object AccountRoute
