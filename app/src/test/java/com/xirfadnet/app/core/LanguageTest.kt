package com.xirfadnet.app.core

import com.xirfadnet.app.core.i18n.AppLanguage
import com.xirfadnet.app.core.i18n.Formatters
import com.xirfadnet.app.core.i18n.Named
import com.xirfadnet.app.core.i18n.localName
import com.xirfadnet.app.core.i18n.pickLocalized
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageTest {
    private data class Trade(override val nameFr: String, override val nameEn: String, override val nameAr: String) : Named

    @Test fun `unknown and Somali tags fall back to French`() {
        assertEquals(AppLanguage.FR, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.FR, AppLanguage.fromTag("so"))
        assertEquals(AppLanguage.AR, AppLanguage.fromTag("ar-DJ"))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("en-GB"))
    }

    @Test fun `names pick the current language then French then English`() {
        val t = Trade("Maçon", "Mason", "بنّاء")
        assertEquals("Mason", t.localName(AppLanguage.EN))
        assertEquals("بنّاء", t.localName(AppLanguage.AR))
        assertEquals("Maçon", Trade("Maçon", "Mason", "").localName(AppLanguage.AR))
        assertEquals("Mason", Trade("", "Mason", "").localName(AppLanguage.AR))
        assertEquals("Bonjour", pickLocalized(AppLanguage.AR, "Bonjour", "Hello", null))
        assertEquals("Hello", pickLocalized(AppLanguage.EN, "Bonjour", "Hello", "مرحبا"))
    }

    @Test fun `numbers use the language's grouping`() {
        val fr = Formatters.number(150000, AppLanguage.FR)
        assertTrue(fr, fr.replace(' ', ' ').replace(' ', ' ') == "150 000")
        assertEquals("150,000", Formatters.number(150000, AppLanguage.EN))
    }

    /**
     * Arabic amounts use Arabic-Indic digits and the Arabic thousands separator, which stay in
     * order inside right-to-left text. A plain space between digit groups would let the bidi
     * algorithm show "150 000" as "000 150", so none may appear.
     */
    @Test fun `arabic numbers have no space between digit groups`() {
        val ar = Formatters.number(150000, AppLanguage.AR)
        assertTrue(ar, ar.none { it.isWhitespace() || it == '\u00A0' || it == '\u202F' })
        assertTrue(ar, ar.length >= 6)
    }

    @Test fun `ratings have Western digits in Arabic, like the numbers in the texts beside them`() {
        assertEquals("4.9", Formatters.decimal1(4.9, AppLanguage.AR))
        assertEquals("4.5", Formatters.decimalShort(4.5, AppLanguage.AR))
        assertEquals("3", Formatters.decimalShort(3.0, AppLanguage.AR))
        assertEquals("4,9", Formatters.decimal1(4.9, AppLanguage.FR))
    }

    @Test fun `what is counted on a dashboard has Western digits in Arabic, an amount has not`() {
        assertEquals("1200", Formatters.count(1200, AppLanguage.AR))
        assertEquals("1,200", Formatters.count(1200, AppLanguage.EN))
        assertTrue(Formatters.number(1200, AppLanguage.AR).none { it in '0'..'9' })
    }
}
