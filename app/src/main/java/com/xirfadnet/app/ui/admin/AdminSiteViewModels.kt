package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.xirfadnet.app.R
import com.xirfadnet.app.core.load.Loaded
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.result.onFailure
import com.xirfadnet.app.core.result.onSuccess
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.model.NamedEdit
import com.xirfadnet.app.data.model.NamedRow
import com.xirfadnet.app.data.model.NamedTable
import com.xirfadnet.app.data.model.SiteSettings
import com.xirfadnet.app.ui.PageTools
import com.xirfadnet.app.ui.navigation.AdminNamedRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import javax.inject.Inject

/** NamedManager.tsx save(): every shown name is required (Somali is kept as it is, see README). */
object NamedRules {
    fun valid(e: NamedEdit): Boolean = listOf(e.nameFr, e.nameEn, e.nameAr).all { it.isNotBlank() }

    /** A new row starts active, last in the list, with the website's default icon / region. */
    fun new(count: Int) = NamedEdit(sortOrder = (count + 1).toString())
}

private fun NamedRow.with(edit: NamedEdit) = copy(
    nameFr = edit.nameFr.trim(), nameEn = edit.nameEn.trim(), nameAr = edit.nameAr.trim(), icon = edit.icon, region = edit.region,
    isActive = edit.isActive, sortOrder = edit.sortOrder.trim().toIntOrNull() ?: 0,
)

/** The trades or the places (NamedManager.tsx). */
@HiltViewModel
class AdminNamedViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    val table: NamedTable = handle.toRoute<AdminNamedRoute>().table
    private val list = load(saved = copies.named(table)) { repository.named(table) }
    val rows: StateFlow<Loaded<List<NamedRow>>> = list.state
    val editing = SheetForm(this, handle, "edited", NamedEdit.serializer())

    fun refresh() = list.refresh()

    fun toggle(row: NamedRow) = once(row.id.toString()) {
        val active = !row.isActive
        list.change({ rows -> rows.map { if (it.id == row.id) it.copy(isActive = active) else it } }) { repository.setNamedActive(table, row.id, active) }
            .onSuccess { changed() }.onFailure { messages.refused(it.message) }
    }

    fun add() = editing.open(NamedRules.new(rows.value.value?.size ?: 0))

    fun edit(row: NamedRow) = editing.open(NamedEdit.of(row))

    fun save() {
        val form = editing.state.value.form ?: return
        if (!NamedRules.valid(form)) return editing.refuse(UiText.Res(R.string.app_adminNamesRequired))
        editing.send { edit ->
            list.change({ rows -> rows.map { if (it.id == edit.id) it.with(edit) else it } }) { repository.saveNamed(table, edit) }
                .told(UiText.Res(R.string.common_saved))
                .onSuccess { changed() }
        }
    }

    /** The select boxes of the whole app show the trades and places: they are loaded again as well. */
    private suspend fun changed() {
        list.refresh()
        tools.reference.refresh()
    }
}

data class SettingsState(
    /** Null until the settings are there. */
    val form: SiteSettings? = null,
    /** Something is typed that is not saved. */
    val changed: Boolean = false,
    val saving: Boolean = false,
)

/** These settings as somebody has changed them, over those that are on the server [now]; [before] is what they were typed over. */
private fun SiteSettings.rebased(before: SiteSettings, now: SiteSettings): SiteSettings {
    fun <V> of(field: (SiteSettings) -> V): V = field(if (field(this) == field(before)) now else this)
    return SiteSettings(
        contactEmail = of { it.contactEmail }, contactPhone = of { it.contactPhone }, contactWhatsapp = of { it.contactWhatsapp },
        address = of { it.address }, announcementEnabled = of { it.announcementEnabled }, announcementFr = of { it.announcementFr },
        announcementEn = of { it.announcementEn }, announcementAr = of { it.announcementAr },
        requireJobApproval = of { it.requireJobApproval }, requireTenderApproval = of { it.requireTenderApproval },
    )
}

/** The settings of the site (SiteSettingsPage.tsx). What is typed stays until it is saved, whatever is loaded meanwhile. */
@HiltViewModel
class AdminSettingsViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    /** What is typed, and the settings it was typed over (null until they are known). */
    @Serializable
    private data class Typed(val form: SiteSettings = SiteSettings(), val before: SiteSettings? = null)

    private val typed = handle.kept("form", Typed(), Typed.serializer())
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private val server = load { repository.settings() }
    val loaded: StateFlow<Loaded<SiteSettings>> = server.state

    init {
        show()
        viewModelScope.launch { server.state.mapNotNull { it.value }.distinctUntilChanged().collect(::follow) }
    }

    fun refresh() = server.refresh()

    /** The form shows the settings as they are [now], but for what was changed in it. */
    private fun follow(now: SiteSettings) {
        typed.update { Typed(if (it.before == null) now else it.form.rebased(it.before, now), now) }
        show()
    }

    private fun show() {
        val (form, before) = typed.value
        if (before != null) _state.update { it.copy(form = form, changed = form != before) }
    }

    fun edit(change: (SiteSettings) -> SiteSettings) {
        typed.update { it.copy(form = change(it.form)) }
        show()
    }

    /** The banner and the contact page follow at once. */
    fun save() {
        val (form, before) = typed.value
        if (before == null || _state.value.saving) return
        _state.update { it.copy(saving = true) }
        finish {
            val result = repository.saveSettings(form, before).onSuccess {
                typed.update { it.copy(before = form) } // something else may be typed by now
                server.update { form.rebased(before, it) }
            }
            _state.update { it.copy(saving = false) }
            messages.show(result, R.string.common_saved)
            result.onSuccess { tools.reference.refresh() }
        }
    }
}
