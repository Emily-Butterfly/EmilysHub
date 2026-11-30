package de.emilyshub.inbox

import de.emilyshub.todos.Due
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * Date and time in the first line of an Eingang entry sorted in as a to-do (SPEC.md §16; #171): each form recognised,
 * whatever its case, over the turn of a month and of a year; nothing in doubt.
 */
class DueInTextTest {

    /** Friday, 23 October 2026. */
    private val friday = LocalDate.parse("2026-10-23")

    private fun find(line: String, today: LocalDate = friday) = DueInText.find(line, today)

    private fun on(date: String) = Due.On(LocalDate.parse(date))

    private fun at(date: String, time: String) = Due.At(LocalDate.parse(date), LocalTime.parse(time))

    @Test
    fun `today, tomorrow and the day after`() {
        assertEquals(FoundDue(on("2026-10-23"), "Müll raus"), find("Müll raus heute"))
        assertEquals(FoundDue(on("2026-10-24"), "Müll raus"), find("morgen Müll raus"))
        assertEquals(FoundDue(on("2026-10-25"), "Müll raus"), find("Müll raus Übermorgen"))
        assertEquals(FoundDue(on("2026-10-24"), "Müll raus"), find("MORGEN Müll raus"))
    }

    @Test
    fun `a weekday is the next such day, today left out, written out or short`() {
        assertEquals(FoundDue(at("2026-10-29", "15:00"), "Zahnarzt"), find("Zahnarzt Do 15 Uhr"))
        assertEquals(FoundDue(on("2026-10-29"), "Zahnarzt"), find("Zahnarzt am Donnerstag"))
        assertEquals(FoundDue(on("2026-10-26"), "Bank"), find("Bank nächsten Montag"))
        assertEquals(FoundDue(on("2026-10-30"), "Bank"), find("Bank freitag"))
        assertEquals(FoundDue(on("2026-10-27"), "Bank"), find("Bank Di."))
        // "so" is a word too: only "So" stands for Sunday.
        assertEquals(FoundDue(on("2026-10-25"), "Grillen"), find("Grillen So"))
        assertNull(find("so schnell wie möglich"))
    }

    @Test
    fun `a date with or without its year, a past one without its year in the next year`() {
        assertEquals(FoundDue(on("2026-12-03"), "Steuer"), find("Steuer am 3.12."))
        assertEquals(FoundDue(on("2027-12-03"), "Steuer"), find("Steuer 3.12.2027"))
        assertEquals(FoundDue(on("2026-12-03"), "Steuer"), find("Steuer 3. Dezember"))
        assertEquals(FoundDue(on("2027-01-05"), "Steuer"), find("Steuer am 5. januar"))
        assertEquals(FoundDue(on("2027-10-01"), "Steuer"), find("Steuer am 1.10."))
        assertNull(find("Steuer am 31.2."))
    }

    @Test
    fun `in days and weeks, over the end of a month and of a year`() {
        assertEquals(FoundDue(on("2026-11-02"), "Rückruf"), find("Rückruf in 10 Tagen"))
        assertEquals(FoundDue(on("2026-11-06"), "Rückruf"), find("Rückruf in 2 Wochen"))
        assertEquals(FoundDue(on("2027-01-01"), "Rückruf"), find("Rückruf in 3 Tagen", today = LocalDate.parse("2026-12-29")))
        assertEquals(FoundDue(on("2026-10-24"), "Rückruf"), find("Rückruf in einem Tag"))
    }

    @Test
    fun `next week is its Monday, the weekend its Saturday over Sunday, as in the menu`() {
        assertEquals(FoundDue(on("2026-10-26"), "Fenster"), find("Fenster nächste Woche"))
        assertEquals(FoundDue(on("2026-10-24"), "Fenster", overWeekend = true), find("Fenster am Wochenende"))
        assertEquals(
            FoundDue(on("2026-10-31"), "Fenster", overWeekend = true),
            find("Fenster am Wochenende", today = LocalDate.parse("2026-10-24")),
        )
    }

    @Test
    fun `times with a date, and a time alone is today`() {
        assertEquals(FoundDue(at("2026-10-24", "15:30"), "Anruf"), find("Anruf morgen 15:30"))
        assertEquals(FoundDue(at("2026-10-24", "15:30"), "Anruf"), find("Anruf morgen um 15.30 Uhr"))
        assertEquals(FoundDue(at("2026-10-23", "09:00"), "Anruf"), find("Anruf um 9 Uhr"))
        assertEquals(FoundDue(at("2026-12-03", "08:15"), "Anruf"), find("Anruf 3.12. 8:15"))
        assertNull(find("Anruf halb 4"))
        assertNull(find("Anruf um 25 Uhr"))
    }

    @Test
    fun `in doubt, with two dates or two times, nothing is recognised`() {
        assertNull(find("Zahnarzt Do oder Fr"))
        assertNull(find("Zahnarzt morgen 3.12."))
        assertNull(find("Treffen 15 Uhr oder 17 Uhr"))
    }

    @Test
    fun `nothing there, nothing recognised, and a line that is all date keeps its title`() {
        assertNull(find("Milch kaufen"))
        assertNull(find("Wochenende planen"))
        assertEquals(FoundDue(on("2026-10-24"), "morgen"), find("morgen"))
    }

    @Test
    fun `next with a short weekday, in capitals too`() {
        assertEquals(FoundDue(on("2026-10-29"), "Bank"), find("Bank nächsten Do"))
        assertEquals(FoundDue(on("2026-10-26"), "Bank"), find("Bank MO"))
    }

    @Test
    fun `a title, the morning and a number are not a day or a time`() {
        assertNull(find("Termin mit Fr. Müller"))
        assertNull(find("jeden Morgen joggen"))
        assertNull(find("am Morgen Tee kochen"))
        assertNull(find("Preis 12.5 Uhr"))
    }

    @Test
    fun `over the turn of a month, and a 29 February without its year is the next there is`() {
        val november = LocalDate.parse("2026-11-28")
        assertEquals(FoundDue(on("2026-12-03"), "Steuer"), find("Steuer 3. Dezember", today = november))
        assertEquals(FoundDue(on("2026-12-02"), "Steuer"), find("Steuer Mi", today = november))
        assertEquals(FoundDue(on("2028-02-29"), "Schalttag"), find("Schalttag 29.2.", today = LocalDate.parse("2027-12-01")))
    }
}
