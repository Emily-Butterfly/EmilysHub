package de.emilyshub.today

import de.emilyshub.routines.OpensTracking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The morning or evening entry of Tracking ([opens]) of one [day] (SPEC.md §1, §17; #169, #189): what Heute's big button
 * and a routine's "Öffnet in Tracking" open, and what Heute notes once it is saved.
 */
data class DayEntry(val opens: OpensTracking, val day: LocalDate)

/**
 * The day each entry of Tracking, morning or evening, was last saved through the app's way into it ([days]): the big
 * button on Heute or a routine's "Öffnet in Tracking" (SPEC.md §1, §17; #189). All Heute knows of them, nothing from
 * Tracking; kept on the device, not in the backups.
 */
data class SavedEntries(val days: Map<OpensTracking, LocalDate> = emptyMap()) {

    /** With [entry] saved. */
    fun saved(entry: DayEntry): SavedEntries = copy(days = days + (entry.opens to entry.day))

    /** Whether [entry] was saved through the app. */
    fun has(entry: DayEntry): Boolean = days[entry.opens] == entry.day
}

/**
 * The big button at the top of Heute (SPEC.md §1, §17; #189): "Morgeneintrag" from 06:00 to 09:59, "Abendeintrag" from
 * 20:00 to 23:59, none otherwise; and none once that entry of the day was saved through the app ([SavedEntries]), until
 * its next window. An entry made right in Tracking is not known here, so the button stays.
 */
object EntryButton {
    private val MORNING_FROM: LocalTime = LocalTime.of(6, 0)
    private val MORNING_UNTIL: LocalTime = LocalTime.of(10, 0)
    private val EVENING_FROM: LocalTime = LocalTime.of(20, 0)

    /** The entry the button opens [now], with the entries [saved] so far; none while it does not show. */
    fun at(now: LocalDateTime, saved: SavedEntries): OpensTracking? {
        val time = now.toLocalTime()
        val opens = when {
            time >= MORNING_FROM && time < MORNING_UNTIL -> OpensTracking.Morning
            time >= EVENING_FROM -> OpensTracking.Evening
            else -> return null
        }
        return opens.takeUnless { saved.has(DayEntry(it, now.toLocalDate())) }
    }
}
