package com.xirfadnet.app.ui.work

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.input.ImeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.testing.NoNavigator
import com.xirfadnet.app.testing.keyOfLastField
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The form of a job on the phone; see [WorkPagesTest] for the logic behind it. */
@RunWith(AndroidJUnit4::class)
class JobFormScreenTest {
    @get:Rule val compose = createComposeRule()

    private val viewModel = mockk<JobFormViewModel>(relaxed = true) {
        every { jobId } returns null
        every { state } returns MutableStateFlow(JobFormState())
        every { job } returns MutableStateFlow(null)
        every { settings } returns MutableStateFlow(null)
        every { reference } returns MutableStateFlow(ReferenceData())
        every { messages } returns Toasts()
    }

    @Test fun `the keyboard goes away after the last field`() {
        compose.setContent { XirfadNetTheme { JobFormScreen(suspended = false, NoNavigator, viewModel) } }
        assertEquals(ImeAction.Done, compose.keyOfLastField())
    }
}
