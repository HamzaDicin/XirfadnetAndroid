package com.xirfadnet.app.ui

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.auth.AuthState
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.ui.account.AccountDeletionViewModel
import com.xirfadnet.app.ui.account.DeletionSection
import com.xirfadnet.app.ui.info.NotFoundScreen
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class Phase7UiTest {
    @get:Rule(order = 0) val main = MainDispatcherRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }

    @Test fun notFoundShowsTheWebsiteTextAndGoesHome() {
        var home = false
        compose.setContent { XirfadNetTheme { NotFoundScreen(onHome = { home = true }) } }
        compose.onNodeWithText("Page not found").assertIsDisplayed()
        compose.onNodeWithText("This page doesn't exist or has been moved.").assertIsDisplayed()
        compose.onNodeWithText("Back to home").performClick()
        assertTrue(home)
    }

    @Test fun deletionRequestAsksForConfirmationThenSends() {
        val vm = AccountDeletionViewModel(
            SupportRepository(
                createSupabaseClient("https://example.supabase.co", "anon") {
                    httpEngine = MockEngine { respond("", HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json")) }
                    install(Postgrest)
                },
            ),
        )
        val user = AuthState.SignedIn("u1", "a@b.dj", isPhoneAccount = false, profile = null, isAdmin = false)
        var message: String? = null
        compose.setContent { XirfadNetTheme { DeletionSection(user, onSent = { message = it }, viewModel = vm) } }
        compose.onNodeWithTag("deletion_request").performClick()
        compose.onNodeWithText("Delete your account?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Delete your account?").assertDoesNotExist()
        compose.onNodeWithTag("deletion_request").performClick()
        compose.onNodeWithTag("deletion_confirm").performClick()
        compose.waitUntil(TIMEOUT_MS) { message != null || vm.state.value.error != null }
        assertEquals(null, vm.state.value.error)
        assertEquals("Your request has been sent. An administrator will delete your account and its data.", message)
        compose.onNodeWithTag("deletion_sent").assertIsDisplayed()
        compose.onNodeWithTag("deletion_request").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "ar")
    fun arabicIsRightToLeft() {
        var direction: LayoutDirection? = null
        compose.setContent { XirfadNetTheme { direction = LocalLayoutDirection.current } }
        compose.waitForIdle()
        assertEquals(LayoutDirection.Rtl, direction)
    }

    @Test fun notFoundIsTagged() {
        compose.setContent { XirfadNetTheme { NotFoundScreen(onHome = {}) } }
        compose.onNodeWithTag("not_found").assertExists()
    }
}
