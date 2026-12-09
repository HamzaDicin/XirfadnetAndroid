@file:Suppress("SpreadOperator") // Android string formatting takes varargs

package com.xirfadnet.app.core.ui

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

/** Text that is resolved against resources at display time, so it follows language changes. */
sealed interface UiText {
    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plural(@param:PluralsRes val id: Int, val count: Int, val args: List<Any> = emptyList()) : UiText
    data class Raw(val value: String) : UiText

    /** Arguments that are themselves [UiText] (a translated status name) are resolved first. */
    fun resolve(context: Context): String = when (this) {
        is Res -> if (args.isEmpty()) context.getString(id) else context.getString(id, *resolved(args, context))
        is Plural -> context.resources.getQuantityString(id, count, *resolved(args, context))
        is Raw -> value
    }
}

private fun resolved(args: List<Any>, context: Context): Array<Any> = args.map { (it as? UiText)?.resolve(context) ?: it }.toTypedArray()

fun uiText(@StringRes id: Int): UiText = UiText.Res(id)

@Composable
@ReadOnlyComposable
fun UiText.asString(): String = when (this) {
    is UiText.Res -> if (args.isEmpty()) stringResource(id) else stringResource(id, *resolved(args, LocalContext.current))
    is UiText.Plural -> pluralStringResource(id, count, *resolved(args, LocalContext.current))
    is UiText.Raw -> value
}

@Composable
fun UiText.asStringNonReadOnly(): String = resolve(LocalContext.current)
