package com.xirfadnet.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.testing.FakeAuthRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.ui.auth.LoginScreen
import com.xirfadnet.app.ui.auth.LoginViewModel
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class LoginScreenTest {
    @get:Rule(order = 0) val main = MainDispatcherRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val auth = FakeAuthRepository()

    private fun show(vm: LoginViewModel, room: Modifier = Modifier) {
        compose.setContent {
            XirfadNetTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                Box(room) { LoginScreen(state, vm::onLogin, vm::onPassword, vm::submit, onSignup = {}, onForgot = {}) }
            }
        }
    }

    @Test fun showsRequiredMessagesInFrench() {
        show(LoginViewModel(auth))
        compose.onNodeWithTag("login_submit").performScrollTo().performClick()
        compose.onAllNodesWithText("Ce champ est obligatoire", useUnmergedTree = true).assertCountEquals(2)
        assertEquals(0, auth.signIns.size)
    }

    @Test fun signsInWithPhoneNumber() {
        show(LoginViewModel(auth))
        compose.onNodeWithTag("login_field").performTextInput("77 12 34 56")
        compose.onNodeWithTag("password_field").performTextInput("secret123")
        compose.onNodeWithTag("login_submit").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("77 12 34 56" to "secret123", auth.signIns.single())
    }

    @Test fun showsServerErrors() {
        auth.signInResult = FakeAuthRepository.failure("Invalid login credentials")
        show(LoginViewModel(auth))
        compose.onNodeWithTag("login_field").performTextInput("boss@example.com")
        compose.onNodeWithTag("password_field").performTextInput("wrong-pass")
        compose.onNodeWithTag("login_submit").performScrollTo().performClick()
        compose.onNodeWithText("E-mail ou mot de passe incorrect.", useUnmergedTree = true).assertExists()
    }

    @Test fun `what was wrong is seen although the button is far below it`() {
        auth.signInResult = FakeAuthRepository.failure("Invalid login credentials")
        show(LoginViewModel(auth), Modifier.height(238.dp)) // what the bars leave on a phone that lies on its side
        compose.onNodeWithTag("login_submit").performScrollTo().performClick()
        compose.onAllNodesWithText("Ce champ est obligatoire", useUnmergedTree = true).onFirst().assertIsDisplayed()
        compose.onNodeWithTag("login_field").performTextInput("77 12 34 56")
        compose.onNodeWithTag("password_field").performTextInput("wrong-pass")
        compose.onNodeWithTag("login_submit").performScrollTo().performClick()
        compose.onNodeWithText("incorrect", substring = true).assertIsDisplayed()
    }
}
