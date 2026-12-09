package com.xirfadnet.app.core

import com.xirfadnet.app.R
import com.xirfadnet.app.core.validation.Validators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidatorsTest {
    @Test fun email() {
        assertNull(Validators.email("boss@example.com"))
        assertNull(Validators.email("  first.last+tag@sub.example.dj "))
        assertEquals(R.string.validation_required, Validators.email(" "))
        assertEquals(R.string.validation_email, Validators.email("nope"))
        assertEquals(R.string.validation_email, Validators.email("a@b"))
        assertEquals(R.string.validation_email, Validators.email("a..b@c.dj"))
        assertEquals(R.string.validation_tooLong, Validators.email("a".repeat(195) + "@x.com"))
    }

    @Test fun `contact phone uses the website pattern`() {
        assertNull(Validators.phone("+253 77 12 34 56"))
        assertNull(Validators.phone("77-12-34-56"))
        assertEquals(R.string.validation_phone, Validators.phone("12345"))
        assertEquals(R.string.validation_phone, Validators.phone("77.12.34.56"))
        assertEquals(R.string.validation_required, Validators.phone(""))
    }

    @Test fun `login phone must also normalise`() {
        assertNull(Validators.loginPhone("77 12 34 56"))
        assertEquals(R.string.validation_phone, Validators.loginPhone("123456"))
    }

    @Test fun password() {
        assertNull(Validators.password("12345678"))
        assertEquals(R.string.validation_passwordMin, Validators.password("1234567"))
        assertEquals(R.string.validation_required, Validators.password(""))
        assertNull(Validators.passwordConfirm("abcdefgh", "abcdefgh"))
        assertEquals(R.string.validation_passwordMatch, Validators.passwordConfirm("abcdefgh", "abcdefgx"))
    }

    @Test fun `names follow the SQL limits`() {
        assertNull(Validators.name("Ali"))
        assertEquals(R.string.validation_tooShort, Validators.name(" A "))
        assertEquals(R.string.validation_tooLong, Validators.name("x".repeat(121)))
        assertNull(Validators.name("x".repeat(160), max = Validators.COMPANY_MAX))
    }

    @Test fun `login field accepts a phone or an e-mail`() {
        assertNull(Validators.phoneOrEmail("77 12 34 56"))
        assertNull(Validators.phoneOrEmail("boss@example.com"))
        assertEquals(R.string.validation_phoneOrEmail, Validators.phoneOrEmail("bob"))
        assertEquals(R.string.validation_required, Validators.phoneOrEmail(""))
    }
}
