package com.xirfadnet.app.ui.messages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What starting a chat gives: the conversation to open, or the reason it was refused. */
sealed interface StartChatResult {
    data class Opened(val conversationId: String) : StartChatResult
    data class Refused(val text: UiText) : StartChatResult
}

/** get_or_create_conversation(p_other, p_job), shared by job detail, worker detail, my applications and applicants. */
@HiltViewModel
class StartChatViewModel @Inject constructor(private val messaging: MessagingRepository) : ViewModel() {
    private val _opening = MutableStateFlow<ChatWith?>(null)

    /** The conversation that is being opened. */
    val opening: StateFlow<ChatWith?> = _opening.asStateFlow()
    private val _results = MutableSharedFlow<StartChatResult>(extraBufferCapacity = 1)
    val results: SharedFlow<StartChatResult> = _results.asSharedFlow()

    fun start(otherUserId: String, jobId: String?) {
        if (_opening.value != null) return
        _opening.value = ChatWith(otherUserId, jobId)
        viewModelScope.launch {
            val result = when (val r = messaging.open(otherUserId, jobId)) {
                is AppResult.Success -> StartChatResult.Opened(r.value)
                is AppResult.Failure -> StartChatResult.Refused(r.error.message)
            }
            _opening.value = null
            _results.emit(result)
        }
    }
}

/** Somebody to write to, about a job or not. */
data class ChatWith(val userId: String, val jobId: String?)

/** Handle given to screens: [start] opens the chat through the navigation callbacks. */
@Stable
class StartChat(private val opening: ChatWith?, val start: (otherUserId: String, jobId: String?) -> Unit) {
    val busy: Boolean get() = opening != null

    /** Whether it is this conversation that is being opened: in a list only its button turns. */
    fun opens(otherUserId: String, jobId: String?) = opening == ChatWith(otherUserId, jobId)
}

@Composable
fun rememberStartChat(nav: Navigator): StartChat {
    val viewModel: StartChatViewModel = hiltViewModel(key = "start-chat")
    val opening by viewModel.opening.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.results.collect {
            when (it) {
                is StartChatResult.Opened -> nav.open(ChatRoute(it.conversationId))
                is StartChatResult.Refused -> nav.say(it.text.resolve(context), done = false)
            }
        }
    }
    return StartChat(opening, viewModel::start)
}
