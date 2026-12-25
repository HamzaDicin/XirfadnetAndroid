package com.xirfadnet.app.ui.messages

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.xirfadnet.app.core.result.AppResult
import com.xirfadnet.app.core.ui.UiText
import com.xirfadnet.app.data.messaging.MessagingRepository
import com.xirfadnet.app.ui.navigation.ChatRoute
import com.xirfadnet.app.ui.navigation.Navigator
import com.xirfadnet.app.ui.theme.Lucide
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What starting a chat gives: the conversation to open, or the reason it was refused. */
sealed interface StartChatResult {
    data class Opened(val conversationId: String) : StartChatResult
    data class Refused(val text: UiText) : StartChatResult
}

/** get_or_create_conversation(p_other, p_job), shared by job detail, worker detail, my applications and applicants. */
@HiltViewModel
class StartChatViewModel @Inject constructor(private val messaging: MessagingRepository) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _results = MutableSharedFlow<StartChatResult>(extraBufferCapacity = 1)
    val results: SharedFlow<StartChatResult> = _results.asSharedFlow()

    fun start(otherUserId: String, jobId: String?) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val result = when (val r = messaging.open(otherUserId, jobId)) {
                is AppResult.Success -> StartChatResult.Opened(r.value)
                is AppResult.Failure -> StartChatResult.Refused(r.error.message)
            }
            _busy.value = false
            _results.emit(result)
        }
    }
}

/** Handle given to screens: [start] opens the chat through the navigation callbacks. */
@Stable
class StartChat(val busy: Boolean, val start: (otherUserId: String, jobId: String?) -> Unit)

@Composable
fun rememberStartChat(onOpen: (String) -> Unit, onMessage: (String) -> Unit): StartChat {
    val viewModel: StartChatViewModel = hiltViewModel(key = "start-chat")
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.results.collect {
            when (it) {
                is StartChatResult.Opened -> onOpen(it.conversationId)
                is StartChatResult.Refused -> onMessage(it.text.resolve(context))
            }
        }
    }
    return StartChat(busy, viewModel::start)
}

@Composable
fun rememberStartChat(nav: Navigator): StartChat = rememberStartChat({ nav.open(ChatRoute(it)) }, nav::say)

/** Outlined "Message" button with the chat icon. */
@Composable
fun MessageButton(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp)) {
        Icon(Lucide.MessageCircle, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(label, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Label for the employer contact buttons. */
@Composable
fun messageEmployerLabel(): String = stringResource(com.xirfadnet.app.R.string.jobs_messageEmployer)
