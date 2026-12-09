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
}
