package de.emilyshub.learningcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Shared round state machine (ADR 0005; #196):
 * 1-step undo, "Nochmal" in the same round, "Nicht gewusste üben", small round ("5 Teilfragen"),
 * Anspruch filter ("Nur leicht"), Schontag (no new subquestions), and serialization across screen turns.
 */
class RoundEngineTest {

    private data class Record(val item: Subquestion<String>, val reviewId: Long) : Serializable

    private val today = LocalDate.parse("2026-11-12")
    private val zone = ZoneId.of("Europe/Berlin")
    private val dueOrder = compareBy<Subquestion<String>>({ it.plan.due }, { it.cardId }, { it.key })
    private val newOrder = compareBy<Subquestion<String>>({ it.cardId }, { it.key })

    @Test
    fun `round asks remaining items then repeats Again items at the end`() {
        val items = mutableListOf(
            sub("1:a", 1, SubquestionPlan()),
            sub("2:a", 2, SubquestionPlan()),
        )
        var session = RoundSession<String, Subquestion<String>, Record>()

        fun workload() = SubquestionWorkload.of(items, newPerDay = 10, today = today, dueOrder = dueOrder, newOrder = newOrder)
        fun answer(rating: Rating) {
            val w = workload()
            val shown = checkNotNull(session.shown(w.remaining, w.doneToday))
            val idx = items.indexOfFirst { it.key == shown.key }
            items[idx] = shown.copy(plan = shown.plan.answered(rating, today))
            session = session.answered(shown.key, rating, Record(shown, reviewId = idx.toLong()))
        }

        assertEquals("1:a", session.shown(workload().remaining, workload().doneToday)?.key)
        assertEquals(1 to 2, session.position(workload().remaining, workload().doneToday))
        answer(Rating.Again)

        assertEquals("2:a", session.shown(workload().remaining, workload().doneToday)?.key)
        assertEquals(2 to 2, session.position(workload().remaining, workload().doneToday))
        answer(Rating.Good)

        // "1:a" comes back at the end
        assertEquals("1:a", session.shown(workload().remaining, workload().doneToday)?.key)
        answer(Rating.Good)

        assertNull(session.shown(workload().remaining, workload().doneToday))
    }

    @Test
    fun `undo takes back one step only and restores item and position`() {
        val items = mutableListOf(
            sub("1:a", 1, SubquestionPlan()),
            sub("2:a", 2, SubquestionPlan()),
        )
        var session = RoundSession<String, Subquestion<String>, Record>()
        assertFalse(session.canTakeBack)

        fun workload() = SubquestionWorkload.of(items, newPerDay = 10, today = today, dueOrder = dueOrder, newOrder = newOrder)

        val first = checkNotNull(session.shown(workload().remaining, workload().doneToday))
        items[0] = first.copy(plan = first.plan.answered(Rating.Good, today))
        session = session.answered(first.key, Rating.Good, Record(first, 1L))
        assertTrue(session.canTakeBack)

        session = session.takingBack { it.item }
        assertFalse(session.idle)
        assertFalse(session.canTakeBack)
        assertEquals("1:a", session.shown(workload().remaining, workload().doneToday)?.key)

        // Persist undo: restore item in store
        items[0] = checkNotNull(session.onItsWay?.record).item
        session = session.takenBack()
        session = session.settledBy(workload().remaining, workload().doneToday)

        assertTrue(session.idle)
        assertFalse("one step only", session.canTakeBack)
        assertEquals("1:a", session.shown(workload().remaining, workload().doneToday)?.key)
        assertEquals(1 to 2, session.position(workload().remaining, workload().doneToday))
    }

    @Test
    fun `small round stops after 5 Teilfragen and repeats Again within the 5`() {
        assertEquals(5, SMALL_ROUND_SIZE)
        val items = (1..8).map { i -> sub("$i:a", i.toLong(), SubquestionPlan()) }.toMutableList()
        var session = RoundSession<String, Subquestion<String>, Record>(options = RoundOptions.Small)

        fun workload() = SubquestionWorkload.of(items, newPerDay = 10, today = today, dueOrder = dueOrder, newOrder = newOrder)
        fun answer(rating: Rating): String {
            val w = workload()
            val shown = checkNotNull(session.shown(w.remaining, w.doneToday))
            val idx = items.indexOfFirst { it.key == shown.key }
            items[idx] = shown.copy(plan = shown.plan.answered(rating, today))
            session = session.answered(shown.key, rating, Record(shown, idx.toLong()))
            return shown.key
        }

        assertEquals(1 to 5, session.position(workload().remaining, workload().doneToday))
        assertEquals("1:a", answer(Rating.Again))
        assertEquals("2:a", answer(Rating.Good))
        assertEquals("3:a", answer(Rating.Good))
        assertEquals("4:a", answer(Rating.Good))
        assertEquals(5 to 5, session.position(workload().remaining, workload().doneToday))
        assertEquals("5:a", answer(Rating.Good))

        // Only 1:a (Again) remains; 6:a..8:a do not enter the small round.
        assertEquals("1:a", session.shown(workload().remaining, workload().doneToday)?.key)
        assertEquals("1:a", answer(Rating.Good))
        assertNull(session.shown(workload().remaining, workload().doneToday))
    }

    @Test
    fun `small round with demand filter EasyOnly only asks Easy items up to 5`() {
        val items = listOf(
            sub("1:easy", 1, SubquestionPlan(), demand = Demand.Easy),
            sub("2:hard", 2, SubquestionPlan(), demand = Demand.Hard),
            sub("3:easy", 3, SubquestionPlan(), demand = Demand.Easy),
            sub("4:med", 4, SubquestionPlan(), demand = Demand.Medium),
        ).toMutableList()
        var session = RoundSession<String, Subquestion<String>, Record>(
            options = RoundOptions(demandFilter = DemandFilter.EasyOnly, maxItems = SMALL_ROUND_SIZE),
        )

        fun workload() = SubquestionWorkload.of(items, newPerDay = 10, today = today, dueOrder = dueOrder, newOrder = newOrder)

        assertEquals(1 to 2, session.position(workload().remaining, workload().doneToday))
        assertEquals("1:easy", session.shown(workload().remaining, workload().doneToday)?.key)
        items[0] = items[0].copy(plan = items[0].plan.answered(Rating.Good, today))
        session = session.answered("1:easy", Rating.Good, Record(items[0], 1L))

        assertEquals(2 to 2, session.position(workload().remaining, workload().doneToday))
        assertEquals("3:easy", session.shown(workload().remaining, workload().doneToday)?.key)
        items[2] = items[2].copy(plan = items[2].plan.answered(Rating.Good, today))
        session = session.answered("3:easy", Rating.Good, Record(items[2], 3L))

        assertNull(session.shown(workload().remaining, workload().doneToday))
    }

    @Test
    fun `missed round asks only today Again items still open`() {
        val items = listOf(
            sub("1:a", 1, SubquestionPlan().answered(Rating.Again, today)),
            sub("2:a", 2, SubquestionPlan().answered(Rating.Good, today)),
        )
        val reviews = listOf(
            ReviewLogEntry(1L, 1L, "1:a", Instant.parse("2026-11-12T08:00:00Z"), Rating.Again.grade),
            ReviewLogEntry(2L, 2L, "2:a", Instant.parse("2026-11-12T08:01:00Z"), Rating.Good.grade),
        )
        val missed = MissedSubquestions.of(items, reviews, today, zone)
        var session = RoundSession<String, Subquestion<String>, Record>()
        val w1 = SubquestionWorkload.ofMissed(missed, session.round.asked)
        assertEquals("1:a", session.shown(w1.remaining, w1.doneToday)?.key)
        session = session.answered("1:a", Rating.Good, Record(items[0], 3L))
        val w2 = SubquestionWorkload.ofMissed(missed, session.round.asked)
        assertNull(session.shown(w2.remaining, w2.doneToday))
    }

    @Test
    fun `serialization preserves round state and options while dropping transient in-flight state`() {
        val item = sub("1:a", 1, SubquestionPlan())
        val answered = RoundSession<String, Subquestion<String>, Record>(
            options = RoundOptions(demandFilter = DemandFilter.EasyOnly, maxItems = 5),
        ).answered("1:a", Rating.Again, Record(item, 1L))
        val inFlight = answered.answering(item)

        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).use { out -> out.writeObject(inFlight) } }.toByteArray()
        @Suppress("UNCHECKED_CAST")
        val restored = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() as RoundSession<String, Subquestion<String>, Record> }

        assertEquals(answered, restored)
        assertTrue(restored.idle)
        assertTrue(restored.canTakeBack)
        assertEquals(DemandFilter.EasyOnly, restored.options.demandFilter)
        assertEquals(5, restored.options.maxItems)
    }

    @Test
    fun `answered advances immediately even before backing workload lists re-emit and never flashes null on last Again`() {
        val first = sub("1:a", 1, SubquestionPlan())
        val second = sub("2:a", 2, SubquestionPlan())
        val staleRemaining = listOf(first, second)
        val staleDone = emptyList<Subquestion<String>>()

        var session = RoundSession<String, Subquestion<String>, Record>()
        assertEquals("1:a", session.shown(staleRemaining, staleDone)?.key)
        assertEquals(1 to 2, session.position(staleRemaining, staleDone))

        // Answer first item Good while backing lists are still stale: immediately shows 2:a at position 2 of 2.
        session = session.answered("1:a", Rating.Good, Record(first, 1L))
        assertEquals("2:a", session.shown(staleRemaining, staleDone)?.key)
        assertEquals(2 to 2, session.position(staleRemaining, staleDone))

        // Answer last item Again while backing lists are still stale: immediately keeps 2:a via again (never null!).
        session = session.answered("2:a", Rating.Again, Record(second, 2L))
        assertEquals("2:a", session.shown(staleRemaining, staleDone)?.key)
        assertEquals(2 to 2, session.position(staleRemaining, staleDone))
    }

    private fun sub(key: String, cardId: Long, plan: SubquestionPlan, demand: Demand = Demand.Medium) =
        Subquestion(key = key, cardId = cardId, plan = plan, demand = demand)
}
