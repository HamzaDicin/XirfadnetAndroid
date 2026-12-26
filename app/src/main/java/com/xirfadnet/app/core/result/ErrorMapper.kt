package com.xirfadnet.app.core.result

import com.xirfadnet.app.R
import com.xirfadnet.app.core.ui.UiText

enum class ErrorKind {
    InvalidCredentials, PhoneTaken, InvalidPhone, WeakPassword, InvalidName, RateLimited, EmailTaken,
    EmailNotConfirmed, JobNotOpen, ReviewNotAllowed, Suspended, InvalidParticipants, AdminOwnerOnly,
    CannotDeleteSelf, TenderNotOpen, OwnTender, TenderRateLimited, Spam, Duplicate, Forbidden,
    FileTooLarge, FileType, NotFound, Network,

    /** The file the user has chosen is gone, or its app does not hand it out. */
    FileUnreadable,

    /** The server was reached, but it, or a gateway on the way, cannot answer at the moment. */
    Unavailable,
    Generic, ;

    /** Nothing was refused: the same may well succeed later. */
    val isTemporary: Boolean get() = this == Network || this == Unavailable
}

/**
 * Port of the website's errorMessage() (src/lib/utils.ts): the same server texts and codes
 * give the same translated message. [message] is the server's text, [code] its error or SQL code.
 */
object ErrorMapper {
    @Suppress("CyclomaticComplexMethod", "ComplexCondition")
    fun kind(message: String?, code: String? = null): ErrorKind {
        val m = (message ?: "").lowercase()
        val c = code?.lowercase()
        return when {
            m.contains("invalid login credentials") || c == "invalid_credentials" -> ErrorKind.InvalidCredentials
            m == "phone_taken" -> ErrorKind.PhoneTaken
            m == "invalid_phone" -> ErrorKind.InvalidPhone
            m == "weak_password" || c == "weak_password" -> ErrorKind.WeakPassword
            m == "invalid_name" -> ErrorKind.InvalidName
            m == "rate_limited" -> ErrorKind.RateLimited
            m.contains("already registered") || m.contains("already been registered") ||
                c == "user_already_exists" || c == "email_exists" -> ErrorKind.EmailTaken
            m.contains("email not confirmed") || c == "email_not_confirmed" -> ErrorKind.EmailNotConfirmed
            m.contains("password should") || m.contains("weak password") -> ErrorKind.WeakPassword
            m.contains("rate limit") || m.contains("too many") || c == "over_email_send_rate_limit" ||
                c == "over_request_rate_limit" -> ErrorKind.RateLimited
            m.contains("job_not_open") -> ErrorKind.JobNotOpen
            m.contains("review_not_allowed") -> ErrorKind.ReviewNotAllowed
            m.contains("account_suspended") -> ErrorKind.Suspended
            m.contains("invalid_participants") -> ErrorKind.InvalidParticipants
            m.contains("admin_owner_only") -> ErrorKind.AdminOwnerOnly
            m.contains("cannot_delete_self") -> ErrorKind.CannotDeleteSelf
            m.contains("tender_not_open") -> ErrorKind.TenderNotOpen
            m.contains("own_tender") -> ErrorKind.OwnTender
            m.contains("tender_rate_limited") -> ErrorKind.TenderRateLimited
            m.contains("spam_detected") -> ErrorKind.Spam
            c == "23505" || m.contains("duplicate key") -> ErrorKind.Duplicate
            c == "42501" || m.contains("row-level security") || m.contains("permission denied") ||
                m.contains("forbidden") -> ErrorKind.Forbidden
            m.contains("payload too large") || m.contains("exceeded the maximum") -> ErrorKind.FileTooLarge
            m.contains("mime type") || m.contains("invalid_mime") -> ErrorKind.FileType
            m.contains("failed to fetch") || m.contains("network") || m.contains("unable to resolve host") ||
                m.contains("timeout") || m.contains("timed out") || m.contains("failed to connect") -> ErrorKind.Network
            else -> ErrorKind.Generic
        }
    }

    @Suppress("CyclomaticComplexMethod")
    fun messageRes(kind: ErrorKind): Int = when (kind) {
        ErrorKind.InvalidCredentials -> R.string.errors_invalidCredentials
        ErrorKind.PhoneTaken -> R.string.errors_phoneTaken
        ErrorKind.InvalidPhone -> R.string.validation_phone
        ErrorKind.WeakPassword -> R.string.errors_weakPassword
        ErrorKind.InvalidName -> R.string.validation_required
        ErrorKind.RateLimited -> R.string.errors_rateLimited
        ErrorKind.EmailTaken -> R.string.errors_emailTaken
        ErrorKind.EmailNotConfirmed -> R.string.errors_emailNotConfirmed
        ErrorKind.JobNotOpen -> R.string.errors_jobNotOpen
        ErrorKind.ReviewNotAllowed -> R.string.errors_reviewNotAllowed
        ErrorKind.Suspended -> R.string.errors_suspended
        ErrorKind.InvalidParticipants -> R.string.errors_invalidParticipants
        ErrorKind.AdminOwnerOnly -> R.string.errors_adminOwnerOnly
        ErrorKind.CannotDeleteSelf -> R.string.errors_cannotDeleteSelf
        ErrorKind.TenderNotOpen -> R.string.errors_tenderNotOpen
        ErrorKind.OwnTender -> R.string.errors_ownTender
        ErrorKind.TenderRateLimited -> R.string.errors_tenderRateLimited
        ErrorKind.Spam -> R.string.errors_generic
        ErrorKind.Duplicate -> R.string.errors_duplicate
        ErrorKind.Forbidden -> R.string.errors_forbidden
        ErrorKind.FileTooLarge -> R.string.errors_fileTooLarge
        ErrorKind.FileType -> R.string.errors_fileType
        ErrorKind.FileUnreadable -> R.string.app_fileUnreadable
        ErrorKind.NotFound -> R.string.notFound_title
        ErrorKind.Network -> R.string.errors_network
        ErrorKind.Unavailable -> R.string.errors_generic
        ErrorKind.Generic -> R.string.errors_generic
    }

    fun error(message: String?, code: String? = null): AppError = kind(message, code).toError()
}

/** An error of this kind, with its message. */
fun ErrorKind.toError() = AppError(this, UiText.Res(ErrorMapper.messageRes(this)))
