package com.xirfadnet.app.core.validation

import com.xirfadnet.app.R
import com.xirfadnet.app.core.phone.PhoneAccount

/**
 * Field rules shared with the website (src/lib/validation.ts and the SQL check constraints).
 * Each function returns the message resource of the first problem, or null when the value is valid.
 */
@Suppress("TooManyFunctions") // one small function per form rule, mirroring validation.ts
object Validators {
    const val PASSWORD_MIN = 8
    const val NAME_MIN = 2
    const val NAME_MAX = 120
    const val COMPANY_MAX = 160
    const val EMAIL_MAX = 200

    private val EMAIL = Regex("""^(?!\.)(?!.*\.\.)([A-Za-z0-9_'+\-.]*)[A-Za-z0-9_+\-]@([A-Za-z0-9][A-Za-z0-9\-]*\.)+[A-Za-z]{2,}$""")
    private val PHONE = Regex("""^\+?[\d\s-]{6,20}$""")

    fun required(value: String): Int? = if (value.isBlank()) R.string.validation_required else null

    fun email(value: String): Int? {
        val v = value.trim()
        return when {
            v.isEmpty() -> R.string.validation_required
            v.length > EMAIL_MAX -> R.string.validation_tooLong
            !EMAIL.matches(v) -> R.string.validation_email
            else -> null
        }
    }

    fun isEmail(value: String): Boolean = EMAIL.matches(value.trim())

    /** Contact phone, same pattern as the website's phoneSchema. */
    fun phone(value: String): Int? {
        val v = value.trim()
        return when {
            v.isEmpty() -> R.string.validation_required
            !PHONE.matches(v) -> R.string.validation_phone
            else -> null
        }
    }

    /** Optional phone (WhatsApp, contact form): empty is fine, otherwise the same pattern. */
    fun optionalPhone(value: String): Int? = if (value.isBlank()) null else phone(value)

    /** Trimmed length between [min] (0 = optional) and [max]. */
    fun text(value: String, min: Int, max: Int): Int? {
        val v = value.trim()
        return when {
            min > 0 && v.isEmpty() -> R.string.validation_required
            v.length < min -> R.string.validation_tooShort
            v.length > max -> R.string.validation_tooLong
            else -> null
        }
    }

    /** Required whole number in [min]..[max], as requiredInt() on the website. */
    fun requiredInt(value: String, min: Long, max: Long): Int? =
        if (value.isBlank()) R.string.validation_required else optionalInt(value, min, max)

    /** Optional whole number in [min]..[max] ("" is allowed), as optionalInt() on the website. */
    fun optionalInt(value: String, min: Long, max: Long): Int? {
        val v = value.trim()
        if (v.isEmpty()) return null
        val n = v.toLongOrNull() ?: return R.string.validation_invalid
        return when {
            n < min -> R.string.validation_tooSmall
            n > max -> R.string.validation_tooBig
            else -> null
        }
    }

    /** A phone number that can be a worker's login. */
    fun loginPhone(value: String): Int? = phone(value) ?: if (PhoneAccount.normalize(value) == null) R.string.validation_phone else null

    fun password(value: String): Int? = when {
        value.isEmpty() -> R.string.validation_required
        value.length < PASSWORD_MIN -> R.string.validation_passwordMin
        else -> null
    }

    fun passwordConfirm(password: String, confirm: String): Int? = if (password != confirm) R.string.validation_passwordMatch else null

    fun name(value: String, min: Int = NAME_MIN, max: Int = NAME_MAX): Int? {
        val v = value.trim()
        return when {
            v.isEmpty() -> R.string.validation_required
            v.length < min -> R.string.validation_tooShort
            v.length > max -> R.string.validation_tooLong
            else -> null
        }
    }

    /** The login field: a worker's phone number or an employer's e-mail. */
    fun phoneOrEmail(value: String): Int? {
        val v = value.trim()
        return when {
            v.isEmpty() -> R.string.validation_required
            PhoneAccount.looksLikePhone(v) || isEmail(v) -> null
            else -> R.string.validation_phoneOrEmail
        }
    }
}
