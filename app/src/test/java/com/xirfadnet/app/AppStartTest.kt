package com.xirfadnet.app

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The language the app opens in, with the real application and activity. */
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

    private companion object {
        const val APPCOMPAT_LANGUAGE_FILE = "androidx.appcompat.app.AppCompatDelegate.application_locales_record_file"
    }
}
