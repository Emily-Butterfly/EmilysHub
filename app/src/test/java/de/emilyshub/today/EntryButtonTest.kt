package de.emilyshub.today

import de.emilyshub.routines.OpensTracking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The big button at the top of Heute (SPEC.md §1, §17; #189): "Morgeneintrag" from 06:00 to 09:59, "Abendeintrag" from
 * 20:00 to 23:59, none otherwise, and none once the entry was saved through the app that day, until the next window.
 */
class EntryButtonTest {

    private val friday = LocalDate.parse("2026-10-23")

    private fun at(time: String, saved: SavedEntries = SavedEntries()) =
        EntryButton.at(LocalDateTime.of(friday, LocalTime.parse(time)), saved)

    @Test
    fun `the morning entry from 06_00 to 09_59, the evening entry from 20_00 to 23_59, else none`() {
        assertNull(at("05:59"))
        assertEquals(OpensTracking.Morning, at("06:00"))
        assertEquals(OpensTracking.Morning, at("09:59"))
        assertNull(at("10:00"))
        assertNull(at("19:59"))
        assertEquals(OpensTracking.Evening, at("20:00"))
        assertEquals(OpensTracking.Evening, at("23:59"))
        assertNull(at("00:00"))
    }

    @Test
    fun `saved through the button or a routine, it is gone until the next window`() {
        val morningSaved = SavedEntries().saved(DayEntry(OpensTracking.Morning, friday))

        assertNull(at("06:00", morningSaved))
        assertNull(at("09:59", morningSaved))
        assertEquals(OpensTracking.Evening, at("20:00", morningSaved))
        assertEquals(OpensTracking.Morning, EntryButton.at(friday.plusDays(1).atTime(6, 0), morningSaved))

        val bothSaved = morningSaved.saved(DayEntry(OpensTracking.Evening, friday))
        assertNull(at("20:00", bothSaved))
        assertNull(at("23:59", bothSaved))
        assertEquals(OpensTracking.Evening, EntryButton.at(friday.plusDays(1).atTime(20, 0), bothSaved))
    }

    @Test
    fun `an entry saved for the day before does not hide today's`() {
        val yesterdayEvening = SavedEntries().saved(DayEntry(OpensTracking.Evening, friday.minusDays(1)))

        assertEquals(OpensTracking.Evening, at("20:00", yesterdayEvening))
    }
}
