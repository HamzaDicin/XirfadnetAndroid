package com.xirfadnet.app.ui

import com.xirfadnet.app.core.ui.Notices
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.messaging.Outbox
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.supabase.SupabaseConfig
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** What the app does by itself when the network or the user comes back. */
class AppViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val online = MutableStateFlow(true)
    private val reference: ReferenceRepository = mockk(relaxed = true)
    private val outbox: Outbox = mockk(relaxed = true)
    private var prefs = CompletableDeferred(ThemeMode.System)
    private val app by lazy {
        AppViewModel(
            auth, mockk { every { theme } returns flow { emit(prefs.await()) } }, mockk(relaxed = true), reference, mockk(relaxed = true), outbox,
            mockk { every { online } returns this@AppViewModelTest.online }, SupabaseConfig("https://example.com", "anon", "https://xirfadnet.com"), Notices(),
        )
    }

    private fun known(profile: Boolean, admin: Boolean) {
        auth.user()
        auth.state.update { (it as AuthState.SignedIn).copy(profile = it.profile.takeIf { profile }, adminChecked = admin) }
    }

    @Test fun `what is missing about the user is asked for when the network returns`() = runTest {
        known(profile = false, admin = false)
        app.foreground(true)
        assertEquals("the start of the app has asked already", 0, auth.refreshes)
        online.value = false
        assertEquals(0, auth.refreshes)
        online.value = true
        assertEquals(1, auth.refreshes)
    }

    @Test fun `what is missing about the user is asked for when they come back to the app`() = runTest {
        known(profile = true, admin = false)
        app.foreground(true)
        app.foreground(false)
        app.foreground(true)
        assertEquals(1, auth.refreshes)
        known(profile = true, admin = true)
        app.foreground(false)
        app.foreground(true)
        assertEquals("nothing is missing", 1, auth.refreshes)
    }

    @Test fun `the first page waits for the colours the user has chosen, or it would flash up in others`() = runTest {
        auth.user()
        prefs = CompletableDeferred()
        assertFalse(app.isReady)
        prefs.complete(ThemeMode.Dark)
        assertTrue(app.isReady)
        assertEquals(ThemeMode.Dark, app.theme.value)
    }

    @Test fun `the first page waits until it is known who is logged in`() = runTest {
        auth.state.value = AuthState.Loading
        assertFalse(app.isReady)
        auth.state.value = AuthState.SignedOut
        assertTrue(app.isReady)
    }

    @Test fun `messages that could not be sent are sent when the network or the user comes back`() = runTest {
        app.foreground(true)
        online.value = false
        verify(exactly = 0) { outbox.retry() }
        online.value = true
        verify(exactly = 1) { outbox.retry() }
        app.foreground(false)
        app.foreground(true)
        verify(exactly = 2) { outbox.retry() }
    }

    @Test fun `nobody is asked for when nobody is logged in`() = runTest {
        app.foreground(true)
        online.value = false
        online.value = true
        assertEquals(0, auth.refreshes)
    }

    @Test fun `the trades and places are looked at again when the user comes back`() = runTest {
        app.foreground(true)
        coVerify(exactly = 1) { reference.keepCurrent() }
        app.foreground(false)
        coVerify(exactly = 1) { reference.keepCurrent() }
        app.foreground(true)
        coVerify(exactly = 2) { reference.keepCurrent() }
    }

    @Test fun `waiting to try again ends when the network returns`() = runTest {
        var tries = 0
        coEvery { reference.keepCurrent() } coAnswers {
            tries++
            delay(2.minutes)
        }
        app.foreground(true)
        online.value = false
        online.value = true
        assertEquals(2, tries)
    }
}
