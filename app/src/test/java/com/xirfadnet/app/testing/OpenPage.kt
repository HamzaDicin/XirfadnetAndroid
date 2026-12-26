package com.xirfadnet.app.testing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.xirfadnet.app.core.ui.Toast
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.prefs.SettingsFile
import com.xirfadnet.app.data.supabase.SupabaseModule
import com.xirfadnet.app.data.tenders.SavedTendersStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import java.io.IOException

/** A page somebody has open: its [states] are followed and what it says is noted down until they leave it. */
class OpenPage<P : ViewModel>(private val test: TestScope, val model: P, messages: Flow<Toast>, vararg states: Flow<*>) {
    val said = mutableListOf<UiText>()
    private val screen = CoroutineScope(test.backgroundScope.coroutineContext + Job(test.backgroundScope.coroutineContext.job))

    init {
        states.forEach { state -> screen.launch { state.collect {} } }
        screen.launch { messages.collect { said += it.text } }
        test.runCurrent()
    }

    /** Another app is in front, or another page: this one is not shown, but still there. */
    fun hide() {
        screen.cancel()
        test.runCurrent()
    }

    /** The user goes back: the page is gone. */
    fun leave() {
        hide()
        ViewModelStore().apply { put("page", model) }.clear()
        test.runCurrent()
    }
}

/** The string resource of a message. */
fun UiText.id(): Int = (this as UiText.Res).id

/** Android has closed the app in the background and opens it again with what this page has kept. */
fun SavedStateHandle.reopened(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

/** Settings in memory instead of in a file. */
class MemoryPreferences : DataStore<Preferences> {
    private val current = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = current

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(current.value).also { current.value = it }
}

/** A phone that has no room left for anything. */
class FullPhone : DataStore<Preferences> {
    override val data: Flow<Preferences> = flowOf(emptyPreferences())

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = throw IOException("no space left on device")
}

/** The private links kept on this phone. */
fun savedTenders(phone: DataStore<Preferences> = MemoryPreferences()) = SavedTendersStore(SettingsFile(phone), SupabaseModule.json())
