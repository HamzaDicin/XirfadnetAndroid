package com.xirfadnet.app.core.ui

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.AppResult

/** State of something loaded once (a detail page, a home section). */
sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val error: AppError) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>

    val valueOrNull: T? get() = (this as? Ready)?.value
}

fun <T> AppResult<T>.toLoadable(): Loadable<T> = when (this) {
    is AppResult.Success -> Loadable.Ready(value)
    is AppResult.Failure -> Loadable.Failed(error)
}
