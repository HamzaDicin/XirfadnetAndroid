package com.xirfadnet.app.core

import com.xirfadnet.app.core.phone.PhoneAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAccountTest {
    @Test fun `local Djibouti numbers get the country code`() {
        assertEquals("25377123456", PhoneAccount.normalize("77 12 34 56"))
        assertEquals("25377123456", PhoneAccount.normalize("77-12-34-56"))
        assertEquals("25377123456", PhoneAccount.normalize("77.12.34.56"))
        assertEquals("25377123456", PhoneAccount.normalize("(77) 123456"))
    }

    @Test fun `international prefixes are removed`() {
        assertEquals("25377123456", PhoneAccount.normalize("+253 77 12 34 56"))
        assertEquals("25377123456", PhoneAccount.normalize("0025377123456"))
        assertEquals("33612345678", PhoneAccount.normalize("+33 6 12 34 56 78"))
    }

    @Test fun `invalid input gives null`() {
        assertNull(PhoneAccount.normalize(""))
        assertNull(PhoneAccount.normalize("abc"))
        assertNull(PhoneAccount.normalize("1234567"))
        assertNull(PhoneAccount.normalize("1234567890123456"))
        assertNull(PhoneAccount.normalize("++25377123456"))
        assertNull(PhoneAccount.normalize("user@example.com"))
    }

    @Test fun `length bounds are 9 to 15 digits`() {
        assertEquals("123456789", PhoneAccount.normalize("123456789"))
        assertEquals("123456789012345", PhoneAccount.normalize("123456789012345"))
    }

    @Test fun `formats Djibouti numbers in pairs and others with a plus`() {
        assertEquals("+253 77 12 34 56", PhoneAccount.format("25377123456"))
        assertEquals("+33612345678", PhoneAccount.format("33612345678"))
    }

    @Test fun `login address round trip never exposes the internal address`() {
        val email = PhoneAccount.loginEmail("25377123456")
        assertTrue(PhoneAccount.isPhoneAccountEmail(email))
        assertTrue(PhoneAccount.isPhoneAccountEmail(email.uppercase()))
        assertEquals("+253 77 12 34 56", PhoneAccount.phoneOfAccount(email))
        assertEquals("+253 77 12 34 56", PhoneAccount.displayLogin(email))
        assertEquals("boss@example.com", PhoneAccount.displayLogin("boss@example.com"))
        assertNull(PhoneAccount.phoneOfAccount("boss@example.com"))
        assertFalse(PhoneAccount.isPhoneAccountEmail(null))
    }

    @Test fun `looksLikePhone separates phone numbers from e-mails`() {
        assertTrue(PhoneAccount.looksLikePhone("77 12 34 56"))
        assertFalse(PhoneAccount.looksLikePhone("77123456@x.dj"))
        assertFalse(PhoneAccount.looksLikePhone("boss@example.com"))
        assertFalse(PhoneAccount.looksLikePhone("12"))
    }
}
