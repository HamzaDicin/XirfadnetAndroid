package com.xirfadnet.app.data.prefs

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import java.io.IOException

/**
 * A small file with settings. Whatever is wrong with it, the app goes on: a damaged file counts as empty, and on a phone
 * without any room left the settings are just not kept.
 */
class SettingsFile internal constructor(private val file: DataStore<Preferences>) {
    /** There may only be one for each [name]. */
    constructor(context: Context, name: String) : this(
        PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) { context.preferencesDataStoreFile(name) },
    )

    val data: Flow<Preferences> = file.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    suspend fun edit(change: (MutablePreferences) -> Unit) {
        try {
            file.edit { change(it) }
        } catch (e: IOException) {
            Log.w("SettingsFile", "not saved", e)
        }
    }
}
