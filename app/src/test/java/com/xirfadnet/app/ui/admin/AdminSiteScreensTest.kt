package com.xirfadnet.app.ui.admin

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.SavedStateHandle
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.model.NamedEdit
import com.xirfadnet.app.data.model.NamedRow
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.testing.keyOfLastField
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Test

/** The trades and the places. */
class AdminNamedScreenTest : AdminScreenTest() {
    private val mason = NamedRow(1, "mason", "Maçon", "Mason", "بنّاء", "Wastaad", icon = "brick-wall", sortOrder = 1)
    private val plumber = NamedRow(3, "plumber", "Plombier", "Plumber", "سباك", "Tuubiiste", isActive = false, sortOrder = 2)
    private val rows = MutableStateFlow(Loaded(listOf(mason, plumber), loading = false))
    private val editing = SheetForm(page, SavedStateHandle(), "edited", NamedEdit.serializer())
    private var what = NamedTable.Trades
    private val model = mockk<AdminNamedViewModel>(relaxed = true) {
        every { table } answers { what }
        every { rows } returns this@AdminNamedScreenTest.rows
        every { editing } returns this@AdminNamedScreenTest.editing
        every { busy } returns working
        every { messages } returns Toasts()
        every { edit(any()) } answers { editing.open(NamedEdit.of(firstArg())) }
        every { add() } answers { editing.open(NamedRules.new(2)) }
    }

    private fun show() = open { AdminNamedScreen(nav, model) }

    private fun SemanticsNodeInteraction.click() = performScrollTo().performClick()

    @Test fun `every trade has its names, and can be switched off`() {
        show()
        shown("Trades", "Mason", "Plumber")
        text("FR: Maçon · EN: Mason", part = true).assertIsDisplayed()
        assertEquals("only the plumber", 1, count("Disabled"))
        buttons("Active").onFirst().assertIsOn().performClick()
        verify(exactly = 1) { model.toggle(mason) }
        buttons("Active").onLast().assertIsOff()
        working.value = setOf("1")
        buttons("Active").onFirst().assertIsNotEnabled()
        buttons("Active").onLast().assertIsEnabled()
    }

    @Test fun `a trade is changed in a sheet`() {
        show()
        buttons("Edit").onFirst().performClick()
        assertEquals("the key after the last field", ImeAction.Done, compose.keyOfLastField())
        texts("Maçon").onLast().performTextReplacement("Maçonne")
        texts("Mason").onLast().performTextReplacement("Bricklayer")
        texts("بنّاء").onLast().performTextReplacement("بناء")
        button("Icon, brick-wall").click()
        text("hammer").performClick()
        text("Display order").performScrollTo().performTextReplacement("7")
        texts("Active").onLast().click()
        text("Somali names are kept as they are; edit them on the website.").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(NamedEdit(1, "Maçonne", "Bricklayer", "بناء", "hammer", sortOrder = "7", isActive = false), editing.state.value.form)
        }
        text("Save").click()
        verify(exactly = 1) { model.save() }
        compose.runOnIdle { editing.refuse(UiText.Res(R.string.app_adminNamesRequired)) }
        text("Fill in the name in French, English and Arabic.").performScrollTo().assertIsDisplayed()
    }

    @Test fun `a place has a region instead of an icon`() {
        what = NamedTable.Locations
        show()
        text("Locations").assertIsDisplayed()
        text("Add").performClick()
        text("French").performTextInput("Arta plage")
        gone("Icon, hammer", "Somali names are kept as they are; edit them on the website.")
        button("Region, Djibouti-ville").click()
        text("Arta").performClick()
        compose.runOnIdle { assertEquals(NamedEdit(null, "Arta plage", region = "arta", sortOrder = "3"), editing.state.value.form) }
    }

    @Test fun `an empty list and one that did not arrive are not the same`() {
        rows.value = Loaded(emptyList(), loading = false)
        show()
        text("No data yet").assertIsDisplayed()
        rows.value = Loaded(null, loading = false, error = ErrorKind.Network.toError())
        text("Try again").performClick()
        verify(exactly = 1) { model.refresh() }
    }
}

/** The settings of the site. */
class AdminSettingsScreenTest : AdminScreenTest() {
    private val settings = SiteSettings(
        "contact@example.com", "+253 21 00 00 00", "+253 77 00 00 00", "Rue de Marseille", announcementFr = "Bienvenue", requireTenderApproval = true,
    )
    private val state = MutableStateFlow(SettingsState(settings))
    private val server = MutableStateFlow(Loaded(settings, loading = false))
    private val model = mockk<AdminSettingsViewModel>(relaxed = true) {
        every { state } returns this@AdminSettingsScreenTest.state
        every { loaded } returns server
        every { messages } returns Toasts()
        every { edit(any()) } answers {
            val change = firstArg<(SiteSettings) -> SiteSettings>()
            this@AdminSettingsScreenTest.state.update { it.copy(form = it.form?.let(change)) }
        }
    }

    private fun show() = open { AdminSettingsScreen(nav, model) }

    @Test fun `everything can be changed and is saved together`() {
        show()
        shown("Contact details", "Announcement banner", "Moderation")
        text("contact@example.com").performTextReplacement("bonjour@example.com")
        text("+253 21 00 00 00").performTextReplacement("21000001")
        text("+253 77 00 00 00").performTextReplacement("77000001")
        text("Rue de Marseille").performTextReplacement("Rue de Paris")
        text("Show the banner").assertIsOff().performClick()
        text("Bienvenue").performTextReplacement("Bonjour")
        text("English").performTextInput("Hello")
        text("Arabic").performTextInput("مرحبا")
        text("Approve jobs before publishing").assertIsOff().performClick()
        text("Approve calls for tenders before publishing").assertIsOn().performClick()
        compose.runOnIdle {
            assertEquals(
                SiteSettings("bonjour@example.com", "21000001", "77000001", "Rue de Paris", true, "Bonjour", "Hello", "مرحبا", true, false),
                state.value.form,
            )
        }
        text("Save changes").performScrollTo().performClick()
        verify(exactly = 1) { model.save() }
        state.update { it.copy(saving = true) }
        text("Save changes").assertIsNotEnabled()
    }

    @Test fun `before the settings are there, nothing can be typed over them`() {
        state.value = SettingsState()
        server.value = Loaded(null)
        show()
        gone("Contact details", "Save changes")
        button("Loading…").assertIsDisplayed()
        server.value = Loaded(null, loading = false, error = ErrorKind.Network.toError())
        text("Try again").performClick()
        verify(exactly = 1) { model.refresh() }
    }
}
