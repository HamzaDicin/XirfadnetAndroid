package com.xirfadnet.app.core.load

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Does what the user has asked for to its end, even when they leave the page before the server has answered: on a slow
 * connection that happens often, and the page would take the request with it.
 */
fun ViewModel.finish(block: suspend () -> Unit): Job = viewModelScope.launch { withContext(NonCancellable) { block() } }
