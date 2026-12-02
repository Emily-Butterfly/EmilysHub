package de.emilyshub.today

import de.emilyshub.data.HubDatabase
import de.emilyshub.routines.Energy
import de.emilyshub.tracking.EntryDay
import de.emilyshub.tracking.HeavyDone
import de.emilyshub.tracking.HeavyDoneSource
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.coroutines.CoroutineContext

/**
 * The entries of Heute of energy "schwer" done (SPEC.md §17; #185), for Tracking's suggestion of an exertion: the
 * routines' occurrences done on their day, and the to-dos by the day of Tracking they were ticked off on, the day before
 * until 04:00 ([EntryDay.suggested]), so one ticked off after midnight counts for the evening before, and one caught up
 * on with "Gestern nachtragen" for the day before. Heute itself shows nothing of Tracking.
 */
class HeavyDoneInHeute(private val database: () -> HubDatabase, private val clock: Clock, private val io: CoroutineContext) : HeavyDoneSource {

    /** Those done from [from] to [to] (SPEC.md §17; #185), by the day they count for, in the order they were done. */
    override suspend fun between(from: LocalDate, to: LocalDate): List<HeavyDone> = withContext(io) {
        val routines = database().routines().doneOfEnergy(Energy.Heavy, from, to).map { LocalDateTime.of(it.date, it.time) to HeavyDone(it.date, it.name) }
        // Read from two days before in UTC, before the night of [from] starts anywhere; then taken by Tracking's day.
        val since = from.minusDays(2).atStartOfDay(ZoneOffset.UTC).toInstant()
        val todos = database().todos().doneOfEnergySince(Energy.Heavy, since).mapNotNull { todo ->
            val doneAt = todo.doneAt?.atZone(clock.zone) ?: return@mapNotNull null
            val day = EntryDay.suggested(doneAt)
            (doneAt.toLocalDateTime() to HeavyDone(day, todo.title)).takeIf { day in from..to }
        }
        (routines + todos).sortedBy { it.first }.map { it.second }
    }
}
