package com.xirfadnet.app.ui.navigation

import com.xirfadnet.app.data.model.NamedTable
import java.net.URLDecoder

/** Public links of the website, sent by the share buttons; each one opens the same screen in the app. */
object SiteUrls {
    fun jobUrl(siteUrl: String, id: String) = "${siteUrl.trimEnd('/')}/jobs/$id"
    fun workerUrl(siteUrl: String, id: String) = "${siteUrl.trimEnd('/')}/workers/$id"
    fun tenderUrl(siteUrl: String, id: String) = "${siteUrl.trimEnd('/')}/tenders/$id"
    fun manageUrl(siteUrl: String, token: String) = "${siteUrl.trimEnd('/')}/tenders/manage/$token"
}

/** A website link the app was opened with: path + query ("/jobs/<id>") and the raw `#…` part. */
data class IncomingLink(val location: String, val fragment: String? = null)

/** Where a website link opens in the app, and whether it needs a session first. */
data class DeepLinkTarget(val route: Any, val needsSignIn: Boolean = false)

/**
 * Website URLs ↔ app routes (App.tsx). Pure Kotlin so it can be tested without Android.
 *
 * - [parse] turns a path of the website (`/jobs/<id>`, `/tenders/manage/<token>`, …) into a route.
 *   Unknown paths and malformed ids give [NotFoundRoute], like the website's `*` route.
 * - [SiteUrls] builds the links the share buttons send.
 * - [isSafeNext] keeps the `next` value of the login screen to paths of this site (as Login.tsx).
 */
object DeepLinks {
    private val UUID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /** Management tokens are random hex / url-safe strings made by the database. */
    private val TOKEN = Regex("^[A-Za-z0-9_-]{16,128}$")

    /** "/tenders/manage/<token>", "/dashboard/jobs/<id>/edit": three path segments. */
    private const val THREE = 3

    /** Only a local path ("/…", not "//host") may be used as the place to go after logging in. */
    fun isSafeNext(next: String?): Boolean =
        !next.isNullOrBlank() && next.startsWith("/") && !next.startsWith("//") && !next.contains('\\')

    /**
     * [location] is a path with its query string, as kept in the login screen's `next`
     * ("/jobs?trade=3"); [fragment] the raw `#…` part of the link.
     */
    fun parseLocation(location: String, fragment: String? = null): DeepLinkTarget {
        val path = location.substringBefore('#').substringBefore('?')
        val query = location.substringBefore('#').substringAfter('?', "")
            .split('&')
            .filter { it.isNotEmpty() }
            .associate { pair ->
                val key = pair.substringBefore('=')
                decode(key) to decode(pair.substringAfter('=', ""))
            }
        return parse(path, query, fragment ?: location.substringAfter('#', "").ifEmpty { null })
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

    /**
     * [path] is the URL path (e.g. "/jobs/…"), [query] its decoded query parameters and
     * [fragment] the raw `#…` part (it carries the session of a password-recovery link).
     */
    @Suppress("CyclomaticComplexMethod", "ReturnCount")
    fun parse(path: String?, query: Map<String, String> = emptyMap(), fragment: String? = null): DeepLinkTarget {
        val parts = path.orEmpty().substringBefore('?').substringBefore('#').split('/').filter { it.isNotEmpty() }
        val notFound = DeepLinkTarget(NotFoundRoute)
        fun id(i: Int): String? = parts.getOrNull(i)?.takeIf { UUID.matches(it) }
        fun int(name: String): Int? = query[name]?.toIntOrNull()
        val signedIn: (Any) -> DeepLinkTarget = { DeepLinkTarget(it, needsSignIn = true) }

        return when (parts.firstOrNull()) {
            null -> DeepLinkTarget(HomeRoute)
            "jobs" -> when (parts.size) {
                1 -> DeepLinkTarget(JobsRoute(int("trade"), int("location")))
                2 -> id(1)?.let { DeepLinkTarget(JobDetailRoute(it)) } ?: notFound
                else -> notFound
            }
            "workers" -> when (parts.size) {
                1 -> DeepLinkTarget(WorkersRoute(int("trade"), int("location")))
                2 -> id(1)?.let { DeepLinkTarget(WorkerDetailRoute(it)) } ?: notFound
                else -> notFound
            }
            "tenders" -> when {
                parts.size == 1 -> DeepLinkTarget(TendersRoute)
                parts.size == 2 && parts[1] == "new" -> DeepLinkTarget(TenderNewRoute)
                parts.size == 2 -> id(1)?.let { DeepLinkTarget(TenderDetailRoute(it)) } ?: notFound
                parts.size == THREE && parts[1] == "manage" && TOKEN.matches(parts[2]) -> DeepLinkTarget(TenderManageRoute(parts[2]))
                else -> notFound
            }
            "about" -> single(parts, AboutRoute)
            "contact" -> single(parts, ContactRoute)
            "terms" -> single(parts, LegalRoute(privacy = false))
            "privacy" -> single(parts, LegalRoute(privacy = true))
            "login" -> single(parts, LoginRoute(query["next"]?.takeIf(::isSafeNext)))
            "signup" -> single(parts, SignupRoute(employer = query["role"] == "employer"))
            "forgot-password" -> single(parts, ForgotPasswordRoute)
            "reset-password" -> single(parts, ResetPasswordRoute(fragment))
            "account" -> if (parts.size == 1) signedIn(AccountRoute) else notFound
            "notifications" -> if (parts.size == 1) signedIn(NotificationsRoute) else notFound
            "messages" -> when (parts.size) {
                1 -> signedIn(MessagesRoute)
                2 -> id(1)?.let { signedIn(ChatRoute(it)) } ?: notFound
                else -> notFound
            }
            "dashboard" -> dashboard(parts.drop(1))?.let(signedIn) ?: notFound
            "admin" -> admin(parts.drop(1))?.let(signedIn) ?: notFound
            else -> notFound
        }
    }

    private fun single(parts: List<String>, route: Any) = DeepLinkTarget(if (parts.size == 1) route else NotFoundRoute)

    @Suppress("CyclomaticComplexMethod")
    private fun dashboard(rest: List<String>): Any? = when {
        rest.isEmpty() -> DashboardRoute
        rest.size == 1 -> when (rest[0]) {
            "profile" -> ProfileEditRoute
            "verification" -> VerificationRoute
            "applications" -> MyApplicationsRoute
            "jobs" -> MyJobsRoute
            "favourites" -> FavouritesRoute
            "tenders" -> MyTendersRoute
            else -> null
        }
        rest[0] != "jobs" -> null
        rest.size == 2 && rest[1] == "new" -> JobFormRoute()
        rest.size == THREE && UUID.matches(rest[1]) && rest[2] == "edit" -> JobFormRoute(rest[1])
        rest.size == THREE && UUID.matches(rest[1]) && rest[2] == "applicants" -> ApplicantsRoute(rest[1])
        else -> null
    }

    private fun admin(rest: List<String>): Any? = when {
        rest.isEmpty() -> AdminRoute
        rest.size > 1 -> null
        else -> when (rest[0]) {
            "users" -> AdminUsersRoute
            "verification" -> AdminVerificationRoute
            "jobs" -> AdminJobsRoute
            "tenders" -> AdminTendersRoute
            "reports" -> AdminReportsRoute
            "reviews" -> AdminReviewsRoute
            "trades" -> AdminNamedRoute(NamedTable.Trades)
            "locations" -> AdminNamedRoute(NamedTable.Locations)
            "inbox" -> AdminInboxRoute
            "settings" -> AdminSettingsRoute
            else -> null
        }
    }
}
