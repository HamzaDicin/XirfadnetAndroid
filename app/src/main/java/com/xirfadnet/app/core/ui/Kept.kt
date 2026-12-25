package com.xirfadnet.app.core.ui

import android.os.Bundle
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

private const val CONTENT = "content"
private val keptJson = Json { ignoreUnknownKeys = true }

/**
 * Something the user has chosen or typed on a page. It is still there when Android closes the app in the background
 * (often on a phone with little memory, for example while a photo is being picked) and opens it again. Not for passwords.
 */
inline fun <reified T : Any> SavedStateHandle.kept(key: String, start: T): MutableStateFlow<T> = kept(key, start, serializer())

fun <T : Any> SavedStateHandle.kept(key: String, start: T, serializer: KSerializer<T>): MutableStateFlow<T> {
    val before = get<Bundle>(key)?.getString(CONTENT)?.let { runCatching { keptJson.decodeFromString(serializer, it) }.getOrNull() }
    val current = MutableStateFlow(before ?: start)
    setSavedStateProvider(key) { Bundle().apply { putString(CONTENT, keptJson.encodeToString(serializer, current.value)) } }
    return current
}
