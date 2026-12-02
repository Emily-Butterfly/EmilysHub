package de.emilyshub.ui

import de.emilyshub.routines.OpensTracking
import de.emilyshub.today.DayEntry
import de.emilyshub.ui.tracking.TrackingPage
import de.emilyshub.ui.tracking.TrackingPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * An entry of Tracking opened from a routine (SPEC.md §2, §17; #169): which page each setting opens, for which day, and
 * how it is kept with the tabs while it is open, saved or left.
 */
class TrackingErrandTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private val friday = LocalDate.parse("2026-10-23")

    @Test
    fun `each setting opens its entry of the day`() {
        val now = ZonedDateTime.of(friday.atTime(7, 0), berlin)

        assertEquals(TrackingPage.Morning(friday), TrackingErrand.of(1, OpensTracking.Morning, now, TopLevelDestination.Today).page)
        assertEquals(TrackingPage.Evening(friday), TrackingErrand.of(1, OpensTracking.Evening, now, TopLevelDestination.Today).page)
    }

    @Test
    fun `until 04_00 it is the entry of the day before, as in Tracking`() {
        val saturdayNight = ZonedDateTime.of(friday.plusDays(1).atTime(3, 59), berlin)
        val saturdayMorning = ZonedDateTime.of(friday.plusDays(1).atTime(4, 0), berlin)

        assertEquals(TrackingPage.Evening(friday), TrackingErrand.of(1, OpensTracking.Evening, saturdayNight, TopLevelDestination.Today).page)
        assertEquals(
            TrackingPage.Evening(friday.plusDays(1)),
            TrackingErrand.of(1, OpensTracking.Evening, saturdayMorning, TopLevelDestination.Today).page,
        )
    }

    @Test
    fun `from Heute's button it has no occurrence, and each errand names its entry and day for Heute to note once saved`() {
        val now = ZonedDateTime.of(friday.atTime(20, 0), berlin)

        val button = TrackingErrand.of(null, OpensTracking.Evening, now, TopLevelDestination.Today)

        assertNull(button.occurrenceId)
        assertEquals(DayEntry(OpensTracking.Evening, friday), button.entry)
        assertEquals(DayEntry(OpensTracking.Morning, friday), TrackingErrand.of(1, OpensTracking.Morning, now, TopLevelDestination.Today).entry)
    }

    @Test
    fun `opened, Tracking shows the entry over its start page, and goes back to it once locked`() {
        val errand = TrackingErrand(7, TrackingPage.Evening(friday), TopLevelDestination.Today)

        val tabs = TabViews().track(errand)

        assertEquals(MoreEntry.Tracking, tabs.more)
        assertEquals(TrackingPage.Evening(friday), tabs.tracking.top)
        assertEquals(TrackingPages().open(errand.page), tabs.trackingStart)
        assertEquals(TrackingPages(), TabViews().trackingStart)
    }

    @Test
    fun `back from the entry leaves it, without the errand, but back from a page over it goes to the entry`() {
        val errand = TrackingErrand(7, TrackingPage.Evening(friday), TopLevelDestination.Today)
        val tabs = TabViews().track(errand)

        val over = tabs.copy(tracking = tabs.tracking.open(TrackingPage.Episode(3))).backInMore()
        assertEquals(errand, over.errand)
        assertEquals(TrackingPage.Evening(friday), over.tracking.top)

        val left = tabs.backInMore()
        assertNull(left.errand)
        assertNull(left.more)
        assertNull(tabs.closeMore().errand)
    }
}
