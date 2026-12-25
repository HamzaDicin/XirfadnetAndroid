package com.xirfadnet.app.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** When the user has left the app and is back: live updates stop and start, and what is old is loaded again. */
@RunWith(AndroidJUnit4::class)
class ForegroundEffectTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val told = mutableListOf<Boolean>()

    @Before fun start() {
        compose.setContent { ForegroundEffect { told += it } }
        compose.waitForIdle()
        assertEquals(listOf(true), told)
    }

    @Test fun `leaving the app and coming back is told`() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(listOf(true, false), told)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals(listOf(true, false, true), told)
    }

    @Test fun `a screen that is only built anew, in another language or when the phone is turned, is not leaving`() {
        compose.activityRule.scenario.recreate()
        assertEquals(listOf(true), told)
    }
}
