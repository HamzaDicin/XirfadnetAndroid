package com.xirfadnet.app

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.ui.AppViewModel
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** The language and the look the app opens in, with the real application and activity. */
@RunWith(RobolectricTestRunner::class)
class AppStartTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Forgets what AppCompat remembers for as long as the process lives: every test is the first start after installing. */
    @Before fun newProcess() {
        fun remembered(name: String) = AppCompatDelegate::class.java.getDeclaredField(name).apply { isAccessible = true }
        remembered("sIsFrameworkSyncChecked").setBoolean(null, false)
        for (name in listOf("sIsAutoStoreLocalesOptedIn", "sRequestedAppLocales", "sStoredAppLocales")) remembered(name).set(null, null)
    }

    @Test
    @Config(sdk = [31], qualifiers = "en")
    fun `up to Android 12 the chosen language is still there at the next start`() {
        // What AppCompat has kept since the user chose Arabic
        context.openFileOutput(APPCOMPAT_LANGUAGE_FILE, Context.MODE_PRIVATE).use {
            it.write("""<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><locales application_locales="ar" />""".toByteArray())
        }
        ActivityScenario.launch(MainActivity::class.java).use { start ->
            start.onActivity { assertEquals("ar", it.resources.configuration.locales[0].language) }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "en")
    fun `from Android 13 the app opens in French like the website, whatever the phone's language`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            assertEquals("fr", context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "fr")
    fun `from Android 13 a chosen language stays`() {
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags("ar")
        ActivityScenario.launch(MainActivity::class.java).use {
            assertEquals("ar", context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "fr-notnight")
    fun `the clock can be read when the app is dark and the phone is light, and the other way round`() {
        ActivityScenario.launch(MainActivity::class.java).use { start ->
            start.choose(ThemeMode.Dark)
            assertEquals("light symbols on the dark page", false, start.darkSymbols())
            start.choose(ThemeMode.Light)
            assertEquals("dark symbols on the light page", true, start.darkSymbols())
        }
    }

    /** Chooses a theme in the app and waits until it is there. */
    private fun ActivityScenario<MainActivity>.choose(theme: ThemeMode) {
        lateinit var app: AppViewModel
        onActivity { app = ViewModelProvider(it)[AppViewModel::class.java].apply { setTheme(theme) } }
        val until = System.nanoTime() + 5.seconds.inWholeNanoseconds
        while (app.theme.value != theme && System.nanoTime() < until) {
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(theme, app.theme.value)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ActivityScenario<MainActivity>.darkSymbols(): Boolean {
        var dark = false
        onActivity { dark = WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars }
        return dark
    }

    private companion object {
        const val APPCOMPAT_LANGUAGE_FILE = "androidx.appcompat.app.AppCompatDelegate.application_locales_record_file"
    }
}
