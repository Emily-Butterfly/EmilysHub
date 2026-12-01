package de.emilyshub.today

import de.emilyshub.data.HubDatabase
import de.emilyshub.routines.Energy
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
 * routines' occurrences done on their day, and the to-dos by the day they were ticked off on, so one caught up on with
 * "Gestern nachtragen" counts for the day before. Heute itself shows nothing of Tracking.
 */
class HeavyDoneInHeute(private val database: () -> HubDatabase, private val clock: Clock, private val io: CoroutineContext) : HeavyDoneSource {

    override suspend fun between(from: LocalDate, to: LocalDate): List<HeavyDone> = withContext(io) {
        val routines = database().routines().doneOfEnergy(Energy.Heavy, from, to).map { LocalDateTime.of(it.date, it.time) to it.name }
        // Read from the day before in UTC, before [from] starts anywhere; then taken by the day in the phone's time zone.
        val since = from.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
        val todos = database().todos().doneOfEnergySince(Energy.Heavy, since).mapNotNull { todo ->
            val doneAt = todo.doneAt?.atZone(clock.zone)?.toLocalDateTime() ?: return@mapNotNull null
            (doneAt to todo.title).takeIf { doneAt.toLocalDate() in from..to }
        }
        (routines + todos).sortedBy { it.first }.map { (at, name) -> HeavyDone(at.toLocalDate(), name) }
    }
}
