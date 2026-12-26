package com.xirfadnet.app.ui.admin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.R
import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.load.Pages
import com.xirfadnet.app.core.load.Topic
import com.xirfadnet.app.core.load.finish
import com.xirfadnet.app.core.phone.PhoneAccount
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.result.map
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.core.ui.kept
import com.xirfadnet.app.data.admin.AdminRepository
import com.xirfadnet.app.data.admin.UserFilter
import com.xirfadnet.app.data.admin.everything
import com.xirfadnet.app.data.model.AdminUser
import com.xirfadnet.app.data.model.AdminUserEdit
import com.xirfadnet.app.data.model.Role
import com.xirfadnet.app.data.model.with
import com.xirfadnet.app.ui.PageTools
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import javax.inject.Inject

/** Rules of CreateWorkerDialog, in its order. */
object CreateWorkerRules {
    private const val MIN_NAME = 2
    const val MIN_PASSWORD = 8

    fun error(fullName: String, phone: String, password: String): UiText? = when {
        fullName.trim().length < MIN_NAME -> UiText.Res(R.string.validation_required)
        PhoneAccount.normalize(phone) == null -> UiText.Res(R.string.validation_phone)
        password.length < MIN_PASSWORD -> UiText.Res(R.string.validation_passwordMin)
        else -> null
    }
}

/** A worker account the admin creates. The password is never kept on the phone. */
@Serializable
data class NewWorker(val name: String = "", val phone: String = "", @Transient val password: String = "")

/** A user, and what is being changed about them. */
@Serializable
data class EditedUser(val user: AdminUser, val edit: AdminUserEdit = AdminUserEdit.of(user))

/** Where a new password is set for a user. */
data class PasswordField(
    val text: String = "",
    val sending: Boolean = false,
    val error: UiText? = null,
    /** The last one was set. */
    val set: Boolean = false,
)

/** All users (Users.tsx). */
@HiltViewModel
class AdminUsersViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val tools: PageTools,
    private val repository: AdminRepository,
) : AdminViewModel(tools) {
    private val list = rows(
        chosen = handle.kept("filter", UserFilter()),
        topic = Topic.Users,
        id = AdminUser::id,
        saved = { filter -> copies.allUsers.takeIf { filter == UserFilter() } },
        belongs = { filter, user -> filter.role == null || filter.role == user.role },
    ) { filter, offset, limit -> repository.users(filter.search, filter.role, offset, limit) }
    val users: StateFlow<Pages<AdminUser>> = list.state
    val filter: StateFlow<UserFilter> = list.filter

    private val box = SearchBox(viewModelScope, list.filter.value.search) { text -> list.choose { it.copy(search = text) } }
    val query: StateFlow<String> = box.text

    val editing = SheetForm(this, handle, "edited", EditedUser.serializer())
    val creating = SheetForm(this, handle, "new", NewWorker.serializer())
    val csv = CsvExport(viewModelScope, messages::refused)

    private val _password = MutableStateFlow(PasswordField())
    val password: StateFlow<PasswordField> = _password.asStateFlow()

    fun refresh() = list.refresh()

    fun more() = list.more()

    fun query(text: String) = box.type(text)

    fun search() = box.search()

    fun role(role: Role?) = list.choose { it.copy(role = role) }

    fun toggleSuspended(user: AdminUser) = once(user.id) {
        val suspended = !user.isSuspended
        list.change(user, { it.copy(isSuspended = suspended) }) { repository.setSuspended(user.id, suspended) }
            .tell(UiText.Res(if (suspended) R.string.admin_users_suspended else R.string.admin_users_unsuspended), Topic.Users, Topic.Profile)
    }

    fun delete(user: AdminUser) = once(user.id) {
        list.remove(user) { repository.deleteUser(user.id) }.tell(UiText.Res(R.string.admin_users_deleted), Topic.Users, Topic.Profile)
    }

    fun edit(user: AdminUser) {
        _password.value = PasswordField()
        editing.open(EditedUser(user))
    }

    fun save() = editing.send { (user, edit) ->
        list.change(user, { it.with(edit) }) { repository.saveUser(user, edit) }.told(UiText.Res(R.string.common_saved), Topic.Users, Topic.Profile)
    }

    fun password(text: String) {
        if (!_password.value.sending) _password.value = PasswordField(text)
    }

    /** Sets a new password for the user in the sheet. */
    fun setPassword() {
        val user = editing.state.value.form?.user ?: return
        val field = _password.value
        if (field.sending) return
        if (field.text.length < CreateWorkerRules.MIN_PASSWORD) {
            _password.value = field.copy(error = UiText.Res(R.string.validation_passwordMin))
            return
        }
        _password.value = PasswordField(field.text, sending = true)
        finish {
            val result = repository.setPassword(user.id, field.text)
            if (editing.state.value.form?.user?.id == user.id) {
                _password.value = if (result is AppResult.Failure) PasswordField(field.text, error = result.error.message) else PasswordField(set = true)
            } else {
                messages.show(result, R.string.admin_users_passwordSet)
            }
        }
    }

    fun create(lang: AppLanguage) {
        val worker = creating.state.value.form ?: return
        val mistake = CreateWorkerRules.error(worker.name, worker.phone, worker.password)
        if (mistake != null) return creating.refuse(mistake)
        creating.send { (name, phone, password) ->
            repository.createWorker(name.trim(), phone, password, lang.code).told(UiText.Res(R.string.admin_users_workerCreated), Topic.Users, Topic.Profile)
        }
    }

    fun export(lang: AppLanguage) = csv.start {
        val filter = list.filter.value
        val names = tools.reference.data.first()
        ask {
            everything(AdminUser::id) { offset, limit -> repository.users(filter.search, filter.role, offset, limit) }.map { usersCsv(it, names, lang) }
        }
    }
}
