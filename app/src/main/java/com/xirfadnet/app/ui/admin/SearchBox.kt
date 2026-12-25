package com.xirfadnet.app.ui.admin

import com.xirfadnet.app.ui.jobs.SEARCH_DEBOUNCE_MS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The text of a search box. It is looked for when nothing was typed for a moment, or with the search key. */
@OptIn(FlowPreview::class)
class SearchBox(scope: CoroutineScope, start: String, private val look: (String) -> Unit) {
    private val _text = MutableStateFlow(start)
    val text: StateFlow<String> = _text.asStateFlow()

    init {
        scope.launch { _text.drop(1).debounce(SEARCH_DEBOUNCE_MS).collect { search() } }
    }

    fun type(text: String) {
        _text.value = text
    }

    fun search() = look(_text.value.trim())
}
