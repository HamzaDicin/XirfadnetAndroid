package com.xirfadnet.app.core.result

import com.xirfadnet.app.core.ui.UiText
import kotlin.coroutines.cancellation.CancellationException

/** Outcome of a data operation: a value, or a failure already mapped to a message for the user. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

/** A failure the UI can show: the translated message and, for logs and tests, its kind. */
data class AppError(val kind: ErrorKind, val message: UiText)

inline fun <T> AppResult<T>.onSuccess(block: (T) -> Unit): AppResult<T> {
    if (this is AppResult.Success) block(value)
    return this
}

inline fun <T> AppResult<T>.onFailure(block: (AppError) -> Unit): AppResult<T> {
    if (this is AppResult.Failure) block(error)
    return this
}

inline fun <T, R> AppResult<T>.map(change: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(change(value))
    is AppResult.Failure -> this
}

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.value

/** For one row: none means that it does not exist, or that this user may not see it. */
fun <T : Any> AppResult<T?>.orNotFound(): AppResult<T> = when (this) {
    is AppResult.Success -> value?.let { AppResult.Success(it) }
        ?: AppResult.Failure(AppError(ErrorKind.NotFound, UiText.Res(ErrorMapper.messageRes(ErrorKind.NotFound))))
    is AppResult.Failure -> this
}

/** Runs [block] and maps any exception (except cancellation) to an [AppError]. */
suspend fun <T> runCatchingApp(mapper: (Throwable) -> AppError, block: suspend () -> T): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        AppResult.Failure(mapper(e))
    }
