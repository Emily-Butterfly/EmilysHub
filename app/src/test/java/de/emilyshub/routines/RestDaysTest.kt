package de.emilyshub.routines

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestClock
import de.emilyshub.data.inMemoryDatabase
import de.emilyshub.places.Whereabouts
import de.emilyshub.stats.DayOutcome
import de.emilyshub.stats.DoneRate
import de.emilyshub.stats.OverallHistory
import de.emilyshub.stats.RoutineHistory
import de.emilyshub.stats.StreakRule
import de.emilyshub.stats.Streaks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The Schontag (SPEC.md §1, §2, §8; #168): the routines not due "Auch am Schontag" rest that day, reminding of nothing
 * and breaking no streak, what was done staying done; taken back, they come again while their time window runs.
 */
@RunWith(AndroidJUnit4::class)
class RestDaysTest {

    private val database = inMemoryDatabase()

    // Friday, 23 October 2026, 07:00 in Berlin.
    private val clock = TestClock(Instant.parse("2026-10-23T05:00:00Z"), ZoneId.of("Europe/Berlin"))
    private val today = LocalDate.parse("2026-10-23")
    private val yesterday = today.minusDays(1)
    private val routines = Routines({ database }, clock, Dispatchers.Unconfined)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `on a Schontag a routine rests, one due also on a Schontag does not, and what was done stays done`() = runBlocking {
        routines.create(draft("Yoga", "08:00", "18:00"))
        routines.create(draft("Medikamente", "09:00", onRestDays = true))
        routines.markDone(occurrenceAt("08:00"))

        routines.rest(today)

        assertEquals(listOf("08:00 Yoga: Done", "09:00 Medikamente: Open", "18:00 Yoga: Rested"), dueOn(today))
        assertTrue(routines.isRestDay(today).first())
    }

    @Test
    fun `what rests reminds of nothing and is not missed once its time window ends`() = runBlocking {
        routines.create(draft("Yoga", "08:00"))
        routines.rest(today)

        assertEquals(emptyList<Reminder>(), routines.remindersDue(clock.now, clock.now.plusSeconds(HOURS_12)) { Whereabouts.Unknown })
        clock.now = clock.now.plusSeconds(HOURS_12)
        routines.markMissed(since = clock.now)

        assertEquals(listOf("08:00 Yoga: Rested"), dueOn(today))
    }

    @Test
    fun `"Heute nicht" before, the Schontag lets the routine rest too, so that it breaks nothing`() = runBlocking {
        routines.create(draft("Yoga", "08:00"))
        routines.dropForToday(occurrenceAt("08:00"))

        routines.rest(today)

        assertEquals(listOf("08:00 Yoga: Rested"), dueOn(today))
    }

    @Test
    fun `taken back, what rested is open again while its time window runs, and missed once it has ended`() = runBlocking {
        clock.now = Instant.parse("2026-10-23T03:00:00Z") // 05:00
        routines.create(draft("Früh", "06:00", window = TimeWindow(hours = 1)))
        routines.create(draft("Abends", "20:00"))
        clock.now = Instant.parse("2026-10-23T05:00:00Z")
        routines.rest(today)

        routines.unrest(today)

        assertEquals(listOf("06:00 Früh: Missed", "20:00 Abends: Open"), dueOn(today))
        assertFalse(routines.isRestDay(today).first())
        val reminders = routines.remindersDue(clock.now, clock.now.plusSeconds(HOURS_14)) { Whereabouts.Unknown }
        assertEquals(listOf("Abends"), reminders.map { it.name })
    }

    @Test
    fun `yesterday too can be a Schontag, what was missed then resting, and taken back it is missed again`() = runBlocking {
        clock.now = Instant.parse("2026-10-22T05:00:00Z")
        routines.create(draft("Yoga", "08:00"))
        clock.now = Instant.parse("2026-10-23T05:00:00Z")
        routines.markMissed(since = Instant.parse("2026-10-22T05:00:00Z"))
        assertEquals(listOf("08:00 Yoga: Missed"), dueOn(yesterday))

        routines.rest(yesterday)
        assertEquals(listOf("08:00 Yoga: Rested"), dueOn(yesterday))

        routines.unrest(yesterday)
        assertEquals(listOf("08:00 Yoga: Missed"), dueOn(yesterday))
    }

    @Test
    fun `only today and yesterday can be made a Schontag`() = runBlocking {
        routines.rest(today.minusDays(2))
        routines.rest(today.plusDays(1))

        assertFalse(routines.isRestDay(today.minusDays(2)).first())
        assertFalse(routines.isRestDay(today.plusDays(1)).first())
    }

    @Test
    fun `a routine resting can still be ticked off, and unticked it rests again`() = runBlocking {
        routines.create(draft("Yoga", "08:00"))
        routines.rest(today)

        routines.markDone(occurrenceAt("08:00"))
        assertEquals(listOf("08:00 Yoga: Done"), dueOn(today))

        routines.reopen(occurrenceAt("08:00"))
        assertEquals(listOf("08:00 Yoga: Rested"), dueOn(today))
    }

    @Test
    fun `a routine new on a Schontag rests too, and one set to be due also on a Schontag comes back`() = runBlocking {
        routines.rest(today)
        val yoga = routines.create(draft("Yoga", "18:00"))
        assertEquals(listOf("18:00 Yoga: Rested"), dueOn(today))

        routines.update(yoga, draft("Yoga", "18:00", onRestDays = true))

        assertEquals(listOf("18:00 Yoga: Open"), dueOn(today))
    }

    @Test
    fun `yesterday's Schontag caught up on as done counts, unticked it rests again`() = runBlocking {
        clock.now = Instant.parse("2026-10-22T05:00:00Z")
        routines.create(draft("Yoga", "08:00"))
        clock.now = Instant.parse("2026-10-23T05:00:00Z")
        routines.rest(yesterday)
        val id = routines.dueOn(yesterday).first().single().occurrenceId

        routines.catchUp(id, done = true)
        assertEquals(listOf("08:00 Yoga: Done"), dueOn(yesterday))
        routines.catchUp(id, done = false)
        assertEquals(listOf("08:00 Yoga: Rested"), dueOn(yesterday))
    }

    @Test
    fun `a Schontag further back than yesterday stays as it ended, whatever the routine's setting is now`() = runBlocking {
        val medicine = routines.create(draft("Medikamente", "09:00", onRestDays = true))
        val longAgo = today.minusDays(3)
        database.routines().insertRestDay(RestDay(longAgo))
        database.routines().insertOccurrences(listOf(Occurrence(routineId = medicine, date = longAgo, time = LocalTime.of(9, 0), status = OccurrenceStatus.Missed)))

        routines.update(medicine, draft("Medikamente", "09:00", onRestDays = false))

        assertEquals(listOf(OccurrenceStatus.Missed), database.routines().occurrencesOn(medicine, longAgo).map { it.status })
    }

    @Test
    fun `a Schontag neither counts for a routine's streak nor breaks it, nor its goal's`() {
        val history = RoutineHistory(
            listOf(
                outcome("2026-10-20", OccurrenceStatus.Done),
                outcome("2026-10-21", OccurrenceStatus.Rested),
                outcome("2026-10-21", OccurrenceStatus.Rested),
                outcome("2026-10-22", OccurrenceStatus.Done),
            ),
        )

        assertEquals(Streaks(current = 2, longest = 2), history.streaks())
        assertEquals(DayOutcome.Rested, history.days[LocalDate.parse("2026-10-21")])
        // Resting is not counted in the done rate.
        assertEquals(DoneRate(done = 1, counted = 1), history.doneRate(LocalDate.parse("2026-10-22"), period = 2))
    }

    @Test
    fun `a Schontag neither counts for the overall streak nor breaks it, what was done on it counting`() {
        val restDay = LocalDate.parse("2026-10-21")
        val history = OverallHistory(
            listOf(outcome("2026-10-20", OccurrenceStatus.Done), outcome("2026-10-21", OccurrenceStatus.Rested)),
            todosDone = listOf(LocalDate.parse("2026-10-22")),
            rule = StreakRule.Count(1),
            today = LocalDate.parse("2026-10-23"),
            restDays = setOf(restDay, LocalDate.parse("2026-10-19")),
        )

        assertEquals(2, history.streaks().current)
        assertEquals(DayOutcome.Rested, history.days[restDay])
        // A Schontag with nothing on it at all shows as one in the calendar.
        assertEquals(DayOutcome.Rested, history.days[LocalDate.parse("2026-10-19")])

        // Done on it, but not enough for the rule: it breaks nothing.
        val short = OverallHistory(
            listOf(outcome("2026-10-20", OccurrenceStatus.Done), outcome("2026-10-20", OccurrenceStatus.Done), outcome("2026-10-21", OccurrenceStatus.Done)),
            todosDone = listOf(LocalDate.parse("2026-10-22"), LocalDate.parse("2026-10-22")),
            rule = StreakRule.Count(2),
            today = LocalDate.parse("2026-10-23"),
            restDays = setOf(restDay),
        )
        assertEquals(DayOutcome.Rested, short.days[restDay])
        assertEquals(2, short.streaks().current)
    }

    private fun outcome(date: String, status: OccurrenceStatus) = OccurrenceOutcome(1, LocalDate.parse(date), status)

    private fun draft(name: String, vararg times: String, window: TimeWindow = TimeWindow(), onRestDays: Boolean = false) =
        RoutineDraft(name, "", times.map(LocalTime::parse), Repetition.Daily, window = window, onRestDays = onRestDays)

    /** The id of today's occurrence at [time]. */
    private suspend fun occurrenceAt(time: String) =
        routines.dueOn(today).first().single { it.dueAt.toLocalTime() == LocalTime.parse(time) && it.dueAt.toLocalDate() == today }.occurrenceId

    /** What the Heute list shows on [date], in its order. */
    private suspend fun dueOn(date: LocalDate) =
        routines.dueOn(date).first().filter { it.dueAt.toLocalDate() == date }.map { "${it.dueAt.toLocalTime()} ${it.name}: ${it.status}" }

    private companion object {
        const val HOURS_12 = 12 * 60 * 60L
        const val HOURS_14 = 14 * 60 * 60L
    }
}
