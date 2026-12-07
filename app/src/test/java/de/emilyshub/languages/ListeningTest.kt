package de.emilyshub.languages

import de.emilyshub.speech.OfflineVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * The Hör-Abfrage (SPEC.md §15; #175): offered only with a voice without network chosen for the language and on the
 * phone, its "Langsamer" a step of 50 to 90 % in tens, and reading again once the voice is gone.
 */
class ListeningTest {

    private val arabic = OfflineVoice("ar-local", Locale("ar"))

    @Test
    fun `listening is offered only while a voice chosen for the language is on the phone`() {
        assertTrue(Listening.offered("ar-local", listOf(arabic)))
        assertFalse("none chosen", Listening.offered(null, listOf(arabic)))
        assertFalse("chosen, but gone", Listening.offered("ar-gone", listOf(arabic)))
        assertFalse("no voice at all", Listening.offered("ar-local", emptyList()))
    }

    @Test
    fun `the practice listens while chosen with its voice, and reads otherwise`() {
        assertEquals(Asking.Listening, Listening.asking(listening = true, voice = "ar-local", voices = listOf(arabic)))
        assertEquals(Asking.Reading, Listening.asking(listening = false, voice = "ar-local", voices = listOf(arabic)))
        assertEquals("reading needs no voices known", Asking.Reading, Listening.asking(listening = false, voice = null, voices = null))
    }

    @Test
    fun `without its voice the practice reads again, and says so`() {
        assertEquals(Asking.VoiceGone, Listening.asking(listening = true, voice = "ar-local", voices = listOf(OfflineVoice("ar-other", Locale("ar")))))
        assertEquals(Asking.VoiceGone, Listening.asking(listening = true, voice = null, voices = listOf(arabic)))
        assertFalse(Asking.VoiceGone.listens)
        assertFalse(Asking.Reading.listens)
        assertTrue(Asking.Listening.listens)
    }

    @Test
    fun `no voices at all, as when the speech output did not answer, reads this once without giving listening up`() {
        assertEquals(Asking.Reading, Listening.asking(listening = true, voice = "ar-local", voices = emptyList()))
        assertEquals(Asking.Reading, Listening.asking(listening = true, voice = null, voices = emptyList()))
    }

    @Test
    fun `listening chosen waits for the voices to be known`() {
        assertNull(Listening.asking(listening = true, voice = "ar-local", voices = null))
    }

    @Test
    fun `Langsamer is 50 to 90 percent in tens, 70 until chosen`() {
        assertEquals(listOf(50, 60, 70, 80, 90), Listening.SLOWER)
        assertEquals(70, Listening.SLOWER_DEFAULT)
        assertEquals(70, Language(name = "Arabisch").slowerPercent)
    }

    @Test
    fun `a rate out of its bounds, as from a backup, is the nearest step`() {
        assertEquals(50, Listening.slower(10))
        assertEquals(90, Listening.slower(150))
        assertEquals(60, Listening.slower(64))
        assertEquals(70, Listening.slower(65))
        assertEquals(80, Listening.slower(80))
        assertEquals(0.6f, Listening.rate(60), 0.0001f)
        assertEquals(0.9f, Listening.rate(200), 0.0001f)
    }

    @Test
    fun `imported card audio enables listening even without a TTS voice`() {
        assertTrue(Listening.offered(voice = null, voices = emptyList(), hasAudio = true))
        assertEquals(Asking.Listening, Listening.asking(listening = true, voice = null, voices = null, hasAudio = true))
        assertEquals(Asking.Listening, Listening.asking(listening = true, voice = "ar-gone", voices = listOf(arabic), hasAudio = true))
        assertNull("waits for voices when a TTS voice is also chosen", Listening.asking(listening = true, voice = "ar-local", voices = null, hasAudio = true))
    }
}
