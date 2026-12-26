package com.xirfadnet.app.ui.admin

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.toError
import com.xirfadnet.app.core.ui.Toasts
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.admin.UserFilter
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.reference.ReferenceData
import com.xirfadnet.app.testing.AdminScreenTest
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.navigation.WorkerDetailRoute
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The list of users, and the sheets in which they are created and changed. */
class AdminUsersScreenTest : AdminScreenTest() {
    private val worker = AdminUser("w1", PhoneAccount.loginEmail("25377000011"), "Ali Hassan", phone = "+25377000011", isVerified = true)
    private val employer = AdminUser("e1", "omar@example.com", "Omar Farah", Role.Employer, isSuspended = true)
    private val owner = AdminUser("a1", "admin@example.com", "", Role.Admin)

    private val users = MutableStateFlow(Pages(listOf(worker, employer, owner), total = 3, loading = false))
    private val password = MutableStateFlow(PasswordField())
    private val edited = SheetForm(page, SavedStateHandle(), "edited", EditedUser.serializer())
    private val new = SheetForm(page, SavedStateHandle(), "new", NewWorker.serializer())
    private val model = mockk<AdminUsersViewModel>(relaxed = true) {
        every { users } returns this@AdminUsersScreenTest.users
        every { filter } returns MutableStateFlow(UserFilter())
        every { query } returns MutableStateFlow("")
        every { busy } returns working
        every { reference } returns names
        every { messages } returns Toasts()
        every { editing } returns edited
        every { creating } returns new
        every { password } returns this@AdminUsersScreenTest.password
        every { csv } returns this@AdminUsersScreenTest.csv
        every { edit(any()) } answers { edited.open(EditedUser(firstArg())) }
    }

    private fun show() = open { AdminUsersScreen(nav, model) }

    private fun SemanticsNodeInteraction.click() = performScrollTo().performClick()

