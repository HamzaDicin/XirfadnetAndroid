package com.xirfadnet.app.ui.navigation

import com.xirfadnet.app.data.model.NamedTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinksTest {
    private val id = "3f2b8a1c-0d4e-4f5a-9b6c-7d8e9f0a1b2c"
    private val site = "https://xirfadnet.com"

    private fun route(location: String) = DeepLinks.parseLocation(location).route

    @Test fun `shared links open the detail screens`() {
        assertEquals(JobDetailRoute(id), route("/jobs/$id"))
        assertEquals(WorkerDetailRoute(id), route("/workers/$id"))
        assertEquals(TenderDetailRoute(id), route("/tenders/$id"))
        assertEquals(JobDetailRoute(id), route("/jobs/$id/"))
    }

    @Test fun `tender management link keeps its token and tenders new is not an id`() {
        val token = "a1b2c3d4e5f60718293a4b5c6d7e8f90"
        assertEquals(TenderManageRoute(token), route("/tenders/manage/$token"))
        assertEquals(TenderNewRoute, route("/tenders/new"))
        assertEquals(NotFoundRoute, route("/tenders/manage/short"))
        assertEquals(NotFoundRoute, route("/tenders/manage/"))
    }

    @Test fun `lists keep their filters from the query string`() {
        assertEquals(JobsRoute(trade = 3, location = 7), route("/jobs?trade=3&location=7"))
        assertEquals(WorkersRoute(trade = 2), route("/workers?trade=2&q=x"))
        assertEquals(JobsRoute(), route("/jobs?trade=abc"))
        assertEquals(HomeRoute, route("/"))
        assertEquals(HomeRoute, route(""))
    }

    @Test fun `unknown paths and bad ids show not found`() {
        assertEquals(NotFoundRoute, route("/jobs/not-an-id"))
        assertEquals(NotFoundRoute, route("/jobs/$id/extra"))
        assertEquals(NotFoundRoute, route("/nothing-here"))
        assertEquals(NotFoundRoute, route("/about/team"))
        assertEquals(NotFoundRoute, route("/dashboard/unknown"))
        assertEquals(NotFoundRoute, route("/admin/users/1"))
    }

    @Test fun `password recovery keeps the fragment`() {
        val t = DeepLinks.parse("/reset-password", fragment = "access_token=x&type=recovery")
        assertEquals(ResetPasswordRoute("access_token=x&type=recovery"), t.route)
        assertFalse(t.needsSignIn)
        assertEquals(ResetPasswordRoute("a=b"), route("/reset-password#a=b"))
    }

    @Test fun `private pages need an account, public ones do not`() {
        assertTrue(DeepLinks.parseLocation("/messages/$id").needsSignIn)
        assertEquals(ChatRoute(id), route("/messages/$id"))
        assertTrue(DeepLinks.parseLocation("/dashboard/jobs/$id/applicants").needsSignIn)
        assertEquals(ApplicantsRoute(id), route("/dashboard/jobs/$id/applicants"))
        assertEquals(JobFormRoute(id), route("/dashboard/jobs/$id/edit"))
        assertEquals(JobFormRoute(), route("/dashboard/jobs/new"))
        assertEquals(MyTendersRoute, route("/dashboard/tenders"))
        assertEquals(AdminNamedRoute(NamedTable.Locations), route("/admin/locations"))
        assertTrue(DeepLinks.parseLocation("/account").needsSignIn)
        assertFalse(DeepLinks.parseLocation("/jobs/$id").needsSignIn)
        assertFalse(DeepLinks.parseLocation("/tenders/new").needsSignIn)
    }

    @Test fun `login and signup read their parameters`() {
        assertEquals(LoginRoute("/messages"), route("/login?next=%2Fmessages"))
        assertEquals(LoginRoute(null), route("/login?next=https%3A%2F%2Fevil.example"))
        assertEquals(SignupRoute(employer = true), route("/signup?role=employer"))
        assertEquals(SignupRoute(employer = false), route("/signup"))
    }

    @Test fun `next must stay on this site`() {
        assertTrue(DeepLinks.isSafeNext("/jobs/$id"))
        assertFalse(DeepLinks.isSafeNext("//evil.example/x"))
        assertFalse(DeepLinks.isSafeNext("https://evil.example"))
        assertFalse(DeepLinks.isSafeNext("/\\evil.example"))
        assertFalse(DeepLinks.isSafeNext(""))
        assertFalse(DeepLinks.isSafeNext(null))
    }

    @Test fun `after login the next page opens, otherwise the dashboard`() {
        assertEquals(JobDetailRoute(id), nextRoute("/jobs/$id"))
        assertEquals(ChatRoute(id), nextRoute("/messages/$id"))
        assertEquals(DashboardRoute, nextRoute(null))
        assertEquals(DashboardRoute, nextRoute("/nowhere"))
        assertEquals(DashboardRoute, nextRoute("/login?next=/jobs"))
        assertEquals(DashboardRoute, nextRoute("//evil.example"))
    }

    @Test fun `share links use the website address`() {
        assertEquals("$site/jobs/$id", SiteUrls.jobUrl(site, id))
        assertEquals("$site/workers/$id", SiteUrls.workerUrl("$site/", id))
        assertEquals("$site/tenders/$id", SiteUrls.tenderUrl(site, id))
        assertEquals("$site/tenders/manage/tok", SiteUrls.manageUrl(site, "tok"))
        // every share link opens the same screen again in the app
        assertEquals(TenderDetailRoute(id), route(SiteUrls.tenderUrl(site, id).removePrefix(site)))
    }
}
