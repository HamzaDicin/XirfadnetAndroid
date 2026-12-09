package com.xirfadnet.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
/** [next] is a path of the website to open after logging in (Login.tsx `?next=`), e.g. "/jobs/<id>". */
@Serializable data class LoginRoute(val next: String? = null)
@Serializable data class SignupRoute(val employer: Boolean = false)
@Serializable data object ForgotPasswordRoute

/** [fragment] is the URL fragment of a password-recovery link (holds the recovery session). */
@Serializable data class ResetPasswordRoute(val fragment: String? = null)
@Serializable data object DashboardRoute
@Serializable data object AccountRoute

/** A website link the app does not know (the website's `*` route). */
@Serializable data object NotFoundRoute

/** Filters arrive from Home (hero search, popular trades), like the website's query string. */
@Serializable data class JobsRoute(val trade: Int? = null, val location: Int? = null)
@Serializable data class JobDetailRoute(val id: String)
@Serializable data class WorkersRoute(val trade: Int? = null, val location: Int? = null)
@Serializable data class WorkerDetailRoute(val id: String)
@Serializable data object TendersRoute
@Serializable data class TenderDetailRoute(val id: String)
@Serializable data object TenderNewRoute

/** [token] is the private management token of /tenders/manage/<token>. */
@Serializable data class TenderManageRoute(val token: String)
@Serializable data object MyTendersRoute
@Serializable data object AboutRoute
@Serializable data object ContactRoute
@Serializable data class LegalRoute(val privacy: Boolean)
@Serializable data object ProfileEditRoute
@Serializable data object MyApplicationsRoute
@Serializable data object MyJobsRoute

/** [id] null = new job. */
@Serializable data class JobFormRoute(val id: String? = null)
@Serializable data class ApplicantsRoute(val jobId: String)
@Serializable data object FavouritesRoute
@Serializable data object VerificationRoute
@Serializable data object MessagesRoute
@Serializable data class ChatRoute(val id: String)
@Serializable data object NotificationsRoute

/** Admin pages; every one is wrapped in AdminOnly, so they open only when is_admin() is true. */
@Serializable data object AdminRoute
@Serializable data object AdminOverviewRoute
@Serializable data object AdminUsersRoute
@Serializable data object AdminVerificationRoute
@Serializable data object AdminJobsRoute
@Serializable data object AdminTendersRoute
@Serializable data object AdminReportsRoute
@Serializable data object AdminReviewsRoute
@Serializable data class AdminNamedRoute(val table: com.xirfadnet.app.data.model.NamedTable)
@Serializable data object AdminInboxRoute
@Serializable data object AdminSettingsRoute
