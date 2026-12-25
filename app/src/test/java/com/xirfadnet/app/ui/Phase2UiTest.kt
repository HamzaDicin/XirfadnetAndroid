package com.xirfadnet.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.data.model.EmployerSummary
import com.xirfadnet.app.data.model.EmployerType
import com.xirfadnet.app.data.model.Job
import com.xirfadnet.app.data.model.JobEmployer
import com.xirfadnet.app.data.model.Location
import com.xirfadnet.app.data.model.Trade
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.data.reference.ReferenceRepository
import com.xirfadnet.app.data.support.SupportRepository
import com.xirfadnet.app.testing.MainDispatcherRule
import com.xirfadnet.app.ui.components.ErrorState
import com.xirfadnet.app.ui.components.JobCard
import com.xirfadnet.app.ui.info.ContactForm
import com.xirfadnet.app.ui.info.ContactViewModel
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class Phase2UiTest {
    @get:Rule(order = 0) val main = MainDispatcherRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val ref = ReferenceData(
        trades = listOf(Trade(1, nameFr = "Maçon", nameEn = "Mason", nameAr = "بنّاء", icon = "brick-wall")),
        locations = listOf(Location(1, nameFr = "Balbala", nameEn = "Balbala", nameAr = "بلبلة")),
    )

    @Test fun jobCardShowsCompanyAndPayInDjf() {
        val job = Job(
            id = "j1", employerId = "e1", title = "Wall repair", tradeId = 1, locationId = 1, payAmount = 5000,
            employer = JobEmployer("e1", "Ali", null, EmployerSummary(EmployerType.Company, "ACME")),
        )
        var clicked = false
        compose.setContent { XirfadNetTheme { JobCard(job, ref, onClick = { clicked = true }) } }
        compose.onNodeWithText("ACME").assertIsDisplayed()
        compose.onNodeWithText("Balbala", substring = true).assertIsDisplayed()
        compose.onNodeWithText("DJF", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Wall repair").performClick()
        assertTrue(clicked)
    }

    @Test fun errorStateRetries() {
        var retries = 0
        compose.setContent { XirfadNetTheme { ErrorState(onRetry = { retries++ }) } }
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }

    @Test fun contactFormValidatesThenSends() {
        val support = mockk<SupportRepository>()
        coEvery { support.sendContact(any(), any(), any(), any()) } returns AppResult.Success(Unit)
        val reference = mockk<ReferenceRepository> { every { settings } returns flowOf(null) }
        val vm = ContactViewModel(support, reference, SavedStateHandle())
        vm.send()
        assertEquals(setOf("name", "email", "message"), vm.form.value.errors.keys)
        vm.edit { ContactForm(name = "Amina", email = "amina@example.com", message = "Hello there") }
        vm.send()
        assertTrue(vm.form.value.sent)
        coVerify { support.sendContact("Amina", "amina@example.com", "", "Hello there") }
    }
}