    @Test fun `users are shown with their login, role and state`() {
        show()
        text("3 users").assertIsDisplayed()
        text("Ali Hassan").assertIsDisplayed()
        text("+253 77 00 00 11").assertIsDisplayed() // not the address behind it
        text("omar@example.com").assertIsDisplayed()
        text("Worker").assertIsDisplayed()
        text("Employer").assertIsDisplayed()
        text("Administrator").assertIsDisplayed()
        text("—").assertIsDisplayed() // no name yet
        assertEquals(1, buttons("Verified").fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("Suspended").fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "w360dp-h760dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes
    fun `role and state on two lines keep away from the number above them`() {
        users.value = Pages(listOf(worker.copy(isSuspended = true)), total = 1, loading = false)
        show()
        val role = text("Worker").getBoundsInRoot()
        assertTrue("one line", text("Suspended").getBoundsInRoot().top > role.bottom)
        val gap = role.top - text("+253 77 00 00 11").getBoundsInRoot().bottom
        assertTrue("$gap", gap >= 5.dp)
    }

    @Test fun `administrators can only be edited, and only workers have a page`() {
        show()
        assertEquals(1, buttons("View").fetchSemanticsNodes().size)
        assertEquals(3, buttons("Edit").fetchSemanticsNodes().size)
        assertEquals(1, buttons("Suspend").fetchSemanticsNodes().size)
        assertEquals(1, buttons("Reactivate").fetchSemanticsNodes().size)
        assertEquals(2, buttons("Delete").fetchSemanticsNodes().size)
        buttons("View").onFirst().performClick()
        verify(exactly = 1) { nav.open(WorkerDetailRoute("w1")) }
        buttons("Reactivate").onFirst().performClick()
        verify(exactly = 1) { model.toggleSuspended(employer) }
    }

    @Test fun `all buttons of a row are on the screen`() {
        show()
        for (name in listOf("View", "Edit", "Suspend", "Delete")) {
            val place = buttons(name).onFirst().getUnclippedBoundsInRoot()
            assertTrue("$name $place", place.left >= 16.dp && place.right <= 344.dp)
        }
    }

    @Test fun `while something is done with a user, only their buttons wait`() {
        working.value = setOf("w1")
        show()
        buttons("Suspend").onFirst().assertIsNotEnabled()
        buttons("Edit").onFirst().assertIsNotEnabled()
        buttons("Delete").onFirst().assertIsNotEnabled()
        buttons("Delete").onLast().assertIsEnabled()
        buttons("Reactivate").onFirst().assertIsEnabled()
    }

    @Test fun `deleting asks first and says who goes`() {
        show()
        buttons("Delete").onFirst().performClick()
        text("Ali Hassan and all their data (jobs, applications, messages) will be permanently deleted.").assertIsDisplayed()
        text("Cancel").performClick()
        verify(exactly = 0) { model.delete(any()) }
        buttons("Delete").onLast().performClick()
        text("Omar Farah and all their data (jobs, applications, messages) will be permanently deleted.").assertIsDisplayed()
        text("Delete").performClick()
        verify(exactly = 1) { model.delete(employer) }
        text("Delete this user?").assertDoesNotExist()
    }

    @Test fun `the list is searched and narrowed to a role`() {
        show()
        compose.onNodeWithText("Search by name, e-mail or phone…").performTextInput("ali")
        verify { model.query("ali") }
        compose.onNodeWithContentDescription("Role, All roles").performClick()
        compose.onAllNodesWithText("Employer").onLast().performClick()
        verify(exactly = 1) { model.role(Role.Employer) }
    }

    @Test fun `nothing found is said, and what could not be loaded can be asked for again`() {
        users.value = Pages(emptyList(), total = 0, loading = false)
        show()
        text("No users found").assertIsDisplayed()
        users.value = Pages(emptyList(), loading = false, error = ErrorKind.Network.toError())
        text("Try again").performClick()
        verify(exactly = 1) { model.refresh() }
    }

    @Test fun `a worker account is created in a sheet`() {
        show()
        text("Create worker account").performClick()
        compose.runOnIdle { assertEquals(NewWorker(), new.state.value.form) }
        text("77 12 34 56").assertIsDisplayed() // how a number looks
        text("Full name *").performTextInput("Hodan Ali")
        text("Phone number *").performTextInput("77123456")
        text("Password *").performTextInput("secret12")
        compose.runOnIdle { assertEquals(NewWorker("Hodan Ali", "77123456", "secret12"), new.state.value.form) }
        compose.onAllNodesWithText("Create worker account").onLast().click()
        verify(exactly = 1) { model.create(AppLanguage.EN) }
        compose.runOnIdle { new.refuse(UiText.Res(R.string.validation_phone)) }
        text("Enter a valid phone number").performScrollTo().assertIsDisplayed()
        text("Cancel").click()
        compose.waitForIdle()
        assertEquals(null, new.state.value.form)
    }

    @Test fun `a user is edited in a sheet`() {
        show()
        buttons("Edit").onFirst().performClick()
        text("Edit user").assertIsDisplayed()
        text("Verified").assertIsOn()
        compose.onAllNodesWithText("Suspended").onLast().assertIsOff().click()
        compose.onNodeWithContentDescription("Role, Worker").click()
        compose.onAllNodesWithText("Administrator").onLast().assertIsDisplayed() // the row behind the sheet
        assertEquals("not to be chosen", 1, compose.onAllNodesWithText("Administrator").fetchSemanticsNodes().size)
        compose.onAllNodesWithText("Employer").onLast().performClick()
        compose.runOnIdle {
            val edit = edited.state.value.form?.edit
            assertEquals(Role.Employer to true, edit?.role to edit?.isSuspended)
        }
        text("Save changes").click()
        verify(exactly = 1) { model.save() }
    }

    @Test fun `administrators keep their role, their password and their access`() {
        show()
        buttons("Edit").onLast().performClick()
        text("Platform owner", part = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Role, Administrator").assertIsNotEnabled()
        text("Verified").assertDoesNotExist()
        text("Set a new password").assertDoesNotExist()
        assertEquals("only in the list", 1, compose.onAllNodesWithText("Suspended").fetchSemanticsNodes().size)
    }

    @Test fun `a new password is set in the sheet, which says how it went`() {
        show()
        buttons("Edit").onFirst().performClick()
        text("New password").performScrollTo().performTextInput("secret12")
        verify { model.password("secret12") }
        password.value = PasswordField("secret12")
        text("secret12").assertIsDisplayed() // it is read out to the user
        text("Save").click()
        verify(exactly = 1) { model.setPassword() }
        password.value = PasswordField("secret12", sending = true)
        text("Save").assertIsNotEnabled()
        password.value = PasswordField("secret12", error = UiText.Res(R.string.errors_network))
        text("No connection", part = true).performScrollTo().assertIsDisplayed()
        password.value = PasswordField(set = true)
        text("New password saved").performScrollTo().assertIsDisplayed()
    }

    @Test fun `the list is exported once at a time`() {
        show()
        text("Export CSV").performClick()
        verify(exactly = 1) { model.export(AppLanguage.EN) }
        exporting.value = true
        text("Export CSV").assertIsNotEnabled()
    }
}
