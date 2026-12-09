package com.xirfadnet.app.data.supabase

import com.xirfadnet.app.core.result.AppError
import com.xirfadnet.app.core.result.ErrorMapper
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException

/** Turns any exception from Supabase, Ktor or the phone-account function into an [AppError]. */
fun Throwable.toAppError(): AppError = when (this) {
    is PhoneAccountException -> ErrorMapper.error(code)
    is AuthRestException -> ErrorMapper.error(listOfNotNull(error, description, message).joinToString(" "), errorCode?.value ?: error)
    is PostgrestRestException -> ErrorMapper.error(listOfNotNull(message, hint, details?.toString()).joinToString(" "), code)
    is RestException -> ErrorMapper.error(listOfNotNull(error, description, message).joinToString(" "), error)
    is HttpRequestException, is HttpRequestTimeoutException, is IOException -> ErrorMapper.error("network")
    else -> ErrorMapper.error(message)
}

/** An error code returned by the phone-account Edge Function ({"error": "phone_taken"}). */
class PhoneAccountException(val code: String) : Exception(code)
