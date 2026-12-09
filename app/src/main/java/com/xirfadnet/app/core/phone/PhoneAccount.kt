package com.xirfadnet.app.core.phone

/**
 * Port of the website's src/lib/phoneAccount.ts. Worker accounts log in with a phone number:
 * Supabase Auth still needs an address, so each number maps to an internal login address that
 * is never shown to anyone. Keep these values identical to the website and the Edge Function.
 */
object PhoneAccount {
    private const val LOGIN_PREFIX = "hamzamoud084+w"
    private const val LOGIN_DOMAIN = "gmail.com"
    private const val DJIBOUTI_CODE = "253"
    private const val LOCAL_LENGTH = 8
    private const val MIN_LENGTH = 9
    private const val MAX_LENGTH = 15
    private val SEPARATORS = Regex("""[\s.\-()]""")
    private val DIGITS = Regex("""^\d+$""")

    /** "77 12 34 56", "+253 77-12-34-56", "0025377123456" → "25377123456"; null when not a phone number. */
    fun normalize(input: String): String? {
        var s = input.trim().replace(SEPARATORS, "")
        if (s.startsWith("+")) s = s.substring(1) else if (s.startsWith("00")) s = s.substring(2)
        if (!DIGITS.matches(s)) return null
        if (s.length == LOCAL_LENGTH) s = DJIBOUTI_CODE + s
        return if (s.length in MIN_LENGTH..MAX_LENGTH) s else null
    }

    /** "25377123456" → "+253 77 12 34 56"; any other number → "+" followed by its digits. */
    fun format(digits: String): String {
        if (digits.startsWith(DJIBOUTI_CODE) && digits.length == DJIBOUTI_CODE.length + LOCAL_LENGTH) {
            return "+$DJIBOUTI_CODE " + digits.substring(DJIBOUTI_CODE.length).chunked(2).joinToString(" ")
        }
        return "+$digits"
    }

    fun loginEmail(digits: String): String = "$LOGIN_PREFIX$digits@$LOGIN_DOMAIN"

    fun isPhoneAccountEmail(email: String?): Boolean {
        val e = (email ?: "").lowercase()
        return e.startsWith(LOGIN_PREFIX) && e.endsWith("@$LOGIN_DOMAIN")
    }

    /** The formatted phone number behind a phone account's login address; null for e-mail accounts. */
    fun phoneOfAccount(email: String?): String? {
        if (!isPhoneAccountEmail(email)) return null
        val digits = email!!.lowercase().substring(LOGIN_PREFIX.length).substringBefore("@")
        return format(digits)
    }

    /** What the user should see as their login: the phone number, never the internal address. */
    fun displayLogin(email: String?): String? = phoneOfAccount(email) ?: email

    /** True when the login field holds a phone number rather than an e-mail address. */
    fun looksLikePhone(input: String): Boolean = !input.contains('@') && normalize(input) != null
}
