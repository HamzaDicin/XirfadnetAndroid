package com.xirfadnet.app.core.load

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.testing.MainDispatcherRule
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

/** Someone taps a button and leaves the page at once, on a slow connection. */
class FinishTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private class Page(notices: Notices) : ViewModel() {
        val messages = Toasts(notices.messages)
        var saved = false

        fun save() = finish {
            delay(10.seconds)
            saved = true
            messages.done(UiText.Raw("saved"))
        }
    }

    private val notices = Notices()
    private val told = mutableListOf<UiText>()

    @Test fun `what they asked for is still done, and they are told where they are by then`() = runTest(main.dispatcher) {
        backgroundScope.launch { notices.messages.map { it.text }.toList(told) }
        val store = ViewModelStore()
        val page = Page(notices)
        store.put("page", page)
        page.save()
        advanceTimeBy(1.seconds)
        store.clear()
        advanceTimeBy(10.seconds)
        assertTrue(page.saved)
        assertEquals(listOf<UiText>(UiText.Raw("saved")), told)
    }

    @Test fun `who stays on the page is told there, once`() = runTest(main.dispatcher) {
        val here = mutableListOf<UiText>()
        val page = Page(notices)
        backgroundScope.launch { notices.messages.map { it.text }.toList(told) }
        backgroundScope.launch { page.messages.map { it.text }.toList(here) }
        page.save()
        advanceTimeBy(11.seconds)
        assertEquals(listOf<UiText>(UiText.Raw("saved")) to emptyList<UiText>(), here to told)
    }
}
