package com.xirfadnet.app.core

import com.xirfadnet.app.R
import com.xirfadnet.app.core.result.ErrorKind
import com.xirfadnet.app.core.result.ErrorMapper
import com.xirfadnet.app.core.ui.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorMapperTest {
    private fun k(message: String?, code: String? = null) = ErrorMapper.kind(message, code)

    @Test fun `auth messages`() {
        assertEquals(ErrorKind.InvalidCredentials, k("Invalid login credentials"))
        assertEquals(ErrorKind.InvalidCredentials, k(null, "invalid_credentials"))
        assertEquals(ErrorKind.EmailTaken, k("User already registered"))
        assertEquals(ErrorKind.EmailNotConfirmed, k("Email not confirmed"))
        assertEquals(ErrorKind.WeakPassword, k("Password should be at least 8 characters"))
        assertEquals(ErrorKind.RateLimited, k("For security purposes, too many requests"))
        assertEquals(ErrorKind.RateLimited, k("x", "over_email_send_rate_limit"))
    }

    @Test fun `phone-account function codes match exactly`() {
        assertEquals(ErrorKind.PhoneTaken, k("phone_taken"))
        assertEquals(ErrorKind.InvalidPhone, k("invalid_phone"))
        assertEquals(ErrorKind.WeakPassword, k("weak_password"))
        assertEquals(ErrorKind.InvalidName, k("invalid_name"))
        assertEquals(ErrorKind.RateLimited, k("rate_limited"))
    }

    @Test fun `database errors raised by the SQL functions`() {
        assertEquals(ErrorKind.JobNotOpen, k("P0001: job_not_open"))
        assertEquals(ErrorKind.ReviewNotAllowed, k("review_not_allowed"))
        assertEquals(ErrorKind.Suspended, k("account_suspended"))
        assertEquals(ErrorKind.InvalidParticipants, k("invalid_participants"))
        assertEquals(ErrorKind.AdminOwnerOnly, k("admin_owner_only"))
        assertEquals(ErrorKind.CannotDeleteSelf, k("cannot_delete_self"))
        assertEquals(ErrorKind.TenderNotOpen, k("tender_not_open"))
        assertEquals(ErrorKind.OwnTender, k("own_tender"))
        assertEquals(ErrorKind.TenderRateLimited, k("tender_rate_limited"))
        assertEquals(ErrorKind.Spam, k("spam_detected"))
    }

    @Test fun `postgres codes and permission errors`() {
        assertEquals(ErrorKind.Duplicate, k("whatever", "23505"))
        assertEquals(ErrorKind.Duplicate, k("duplicate key value violates unique constraint"))
        assertEquals(ErrorKind.Forbidden, k("x", "42501"))
        assertEquals(ErrorKind.Forbidden, k("new row violates row-level security policy"))
        assertEquals(ErrorKind.Forbidden, k("permission denied for table profiles"))
    }

    @Test fun `storage and network`() {
        assertEquals(ErrorKind.FileTooLarge, k("Payload too large"))
        assertEquals(ErrorKind.FileType, k("mime type image/gif is not supported"))
        assertEquals(ErrorKind.Network, k("network"))
        assertEquals(ErrorKind.Network, k("Unable to resolve host"))
        assertEquals(ErrorKind.Generic, k("something odd"))
        assertEquals(ErrorKind.Generic, k(null))
    }

    @Test fun `spam shows the generic message and phone errors the validation text`() {
        assertEquals(UiText.Res(R.string.errors_generic), ErrorMapper.error("spam_detected").message)
        assertEquals(UiText.Res(R.string.validation_phone), ErrorMapper.error("invalid_phone").message)
        assertEquals(UiText.Res(R.string.errors_phoneTaken), ErrorMapper.error("phone_taken").message)
    }
}
