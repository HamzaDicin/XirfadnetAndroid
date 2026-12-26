package com.xirfadnet.app.ui.admin

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.auth.role
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.testing.AdminPageTest
import com.xirfadnet.app.testing.FakeServer
import com.xirfadnet.app.testing.OpenPage
import com.xirfadnet.app.testing.id
import com.xirfadnet.app.testing.lines
import com.xirfadnet.app.testing.reopened
import com.xirfadnet.app.testing.sent
import com.xirfadnet.app.testing.table
import com.xirfadnet.app.ui.navigation.shows
import io.ktor.client.request.HttpRequestData
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** The list of users, on a pretend server. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class AdminUsersTest : AdminPageTest() {
    private fun user(id: String, name: String, role: String = "worker", suspended: Boolean = false, total: Int = 1) =
        """{"id":"$id","email":"$id@mail.dj","full_name":"$name","role":"$role","is_suspended":$suspended,"total_count":$total}"""

    private suspend fun TestScope.page(
        handle: SavedStateHandle = SavedStateHandle(), answer: suspend FakeServer.(HttpRequestData) -> FakeServer.Reply,
    ): OpenPage<AdminUsersViewModel> {
        val page = AdminUsersViewModel(handle, tools(), repository(answer))
        return OpenPage(this, page, page.messages, page.users, page.reference)
    }

    private val AdminUsersViewModel.names get() = users.value.items.map { it.fullName }

    // --- the list

    @Test fun `an older answer does not replace the list of the new filter`() = runTest {
        var slow = 0
        val page = page { request ->
            if ("employer" in request.sent) return@page rows(user("u2", "Boss", "employer"))
            delay(slow.seconds)
            rows(user("u1", "Worker"))
        }.model
        slow = 10
        page.refresh()
        runCurrent()
        page.role(Role.Employer)
        advanceTimeBy(11.seconds)
        assertEquals(listOf("Boss"), page.names)
    }

    @Test fun `rows stay when the next page cannot be loaded`() = runTest {
        val first = Array(20) { user("u$it", "User $it", total = 45) }
        val page = page { if ("\"p_offset\":20" in it.sent) refused() else rows(*first) }.model
        page.more()
        runCurrent()
        assertEquals(20 to 45L, page.users.value.items.size to page.users.value.total)
        assertNotNull(page.users.value.moreError)
    }

    @Test fun `users are looked for when nothing is typed for a moment, or with the search key`() = runTest {
        val page = page { rows(user("u1", "Ali")) }.model
        "Ali".forEachIndexed { i, _ -> page.query("Ali".take(i + 1)) }
        assertEquals("the field follows at once", "Ali", page.query.value)
        advanceTimeBy(300.milliseconds)
        assertEquals(1, asked("admin_list_users").size)
        advanceTimeBy(200.milliseconds)
        assertTrue("\"p_search\":\"Ali\"" in asked("admin_list_users").last().sent)
        page.query("Al ")
        page.search()
        runCurrent()
        assertTrue("\"p_search\":\"Al\"" in asked("admin_list_users").last().sent)
        advanceTimeBy(1.seconds)
        assertEquals("once is enough", 3, asked("admin_list_users").size)
    }

    @Test fun `the list is there from the last time, but not that of another search`() = runTest {
        page { rows(user("u1", "Ali")) }.leave()
        val offline = page { throw IOException("no network") }
        assertEquals(listOf("Ali"), offline.model.names)
        offline.model.role(Role.Employer)
        runCurrent()
        assertEquals(emptyList<String>(), offline.model.names)
    }

    @Test fun `the search is still there when Android closes the app`() = runTest {
        val handle = SavedStateHandle()
        val page = page(handle) { rows(user("u1", "Ali")) }.model
        page.query("Ali")
        page.search()
        page.role(Role.Worker)
        val again = page(handle.reopened()) { rows(user("u1", "Ali")) }.model
        assertEquals("Ali" to Role.Worker, again.query.value to again.filter.value.role)
        assertTrue("\"p_role\":\"worker\"" in asked("admin_list_users").single().sent)
    }

    // --- what is done with a user

    @Test fun `a suspension shows at once and goes when the server refuses it`() = runTest {
        var refuse = false
        val open = page { request ->
            if (!request.changes) return@page rows(user("u1", "Ali"))
            delay(5.seconds)
            if (refuse) refused() else done()
        }
        val page = open.model
        refuse = true
        page.toggleSuspended(page.users.value.items.single())
        runCurrent()
        assertTrue("at once", page.users.value.items.single().isSuspended)
        assertEquals(setOf("u1"), page.busy.value)
        advanceTimeBy(6.seconds)
        assertFalse(page.users.value.items.single().isSuspended)
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
        assertEquals(emptySet<String>(), page.busy.value)
    }

    @Test fun `a second tap does not take the suspension back`() = runTest {
        val page = page { if (it.changes) done().also { delay(5.seconds) } else rows(user("u1", "Ali")) }.model
        page.toggleSuspended(page.users.value.items.single())
        runCurrent()
        page.toggleSuspended(page.users.value.items.single())
        advanceTimeBy(6.seconds)
        assertEquals(listOf("""{"is_suspended":true}"""), changed("profiles"))
    }

    @Test fun `what was done is said also when the page was left`() = runTest {
        val said = mutableListOf<UiText>()
        backgroundScope.launch { notices.messages.collect { said += it.text } }
        val open = page { if (it.changes) done().also { delay(5.seconds) } else rows(user("u1", "Ali")) }
        open.model.toggleSuspended(open.model.users.value.items.single())
        runCurrent()
        open.leave()
        advanceTimeBy(6.seconds)
        assertEquals(listOf(R.string.admin_users_suspended), said.map { it.id() })
        assertEquals(1, changed("profiles").size)
    }

    @Test fun `a deleted user goes at once and comes back when the server refuses`() = runTest {
        val open = page { if (it.table == "admin_delete_user") refused().also { delay(5.seconds) } else rows(user("u1", "Ali"), user("u2", "Sara")) }
        open.model.delete(open.model.users.value.items.first())
        runCurrent()
        assertEquals(listOf("Sara"), open.model.names)
        advanceTimeBy(6.seconds)
        assertEquals(listOf("Ali", "Sara"), open.model.names)
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
    }

    @Test fun `the public list of workers follows what is done with a user`() = runTest {
        val page = page { if (it.changes) done() else rows(user("u1", "Ali")) }.model
        val before = changes.version(setOf(Topic.Profile))
        page.toggleSuspended(page.users.value.items.single())
        runCurrent()
        assertEquals(before + 1, changes.version(setOf(Topic.Profile)))
        assertEquals("and the list is loaded again", 2, asked("admin_list_users").size)
    }

    // --- the sheet of a user

    @Test fun `a saved user is changed in the list, and the sheet closes`() = runTest {
        val open = page { request ->
            if (request.changes) return@page done()
            if (asked("admin_list_users").size > 1) delay(20.seconds)
            rows(user("u1", "Ali", total = 7))
        }
        val page = open.model
        page.edit(page.users.value.items.single())
        page.editing.edit { it.copy(edit = it.edit.copy(fullName = "Ali Hassan", phone = "77 00 11 22")) }
        assertEquals("Ali Hassan", page.editing.state.value.form?.edit?.fullName)
        page.save()
        runCurrent()
        assertNull(page.editing.state.value.form)
        assertEquals("77 00 11 22", page.users.value.items.single().phone)
        assertEquals(7L, page.users.value.total)
        assertEquals(listOf(R.string.common_saved), open.said.map { it.id() })
    }

    @Test fun `a refused change of a user stays in the sheet with the reason`() = runTest {
        val open = page { if (it.changes) refused().also { delay(3.seconds) } else rows(user("u1", "Ali")) }
        val page = open.model
        page.edit(page.users.value.items.single())
        page.editing.edit { it.copy(edit = it.edit.copy(fullName = "Ali Hassan")) }
        page.save()
        page.save()
        runCurrent()
        assertTrue(page.editing.state.value.sending)
        page.editing.close()
        assertNotNull("it stays open until the answer", page.editing.state.value.form)
        advanceTimeBy(4.seconds)
        val sheet = page.editing.state.value
        assertEquals("Ali Hassan", sheet.form?.edit?.fullName)
        assertEquals(R.string.errors_forbidden, sheet.error?.id())
        assertFalse(sheet.sending)
        assertEquals(listOf("Ali"), page.names)
        assertEquals("sent once", 1, changed("profiles").size)
        assertEquals("the sheet says it", emptyList<UiText>(), open.said)
        page.editing.edit { it }
        assertNull("the reason goes with the next change", page.editing.state.value.error)
    }

    @Test fun `what is typed about a user is still there when Android closes the app`() = runTest {
        val handle = SavedStateHandle()
        val page = page(handle) { rows(user("u1", "Ali")) }.model
        page.edit(page.users.value.items.single())
        page.editing.edit { it.copy(edit = it.edit.copy(fullName = "Ali Hassan")) }
        val again = page(handle.reopened()) { rows(user("u1", "Ali")) }.model
        assertEquals("Ali Hassan", again.editing.state.value.form?.edit?.fullName)
        assertEquals("u1", again.editing.state.value.form?.user?.id)
    }

    @Test fun `a new password is set once, and the sheet says so`() = runTest {
        coEvery { accounts.adminSetPassword(any(), any()) } coAnswers { delay(3.seconds) }
        val page = page { rows(user("u1", "Ali")) }.model
        page.edit(page.users.value.items.single())
        page.password("short")
        page.setPassword()
        assertEquals(R.string.validation_passwordMin, page.password.value.error?.id())
        page.password("password1")
        assertNull(page.password.value.error)
        page.setPassword()
        page.setPassword()
        runCurrent()
        assertTrue(page.password.value.sending)
        advanceTimeBy(4.seconds)
        coVerify(exactly = 1) { accounts.adminSetPassword("u1", "password1") }
        assertEquals(PasswordField(set = true), page.password.value)
        page.edit(page.users.value.items.single())
        assertEquals("the next user starts with an empty field", PasswordField(), page.password.value)
    }

    @Test fun `a password that was not set stays in the field with the reason`() = runTest {
        coEvery { accounts.adminSetPassword(any(), any()) } throws IOException("no network")
        val page = page { rows(user("u1", "Ali")) }.model
        page.edit(page.users.value.items.single())
        page.password("password1")
        page.setPassword()
        runCurrent()
        assertEquals("password1" to R.string.errors_network, page.password.value.text to page.password.value.error?.id())
    }

    @Test fun `when the sheet is closed before a password is set, the page says it`() = runTest {
        coEvery { accounts.adminSetPassword(any(), any()) } coAnswers { delay(3.seconds) }
        val open = page { rows(user("u1", "Ali"), user("u2", "Sara")) }
        val page = open.model
        val (ali, sara) = page.users.value.items
        page.edit(ali)
        page.password("password1")
        page.setPassword()
        page.editing.close()
        page.edit(sara)
        page.password("password2")
        advanceTimeBy(4.seconds)
        assertEquals(listOf(R.string.admin_users_passwordSet), open.said.map { it.id() })
        assertEquals("what is typed for the next user stays", PasswordField("password2"), page.password.value)
    }

    // --- a new worker

    @Test fun `a second tap does not create the worker twice`() = runTest {
        coEvery { accounts.adminCreate(any(), any(), any(), any()) } coAnswers { delay(3.seconds) }
        val open = page { rows() }
        val page = open.model
        page.creating.open(NewWorker(" Ali ", "77 12 34 56", "password1"))
        page.create(AppLanguage.FR)
        page.create(AppLanguage.FR)
        advanceTimeBy(4.seconds)
        coVerify(exactly = 1) { accounts.adminCreate("77 12 34 56", "password1", "Ali", "fr") }
        assertNull(page.creating.state.value.form)
        assertEquals(listOf(R.string.admin_users_workerCreated), open.said.map { it.id() })
        assertEquals("the list is loaded again", 2, asked("admin_list_users").size)
    }

    @Test fun `a worker is only created with a name, a phone number and a password`() = runTest {
        val page = page { rows() }.model
        page.creating.open(NewWorker("Ali", "12", "password1"))
        page.create(AppLanguage.FR)
        runCurrent()
        coVerify(exactly = 0) { accounts.adminCreate(any(), any(), any(), any()) }
        assertEquals(R.string.validation_phone, page.creating.state.value.error?.id())
    }

    @Test fun `the new worker is still there when Android closes the app, but not the password`() = runTest {
        val handle = SavedStateHandle()
        page(handle) { rows() }.model.creating.open(NewWorker("Ali", "77 12 34 56", "password1"))
        val again = page(handle.reopened()) { rows() }.model
        assertEquals(NewWorker("Ali", "77 12 34 56", ""), again.creating.state.value.form)
    }

    // --- the export

    @Test fun `an export is not lost when another app is in front meanwhile`() = runTest {
        val open = page { rows(user("u1", "Ali")).also { delay(5.seconds) } }
        advanceTimeBy(6.seconds)
        open.model.export(AppLanguage.FR)
        runCurrent()
        assertTrue(open.model.csv.running.value)
        open.hide()
        advanceTimeBy(6.seconds)
        assertFalse(open.model.csv.running.value)
        assertEquals("Ali", open.model.csv.ready.value?.rows?.single()?.get(1))
        open.model.csv.done()
        assertNull(open.model.csv.ready.value)
    }

    @Test fun `an export has all users of the search, and one tap is enough`() = runTest {
        val all = List(1200) { user("u$it", "User $it", total = 1200) }
        val page = page { request ->
            val offset = Regex("\"p_offset\":(\\d+)").find(request.sent)!!.groupValues[1].toInt()
            val limit = Regex("\"p_limit\":(\\d+)").find(request.sent)!!.groupValues[1].toInt()
            json(all.drop(offset).take(limit).joinToString(",", "[", "]"))
        }.model
        page.role(Role.Worker)
        runCurrent()
        val before = asked("admin_list_users").size
        page.export(AppLanguage.FR)
        page.export(AppLanguage.FR)
        runCurrent()
        assertEquals(1200, page.csv.ready.value?.rows?.size)
        val requests = asked("admin_list_users").drop(before)
        assertEquals("in pieces, once", 3, requests.size)
        assertTrue(requests.all { "\"p_role\":\"worker\"" in it.sent })
    }

    @Test fun `the file has the words of the app's language, and is the only one kept`() = runTest {
        val phone: Context = ApplicationProvider.getApplicationContext()
        val exports = File(phone.cacheDir, "exports").apply { mkdirs() }
        File(exports, "xirfadnet-users-2020-01-01.csv").writeText("old")
        val page = page { rows(user("u1", "Ali, Hassan", suspended = true)) }.model
        page.export(AppLanguage.EN)
        runCurrent()
        val file = page.csv.write(phone, page.csv.ready.value!!)!!
        assertEquals(listOf(file.name), exports.list()?.toList())
        val (head, row) = file.readText().removePrefix("\uFEFF").lines()
        assertEquals("ID,Name,E-mail,Role,Phone,WhatsApp,Location,Verified,Suspended,Joined,Last login", head)
        assertEquals("""u1,"Ali, Hassan",u1@mail.dj,Worker,,,,No,Yes,,""", row)
    }

    @Test fun `a phone without room for the file says so`() = runTest {
        val phone: Context = ApplicationProvider.getApplicationContext()
        File(phone.cacheDir, "exports").apply { deleteRecursively() }.writeText("a file where the folder should be")
        val open = page { rows(user("u1", "Ali")) }
        open.model.export(AppLanguage.EN)
        runCurrent()
        assertNull(open.model.csv.write(phone, open.model.csv.ready.value!!))
        runCurrent()
        assertEquals(listOf(R.string.errors_generic), open.said.map { it.id() })
    }

    @Test fun `why there is no export is said`() = runTest {
        var broken = false
        val open = page { if (broken) refused() else rows(user("u1", "Ali")) }
        broken = true
        open.model.export(AppLanguage.FR)
        runCurrent()
        assertEquals(listOf(R.string.errors_forbidden), open.said.map { it.id() })
        assertFalse(open.model.csv.running.value)
        assertNull(open.model.csv.ready.value)
    }
}
