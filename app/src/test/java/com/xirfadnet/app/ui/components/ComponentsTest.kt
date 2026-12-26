package com.xirfadnet.app.ui.components

import android.app.Application
import android.content.Context
import android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
import android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
import android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.testing.textDirection
import com.xirfadnet.app.testing.textStyle
import com.xirfadnet.app.ui.profile.AvatarCard
import com.xirfadnet.app.ui.profile.ProfileEditState
import com.xirfadnet.app.ui.theme.XirfadNetTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast

/** Behaviour of the shared controls: what can be tapped, typed and read by a screen reader. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en")
class ComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `a loading button takes no more taps`() {
        var loading by mutableStateOf(false)
        var taps = 0
        compose.setContent { XirfadNetTheme { XnButton("Send", { taps++ }, loading = loading) } }
        compose.onNodeWithText("Send").assertIsEnabled().performClick()
        loading = true
        compose.onNodeWithText("Send").assertIsNotEnabled().performClick()
        assertEquals(1, taps)
    }

    @Test fun `a chosen date can be taken away, and a screen reader says so`() {
        var date by mutableStateOf("2026-12-31")
        compose.setContent { XirfadNetTheme { DateField(date, R.string.jobForm_startDate) { date = it } } }
        compose.onNodeWithContentDescription("Clear").performClick()
        assertEquals("", date)
    }

    @Test fun `a phone without an app for files says so`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true) // as a phone: nothing answers, so it throws
        compose.setContent { XirfadNetTheme { FileField(R.string.fields_registrationDoc, null, {}) } }
        compose.onNodeWithText("Choose a file").performClick()
        assertEquals("No app on this phone can do this.", ShadowToast.getTextOfLatestToast())
    }

    @Test fun `a phone without an app for pictures says so`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
        compose.setContent { XirfadNetTheme { AvatarCard(null, ProfileEditState(), {}) } }
        compose.onNodeWithText("Change photo").performClick()
        assertEquals("No app on this phone can do this.", ShadowToast.getTextOfLatestToast())
    }

    @Test fun `a tablet that cannot make calls says so`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).checkActivities(true)
        lateinit var context: Context
        compose.setContent { context = LocalContext.current }
        compose.runOnIdle { Intents.dial(context, "+253 77 00 00 00") }
        assertEquals("No app on this phone can do this.", ShadowToast.getTextOfLatestToast())
    }

    @Test fun `a picker opens on a tap and gives back the chosen value`() {
        var chosen by mutableStateOf<Int?>(null)
        val options = listOf(PickerOption<Int?>(null, "All trades"), PickerOption<Int?>(1, "Mason"), PickerOption<Int?>(2, "Welder"))
        compose.setContent { XirfadNetTheme { Picker("Trade", options, chosen, { chosen = it }) } }
        compose.onNodeWithContentDescription("Trade, All trades").performClick()
        compose.onNodeWithText("Welder").performClick()
        assertEquals(2, chosen)
        compose.onNodeWithContentDescription("Trade, Welder").assertExists()
        compose.onNodeWithText("Mason").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h760dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes
    fun `a long list ends in the middle of a line, so that one sees that it goes on`() {
        val options = List(16) { PickerOption(it, "Place $it") }
        compose.setContent { XirfadNetTheme { Picker("Where", options, 0, {}) } }
        compose.onNodeWithContentDescription("Where, Place 0").performClick()
        val lines = options.flatMap { compose.onAllNodesWithText(it.label).fetchSemanticsNodes() }.map { it.boundsInRoot.height }
        assertTrue("$lines", lines.last { it > 0 } in 12f..36f)
    }

    @Test
    @Config(qualifiers = "w360dp-h760dp")
    fun `the cross of a long form goes up with it and never lies over a field`() {
        compose.setContent { XirfadNetTheme { XnSheet("Report", {}) { repeat(20) { Text("Line $it", Modifier.height(60.dp)) } } } }
        compose.onNodeWithContentDescription("Close").assertIsDisplayed()
        compose.onNodeWithText("Line 19").performScrollTo()
        compose.onNodeWithContentDescription("Close").assertIsNotDisplayed()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes
    fun `a hint that is longer than its field does not make it higher`() {
        compose.setContent {
            XirfadNetTheme { FormField("", {}, R.string.fields_newPassword, Modifier.width(120.dp).testTag("field"), showLabel = false) }
        }
        compose.onNodeWithTag("field").assertHeightIsEqualTo(48.dp)
    }

    @Test fun `a menu says which entry is chosen and is as wide as on the website`() {
        compose.setContent {
            XirfadNetTheme {
                Box {
                    XnMenu(true, {}) {
                        XnMenuItem("Yes", {}, selected = true)
                        XnMenuItem("No", {}, selected = false)
                        XnMenuItem("Edit", {})
                    }
                }
            }
        }
        compose.onNodeWithText("Yes").assertIsSelected()
        compose.onNodeWithText("No").assertIsNotSelected()
        compose.onNodeWithText("Edit").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
        val bounds = compose.onNodeWithText("Edit").getBoundsInRoot()
        assertTrue("${bounds.right - bounds.left}", bounds.right - bounds.left >= 192.dp)
    }

    @Test fun `a field is filled through its tag and reads its label`() {
        var name by mutableStateOf("")
        compose.setContent { XirfadNetTheme { FormField(name, { name = it }, R.string.fields_fullName, Modifier.testTag("name"), required = true) } }
        compose.onNodeWithTag("name").performTextInput("Amina")
        assertEquals("Amina", name)
        compose.onNodeWithText("Full name", substring = true).assertExists()
    }

    @Test fun `the keyboard helps with ordinary text, and leaves addresses and passwords as they are typed`() {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            XirfadNetTheme {
                Column {
                    FormField("", {}, R.string.fields_bio, Modifier.testTag("about"), singleLine = false)
                    FormField("", {}, R.string.fields_fullName, Modifier.testTag("name"), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words))
                    FormField("", {}, R.string.fields_email, Modifier.testTag("e-mail"), keyboardType = KeyboardType.Email)
                    FormField("", {}, R.string.fields_password, Modifier.testTag("password"), password = true, keyboardType = KeyboardType.Password)
                }
            }
        }
        fun help(field: String): Int {
            compose.onNodeWithTag(field).performClick()
            val asked = EditorInfo()
            compose.runOnIdle { view.onCreateInputConnection(asked) }
            return asked.inputType and (TYPE_TEXT_FLAG_CAP_SENTENCES or TYPE_TEXT_FLAG_CAP_WORDS or TYPE_TEXT_FLAG_AUTO_CORRECT)
        }
        assertEquals("a sentence begins with a capital letter", TYPE_TEXT_FLAG_CAP_SENTENCES or TYPE_TEXT_FLAG_AUTO_CORRECT, help("about"))
        assertEquals("and every part of a name", TYPE_TEXT_FLAG_CAP_WORDS or TYPE_TEXT_FLAG_AUTO_CORRECT, help("name"))
        for (field in listOf("e-mail", "password")) assertEquals(field, 0, help(field))
    }

    @Test fun `what opens over a page ends the typing there, or else the keyboard would come back over it`() {
        var over by mutableStateOf("")
        compose.setContent {
            XirfadNetTheme {
                Column {
                    FormField("", {}, R.string.fields_bio, Modifier.testTag("field"))
                    Picker("Trade", listOf(PickerOption(1, "Mason")), 1, {})
                    DateField("", R.string.jobForm_startDate) {}
                    FileField(R.string.fields_registrationDoc, null, {})
                    AvatarCard(null, ProfileEditState(), {})
                }
                if (over == "dialog") ConfirmDialog("Delete?", "", "Delete", {}, {})
                if (over == "sheet") XnSheet("Report", {}) {}
            }
        }
        fun typingUntil(what: String, open: () -> Unit) {
            compose.onNodeWithTag("field").performClick().assertIsFocused()
            open()
            compose.waitForIdle()
            assertFalse(what, compose.onNodeWithTag("field").fetchSemanticsNode().config[SemanticsProperties.Focused])
        }
        typingUntil("a list") { compose.onNodeWithContentDescription("Trade, Mason").performClick() }
        compose.onNodeWithText("Mason").performClick()
        typingUntil("the calendar") { compose.onNodeWithContentDescription("Start date", substring = true).performClick() }
        compose.onNodeWithText("Cancel").performClick()
        typingUntil("a question") { over = "dialog" }
        over = ""
        typingUntil("a sheet") { over = "sheet" }
        over = ""
        typingUntil("the phone's files") { compose.onNodeWithText("Choose a file").performClick() }
        typingUntil("the phone's pictures") { compose.onNodeWithText("Change photo").performClick() }
    }

    @Test fun `the keyboard leads to the end of what is in the next field, where it can be corrected`() {
        var phone by mutableStateOf("")
        compose.setContent {
            XirfadNetTheme {
                Column {
                    FormField("Ali", {}, R.string.fields_fullName, Modifier.testTag("name"))
                    FormField(phone, { phone = it }, R.string.fields_phone, Modifier.testTag("phone"))
                    FormField("+253 77 22 22 22", {}, R.string.fields_whatsapp, Modifier.testTag("whatsapp"))
                }
            }
        }
        fun cursor(field: String) = compose.onNodeWithTag(field).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        phone = "+253 77 11 11 11" // comes from the server a little later
        compose.onNodeWithTag("name").performClick().performImeAction()
        compose.onNodeWithTag("phone").assertIsFocused()
        assertEquals(TextRange(phone.length), cursor("phone"))
        compose.onNodeWithTag("whatsapp").performTouchInput { click(Offset(16.dp.toPx(), centerY)) }
        assertEquals("a finger puts it where it wants", TextRange(0), cursor("whatsapp"))
    }

    @Test fun `sending a form ends the typing, or else the answer could be behind the keyboard`() {
        var sent = 0
        compose.setContent {
            XirfadNetTheme {
                Column {
                    FormField("", {}, R.string.fields_email, Modifier.testTag("email"), onDone = { sent++ })
                    FormField("", {}, R.string.fields_password, Modifier.testTag("password"), password = true, onDone = { sent++ })
                    XnButton("Send", { sent++ })
                }
            }
        }
        for (field in listOf("email", "password")) {
            compose.onNodeWithTag(field).performClick().assertIsFocused().performImeAction()
            compose.onNodeWithTag(field).assertIsNotFocused()
        }
        compose.onNodeWithTag("password").performClick()
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithTag("password").assertIsFocused() // this one belongs to the field
        compose.onNodeWithText("Send").performClick()
        compose.onNodeWithTag("password").assertIsNotFocused()
        assertEquals(3, sent)
    }

    @Test fun `a password can be typed and shown`() {
        var password by mutableStateOf("")
        compose.setContent { XirfadNetTheme { FormField(password, { password = it }, R.string.fields_password, Modifier.testTag("pw"), password = true) } }
        compose.onNodeWithTag("pw").performTextInput("secret12")
        compose.waitForIdle()
        assertEquals("secret12", password)
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithContentDescription("Hide password").assertExists()
    }

    @Test fun `tabs say which one is open`() {
        var tab by mutableIntStateOf(0)
        compose.setContent { XirfadNetTheme { UnderlineTabs(listOf(TabItem("Open", 3), TabItem("Closed")), tab, { tab = it }) } }
        compose.onNodeWithText("Closed").performClick()
        compose.onNodeWithText("Closed").assertIsSelected()
        assertEquals(1, tab)
    }

    @Test fun `the whole row of a switch or a check box can be tapped`() {
        var a by mutableStateOf(false)
        var b by mutableStateOf(false)
        compose.setContent {
            XirfadNetTheme {
                Column {
                    SwitchRow("Active", a, { a = it })
                    CheckRow(b, { b = it }) { Text("I agree") }
                }
            }
        }
        compose.onNodeWithText("Active").performClick().assertIsOn()
        compose.onNodeWithText("I agree").performClick().assertIsOn()
        assertEquals(true to true, a to b)
    }

    @Test fun `a confirmation stays open while its action runs`() {
        var busy by mutableStateOf(false)
        var confirmed = 0
        var dismissed = 0
        compose.setContent {
            XirfadNetTheme { ConfirmDialog("Delete?", "This cannot be undone.", "Delete", { confirmed++ }, { dismissed++ }, destructive = true, busy = busy) }
        }
        compose.onNodeWithText("Delete").performClick()
        busy = true
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
        busy = false
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(1 to 1, confirmed to dismissed)
    }

    @Test fun `a tap on an empty place of a sheet ends the typing`() {
        compose.setContent { XirfadNetTheme { XnSheet("Report", {}) { FormField("", {}, R.string.fields_bio, Modifier.testTag("field")) } } }
        compose.onNodeWithTag("field").performClick().assertIsFocused()
        compose.onNodeWithText("Report").performClick()
        compose.onNodeWithTag("field").assertIsNotFocused()
    }

    @Test fun `a sheet slides away with its close button`() {
        var open by mutableStateOf(true)
        compose.setContent { XirfadNetTheme { if (open) XnSheet("Report", { open = false }) { Text("Reason") } } }
        compose.onNodeWithText("Reason").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
        assertEquals(false, open)
        compose.onNodeWithText("Reason").assertDoesNotExist()
    }

    @Test fun `the words of a user are read in their own direction, on the side where the page starts`() {
        compose.setContent {
            XirfadNetTheme {
                Column {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { UserText("Roof repair.", TextStyle()) }
                    UserText("Painting.", TextStyle())
                }
            }
        }
        val inArabic = compose.onNodeWithText("Roof repair.").textStyle()
        assertEquals(TextDirection.Content, inArabic.textDirection)
        assertEquals(TextAlign.Right, inArabic.textAlign)
        assertEquals(TextAlign.Left, compose.onNodeWithText("Painting.").textStyle().textAlign)
    }

    @Test fun `short dates have the day and the short month`() {
        assertEquals("9 Dec", Formatters.shortDate("2026-12-09", AppLanguage.EN))
        assertEquals("9 déc.", Formatters.shortDate("2026-12-09", AppLanguage.FR))
        assertEquals("", Formatters.shortDate(null, AppLanguage.FR))
    }

    @Test fun `parts are joined with a middle dot and empty ones left out`() {
        assertEquals("Balbala · 2 workers", dotted("Balbala", "", null, "2 workers"))
    }

    /** A password field of a page that gives back what was typed only when the test says so. */
    private inner class LatePage {
        val told = mutableListOf<String>()
        var value by mutableStateOf("")

        @Composable
        fun Field() = XirfadNetTheme {
            FormField(value, { told += it }, R.string.fields_password, Modifier.testTag("password"), password = true)
        }

        fun type(text: String) {
            compose.onNodeWithTag("password").performTextInput(text)
            compose.waitForIdle()
        }

        fun answer(text: String) {
            value = text
            compose.waitForIdle()
        }
    }

    @Test fun `no letter of a password is lost when it is typed faster than the page follows`() {
        val page = LatePage()
        compose.setContent { page.Field() }
        page.type("a")
        page.type("b")
        page.answer("a")
        page.type("c")
        page.answer("ab")
        page.answer("abc")
        page.type("d")
        assertEquals(listOf("a", "ab", "abc", "abcd"), page.told)
    }

    @Test fun `the page can empty its password field, and take a letter back`() {
        val page = LatePage()
        compose.setContent { page.Field() }
        page.type("ab")
        page.answer("ab")
        page.answer("")
        page.type("x")
        assertEquals("x", page.told.last())
        page.answer("x")
        page.answer("y")
        page.type("z")
        assertEquals("yz", page.told.last())
    }

    @Test fun `a password that comes back with the page after Android has closed the app is known to the new page`() {
        val pages = mutableListOf<LatePage>()
        val tester = StateRestorationTester(compose)
        tester.setContent { remember { LatePage().also { pages += it } }.Field() }
        pages.last().type("ab")
        pages.last().answer("ab")
        tester.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(2, pages.size)
        assertEquals(listOf("ab"), pages.last().told)
    }
}
