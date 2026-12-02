package de.emilyshub.ui

import de.emilyshub.routines.OpensTracking
import de.emilyshub.today.DayEntry
import de.emilyshub.tracking.EntryDay
import de.emilyshub.ui.tracking.TrackingPage
import java.io.Serializable
import java.time.ZonedDateTime

/**
 * An entry of Tracking opened from a routine's occurrence ("Öffnet in Tracking", SPEC.md §2, §17; #169) or from the big
 * button on Heute ([occurrenceId] none, #189): its [page], the day's morning or evening entry, which "Fertig" saves and
 * so ticks the occurrence [occurrenceId] off, and the tab it was opened from, [from], to go back to then, or as it is
 * left without. Kept with the tabs, not in Tracking: Tracking stores nothing of the routine or the button.
 */
data class TrackingErrand(val occurrenceId: Long?, val page: TrackingPage, val from: TopLevelDestination) : Serializable {

    /** Which of the day's entries it opens, and that day: for Heute to know, once saved, that it was saved (#189). */
    val entry: DayEntry?
        get() = when (page) {
            is TrackingPage.Morning -> DayEntry(OpensTracking.Morning, page.day)
            is TrackingPage.Evening -> DayEntry(OpensTracking.Evening, page.day)
            else -> null
        }

    companion object {
        /**
         * The errand of the occurrence [occurrenceId], whose routine opens [opens], or of Heute's button without one
         * (#189), [now]: the entry of the day an entry made now is for, the day before until 04:00 as in Tracking.
         */
        fun of(occurrenceId: Long?, opens: OpensTracking, now: ZonedDateTime, from: TopLevelDestination): TrackingErrand {
            val entry = DayEntry(opens, EntryDay.suggested(now))
            return TrackingErrand(occurrenceId, pageOf(entry), from)
        }

        /** The page of Tracking [entry] is: the morning or evening entry of its day, as [TrackingErrand.entry] has it back. */
        private fun pageOf(entry: DayEntry): TrackingPage = when (entry.opens) {
            OpensTracking.Morning -> TrackingPage.Morning(entry.day)
            OpensTracking.Evening -> TrackingPage.Evening(entry.day)
        }
    }
}
