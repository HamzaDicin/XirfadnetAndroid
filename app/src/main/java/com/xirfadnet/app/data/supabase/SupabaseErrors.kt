package com.xirfadnet.app.data.supabase

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.ErrorMapper
import com.xirfadnet.app.core.result.toError
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException

/** Turns any exception from Supabase, Ktor or the phone-account function into an [AppError]. */
fun Throwable.toAppError(): AppError {
    val error = sorted()
    return if (error.kind == ErrorKind.Generic && this is RestException && statusCode in CANNOT_ANSWER) ErrorKind.Unavailable.toError() else error
}

/** Answers without a decision: too slow, being restarted, too busy (Supabase's own codes and those of its gateway go up to 599). */
private val CANNOT_ANSWER = (502..599) + 408

private fun Throwable.sorted(): AppError = when (this) {
    is PhoneAccountException -> ErrorMapper.error(code)
    is AuthRestException -> ErrorMapper.error(listOfNotNull(error, description, message).joinToString(" "), errorCode?.value ?: error)
    is PostgrestRestException -> ErrorMapper.error(listOfNotNull(message, hint, details?.toString()).joinToString(" "), code)
    is RestException -> ErrorMapper.error(listOfNotNull(error, description, message).joinToString(" "), error)
    is HttpRequestException, is HttpRequestTimeoutException, is IOException -> ErrorMapper.error("network")
    else -> ErrorMapper.error(message)
}

/** An error code returned by the phone-account Edge Function ({"error": "phone_taken"}). */
class PhoneAccountException(val code: String) : Exception(code)
