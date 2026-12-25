package com.xirfadnet.app.ui.admin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.model.AdminStats
import com.xirfadnet.app.data.model.LocationStat
import com.xirfadnet.app.data.model.TradeStat
import com.xirfadnet.app.data.model.WeekStat
import com.xirfadnet.app.testing.AdminScreenTest
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The figures of the site at a glance. */
class AdminOverviewScreenTest : AdminScreenTest() {
    private val figures = AdminStats(
        workers = 1280, employers = 41, jobs = 96, openJobs = 23, applications = 312, newSignups7d = 9, newSignups30d = 37,
        signupsByWeek = listOf(WeekStat("2026-12-07", 4, 1, 3, 12), WeekStat("2026-12-14", 0, 2, 5, 8), WeekStat("2026-12-21", 6, 0, 1, 20)),
        workersByTrade = listOf(TradeStat(1, 12), TradeStat(3, 0)), jobsByTrade = listOf(TradeStat(1, 4), TradeStat(3, 0)),
        usersByLocation = listOf(LocationStat(1, 0), LocationStat(2, 7)), jobsByLocation = listOf(LocationStat(2, 0)),
    )
    private val stats = MutableStateFlow(Loaded<AdminStats>(figures, loading = false))
    private val model = mockk<AdminFiguresViewModel>(relaxed = true) {
        every { stats } returns this@AdminOverviewScreenTest.stats
        every { reference } returns names
        every { messages } returns Toasts()
    }

    private fun show() = open { AdminOverviewScreen(nav, model) }

    @Test fun `the figures of the site`() {
        show()
        shown("Overview", "1,280", "41", "96", "23 open", "312", "9", "New sign-ups (7 days)", "37 in 30 days")
        assertEquals("next to its figure and next to its colour", 2, count("Employers"))
    }

    @Test fun `what is not known yet is not called zero`() {
        stats.value = Loaded(null)
        show()
        gone("0", "0 open", "No data yet")
        assertTrue(count("Loading…") > 0)
        shown("Sign-ups per week", "Jobs and applications per week")
    }

    @Test fun `every week can be read and touched`() {
        show()
        button("7 Dec, Workers 4, Employers 1").performScrollTo().assertIsDisplayed()
        button("21 Dec, Jobs 1, Applications 20").performScrollTo().assertIsDisplayed()
        gone("14 Dec")
        button("14 Dec, Workers 0, Employers 2").performScrollTo().performClick()
        shown("14 Dec", "0", "2")
        button("21 Dec, Workers 6, Employers 0").performClick()
        shown("21 Dec", "6", "0")
        gone("14 Dec", "2")
        button("21 Dec, Workers 6, Employers 0").performClick()
        gone("21 Dec", "6")
        button("14 Dec, Jobs 5, Applications 8").performScrollTo().performClick()
        shown("14 Dec", "5", "8")
    }

    @Test fun `newer figures can be touched as well`() {
        show()
        button("14 Dec, Workers 0, Employers 2").performScrollTo().performClick()
        shown("14 Dec")
        stats.value = Loaded(
            figures.copy(signupsByWeek = figures.signupsByWeek.map { it.copy(workers = 77) }, workersByTrade = listOf(TradeStat(1, 55))), loading = false,
        )
        gone("14 Dec", "77")
        button("14 Dec, Workers 77, Employers 2").performClick()
        shown("14 Dec", "77")
        button("Mason, Workers 55, Jobs 4").performScrollTo().performClick()
        shown("Mason", "55")
    }

    @Test fun `trades and places are called by their names, those without figures are left out`() {
        show()
        button("Mason, Workers 12, Jobs 4").performScrollTo().performClick()
        text("Mason").assertIsDisplayed()
        button("Tadjourah, Users 7, Jobs 0").performScrollTo().assertIsDisplayed()
        gone("Plumber, Workers 0, Jobs 0", "Balbala, Users 0, Jobs 0", "No data yet")
    }

    @Test fun `without any figures there is a word instead of an empty chart`() {
        stats.value = Loaded(AdminStats(), loading = false)
        show()
        assertEquals("by trade and by place, and no weeks", 4, count("No data yet"))
    }

    @Test fun `what did not arrive can be asked for again`() {
        stats.value = Loaded(null, loading = false, error = ErrorKind.Network.toError())
        show()
        gone("Sign-ups per week", "0")
        text("Try again").performClick()
        verify(exactly = 1) { model.refresh() }
        stats.value = Loaded(figures, loading = false, error = ErrorKind.Network.toError())
        shown("1,280", "Try again")
        texts("Workers").onFirst().assertIsDisplayed()
        texts("Jobs").onLast().performScrollTo().assertIsDisplayed()
    }
}
