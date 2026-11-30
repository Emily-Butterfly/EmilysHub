package de.emilyshub.languages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The language the keyboard is asked for when an answer is typed in the language (SPEC.md §15; #153): the one called
 * so in German as the language of the app is, or in English (#175), as for its voices; none for a name that is no
 * language.
 */
class KeyboardLocaleTest {

    @Test
    fun `a language called in German as the language of the app is asked for`() {
        assertEquals(Locale.forLanguageTag("ar"), Language.keyboardLocale("Arabisch"))
        assertEquals(Locale.forLanguageTag("it"), Language.keyboardLocale(" italienisch "))
    }

    @Test
    fun `a language called in English counts as in German, Thai as Thailändisch`() {
        assertEquals(Locale.forLanguageTag("th"), Language.keyboardLocale("Thailändisch"))
        assertEquals(Locale.forLanguageTag("th"), Language.keyboardLocale("Thai"))
        assertEquals(Locale.forLanguageTag("th"), Language.keyboardLocale(" thai "))
        assertEquals(Locale.forLanguageTag("ar"), Language.keyboardLocale("Arabic"))
    }

    @Test
    fun `a locale is the language named in German or English`() {
        val thai = Locale.forLanguageTag("th")
        assertTrue(Language.isCalled(thai, "Thai"))
        assertTrue(Language.isCalled(thai, "Thailändisch"))
        assertTrue(Language.isCalled(Locale("ar", "EG"), "Arabic"))
        assertTrue(Language.isCalled(Locale("ar", "EG"), " arabisch "))
        assertFalse(Language.isCalled(thai, "Arabisch"))
        assertFalse(Language.isCalled(thai, ""))
    }

    @Test
    fun `a name that is no language asks for none`() {
        assertNull(Language.keyboardLocale("Arabisch bei Amal"))
        assertNull(Language.keyboardLocale(""))
    }
}
