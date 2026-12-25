package com.xirfadnet.app.data

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xirfadnet.app.data.model.SavedTender
import com.xirfadnet.app.data.prefs.PreferencesRepository
import com.xirfadnet.app.data.prefs.SettingsFile
import com.xirfadnet.app.data.prefs.ThemeMode
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.data.tenders.SavedTendersStore
import com.xirfadnet.app.testing.FullPhone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsFilesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** For example because the phone went off while the file was written. */
    private fun damage(name: String) = context.preferencesDataStoreFile(name).run {
        parentFile?.mkdirs()
        writeText("?!")
    }

    @Test fun `a damaged settings file counts as empty and is written anew`(): Unit = runBlocking {
        damage("settings")
        val settings = PreferencesRepository(context)
        assertEquals(ThemeMode.System, settings.theme.first())
        settings.setTheme(ThemeMode.Dark)
        assertEquals(ThemeMode.Dark, settings.theme.first())
    }

    @Test fun `on a phone without any room left the settings are not kept, and the app goes on`(): Unit = runBlocking {
        val settings = PreferencesRepository(SettingsFile(FullPhone()))
        settings.setTheme(ThemeMode.Dark)
        assertEquals(ThemeMode.System, settings.theme.first())
    }

    @Test fun `a damaged file with private links counts as empty and is written anew`(): Unit = runBlocking {
        damage("tender_links")
        val links = SavedTendersStore(context, SupabaseModule.json())
        assertEquals(emptyList<SavedTender>(), links.saved.first())
        links.save(SavedTender("t1", "key", "Roof repair", "2026-12-01T10:00:00Z"))
        assertEquals(listOf("key"), links.saved.first().map { it.token })
    }
}
