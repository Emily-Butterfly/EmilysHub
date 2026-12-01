package de.emilyshub.today

import de.emilyshub.routines.OpensTracking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The days whose morning ([morning]) and evening entry ([evening]) of Tracking were last saved through the app's way
 * into them: the big button on Heute or a routine's "Öffnet in Tracking" (SPEC.md §1, §17; #189). All Heute knows of
 * them, nothing from Tracking; kept on the device, not in the backups.
 */
data class SavedEntries(val morning: LocalDate? = null, val evening: LocalDate? = null) {

    /** With the entry [opens] of [day] saved. */
    fun saved(opens: OpensTracking, day: LocalDate): SavedEntries = when (opens) {
        OpensTracking.Morning -> copy(morning = day)
        OpensTracking.Evening -> copy(evening = day)
    }

    /** Whether the entry [opens] of [day] was saved through the app. */
    fun has(opens: OpensTracking, day: LocalDate): Boolean = when (opens) {
        OpensTracking.Morning -> morning == day
        OpensTracking.Evening -> evening == day
    }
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
        return opens.takeUnless { saved.has(it, now.toLocalDate()) }
    }
}
