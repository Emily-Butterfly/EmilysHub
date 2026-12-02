package de.emilyshub.today

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestApplication
import de.emilyshub.history
import de.emilyshub.routine
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus.Done
import de.emilyshub.routines.OccurrenceStatus.Missed
import de.emilyshub.todo
import de.emilyshub.todos.Due
import de.emilyshub.tracking.HeavyDone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/**
 * The entries of Heute done heavy, as Tracking reads them for its suggestion (SPEC.md §17; #185): only those done, only
 * of energy "schwer", each for the day it counts for. The clock stands at Friday, 23 October 2026, 07:00 in Berlin.
 */
@RunWith(AndroidJUnit4::class)
class HeavyDoneInHeuteTest {

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()
    private val heavyDone = HeavyDoneInHeute({ app.testDatabase }, app.clock, Dispatchers.Unconfined)
    private val today = LocalDate.parse("2026-10-23")
    private val yesterday = today.minusDays(1)

    private fun between(from: LocalDate, to: LocalDate) = runBlocking { heavyDone.between(from, to) }

    @Test
    fun `only what is done, and only of energy heavy`() = runBlocking {
        app.history(app.routine("Wäsche", "06:00", energy = Energy.Heavy), yesterday.toString() to Done)
        app.history(app.routine("Putzen", "06:30", energy = Energy.Heavy), yesterday.toString() to Missed)
        app.history(app.routine("Lesen", "06:00", energy = Energy.Medium), yesterday.toString() to Done)
        app.todos.markDone(app.todo("Einkaufen", energy = Energy.Heavy))
        app.todos.markDone(app.todo("Anrufen", energy = Energy.Light))
        app.todo("Arzt", energy = Energy.Heavy)

        assertEquals(listOf(HeavyDone(yesterday, "Wäsche"), HeavyDone(today, "Einkaufen")), between(today.minusDays(7), today))
    }

    @Test
    fun `what is caught up on with Gestern nachtragen counts for the day before`() = runBlocking {
        app.history(app.routine("Wäsche", "18:00", energy = Energy.Heavy), yesterday.toString() to Done)
        app.todos.markDoneYesterday(app.todo("Einkaufen", due = Due.On(yesterday), energy = Energy.Heavy))

        assertEquals(listOf(HeavyDone(yesterday, "Wäsche"), HeavyDone(yesterday, "Einkaufen")), between(today.minusDays(7), today))
        assertEquals("nothing for today", emptyList<HeavyDone>(), between(today, today))
    }

    @Test
    fun `a to-do ticked off after midnight, before 4 in the morning, counts for the day before, as Tracking's day runs until then`() = runBlocking {
        app.clock.now = Instant.parse("2026-10-23T22:30:00Z") // Saturday 00:30 in Berlin
        app.todos.markDone(app.todo("Einkaufen", energy = Energy.Heavy))
        app.clock.now = Instant.parse("2026-10-24T02:30:00Z") // Saturday 04:30
        app.todos.markDone(app.todo("Wäsche", energy = Energy.Heavy))

        assertEquals(listOf(HeavyDone(today, "Einkaufen"), HeavyDone(today.plusDays(1), "Wäsche")), between(today, today.plusDays(1)))
    }

    @Test
    fun `only the days asked for`() = runBlocking {
        app.history(app.routine("Wäsche", "18:00", energy = Energy.Heavy), today.minusDays(10).toString() to Done, yesterday.toString() to Done)

        assertEquals(listOf(HeavyDone(yesterday, "Wäsche")), between(today.minusDays(7), today))
    }
}
