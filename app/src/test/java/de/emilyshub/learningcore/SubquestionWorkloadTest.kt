package de.emilyshub.learningcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Domain-independent Tagespensum planning (ADR 0005; #196):
 * sibling rules (at most 1 new subquestion per card/day; non-revealing due siblings allowed on the same day;
 * mutually revealing siblings blocked on the same day), Schontag (no new subquestions), Anspruch filter,
 * missed-today selection, and round balance.
 */
class SubquestionWorkloadTest {

    private val today = LocalDate.parse("2026-11-12")
    private val yesterday = today.minusDays(1)
    private val zone = ZoneId.of("Europe/Berlin")

    private val dueOrder = compareBy<Subquestion<String>>({ it.plan.due }, { it.cardId }, { it.key })
    private val newOrder = compareBy<Subquestion<String>>({ it.cardId }, { it.key })

    @Test
    fun `at most one new subquestion of the same card enters the workload per day`() {
        val items = listOf(
            sub("1:a", cardId = 1, plan = SubquestionPlan()),
            sub("1:b", cardId = 1, plan = SubquestionPlan()),
            sub("2:a", cardId = 2, plan = SubquestionPlan()),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 5, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:a", "2:a"), workload.remaining.map { it.key })
        assertEquals(2, workload.newCount)
    }

    @Test
    fun `a card that already had a new subquestion answered today gets no second new subquestion today`() {
        val answeredNewToday = SubquestionPlan().answered(Rating.Good, today)
        val items = listOf(
            sub("1:a", cardId = 1, plan = answeredNewToday),
            sub("1:b", cardId = 1, plan = SubquestionPlan()),
            sub("2:a", cardId = 2, plan = SubquestionPlan()),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 5, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("2:a"), workload.remaining.map { it.key })
        assertEquals(listOf("1:a"), workload.doneToday.map { it.key })
    }

    @Test
    fun `non-revealing due subquestions of the same card may appear on the same day`() {
        val duePlan = SubquestionPlan(stability = 2.0, difficulty = 5.0, firstReview = yesterday.minusDays(5), lastReview = yesterday.minusDays(2), due = yesterday, interval = 2)
        val items = listOf(
            sub("1:row1", cardId = 1, plan = duePlan, conflictKey = null),
            sub("1:row2", cardId = 1, plan = duePlan, conflictKey = null),
            sub("1:row3", cardId = 1, plan = duePlan, conflictKey = null),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 5, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:row1", "1:row2", "1:row3"), workload.remaining.map { it.key })
        assertEquals(3, workload.dueCount)
    }

    @Test
    fun `mutually revealing due subquestions of the same card do not appear on the same day`() {
        val duePlan = SubquestionPlan(stability = 2.0, difficulty = 5.0, firstReview = yesterday.minusDays(5), lastReview = yesterday.minusDays(2), due = yesterday, interval = 2)
        val items = listOf(
            sub("1:1-front", cardId = 1, plan = duePlan, conflictKey = "vocab"),
            sub("1:2-back", cardId = 1, plan = duePlan, conflictKey = "vocab"),
            sub("2:row1a", cardId = 2, plan = duePlan, conflictKey = "row1"),
            sub("2:row1b", cardId = 2, plan = duePlan, conflictKey = "row1"),
            sub("2:row2", cardId = 2, plan = duePlan, conflictKey = "row2"),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 5, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:1-front", "2:row1a", "2:row2"), workload.remaining.map { it.key })
    }

    @Test
    fun `a due non-revealing subquestion still allows one new non-revealing subquestion of the same card today`() {
        val duePlan = SubquestionPlan(stability = 2.0, difficulty = 5.0, firstReview = yesterday.minusDays(5), lastReview = yesterday.minusDays(2), due = today, interval = 2)
        val items = listOf(
            sub("1:due", cardId = 1, plan = duePlan, conflictKey = null),
            sub("1:new1", cardId = 1, plan = SubquestionPlan(), conflictKey = null),
            sub("1:new2", cardId = 1, plan = SubquestionPlan(), conflictKey = null),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 5, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:due", "1:new1"), workload.remaining.map { it.key })
    }

    @Test
    fun `a due revealing subquestion blocks a new sibling with the same conflictKey`() {
        val duePlan = SubquestionPlan(stability = 2.0, difficulty = 5.0, firstReview = yesterday.minusDays(5), lastReview = yesterday.minusDays(2), due = today, interval = 2)
        val items = listOf(
            sub("1:front", cardId = 1, plan = duePlan, conflictKey = "vocab"),
            sub("1:back", cardId = 1, plan = SubquestionPlan(), conflictKey = "vocab"),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 5, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:front"), workload.remaining.map { it.key })
    }

    @Test
    fun `on a Schontag no new subquestions enter the workload while due ones remain`() {
        val duePlan = SubquestionPlan(stability = 2.0, difficulty = 5.0, firstReview = yesterday.minusDays(5), lastReview = yesterday.minusDays(2), due = today, interval = 2)
        val items = listOf(
            sub("1:due", cardId = 1, plan = duePlan),
            sub("2:new", cardId = 2, plan = SubquestionPlan()),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 10, today = today, restDay = true, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:due"), workload.remaining.map { it.key })
        assertEquals(0, workload.newCount)
        assertEquals(1, workload.dueCount)
    }

    @Test
    fun `demand filter EasyOnly keeps only Easy subquestions`() {
        val items = listOf(
            sub("1:easy", cardId = 1, plan = SubquestionPlan(), demand = Demand.Easy),
            sub("2:medium", cardId = 2, plan = SubquestionPlan(), demand = Demand.Medium),
            sub("3:hard", cardId = 3, plan = SubquestionPlan(), demand = Demand.Hard),
        )
        val workload = SubquestionWorkload.of(items, newPerDay = 10, today = today, dueOrder = dueOrder, newOrder = newOrder)
        assertEquals(listOf("1:easy"), workload.filtered(DemandFilter.EasyOnly).remaining.map { it.key })
        assertEquals(listOf("1:easy", "2:medium", "3:hard"), workload.filtered(DemandFilter.All).remaining.map { it.key })
    }

    @Test
    fun `missed subquestions collects today Again items still open and round balance counts first answers`() {
        val items = listOf(
            sub("1:a", cardId = 1, plan = SubquestionPlan().answered(Rating.Again, today)),
            sub("2:a", cardId = 2, plan = SubquestionPlan().answered(Rating.Good, today)),
        )
        val t1 = Instant.parse("2026-11-12T08:00:00Z")
        val reviews = listOf(
            ReviewLogEntry(1L, 1L, "1:a", t1, Rating.Again.grade),
            ReviewLogEntry(2L, 2L, "2:a", t1.plusSeconds(10), Rating.Again.grade),
            ReviewLogEntry(3L, 2L, "2:a", t1.plusSeconds(20), Rating.Good.grade),
        )
        val missed = MissedSubquestions.of(items, reviews, today, zone)
        assertEquals(listOf("1:a", "2:a"), missed.items.map { it.key })
        assertEquals(setOf("1:a"), missed.open)

        val missedWorkload = SubquestionWorkload.ofMissed(missed, askedInRound = emptyList())
        assertEquals(listOf("1:a"), missedWorkload.remaining.map { it.key })
        assertEquals(listOf("2:a"), missedWorkload.doneToday.map { it.key })

        val balance = RoundBalance.of(listOf("1:a", "2:a"), reviews, today, zone)
        assertEquals(RoundBalance(known = 0, again = 2), balance)
    }

    @Test
    fun `selection workload respects conflict keys and leaves non-conflicting siblings open`() {
        val answeredToday = SubquestionPlan().answered(Rating.Good, today)
        val items = listOf(
            sub("1:front", cardId = 1, plan = answeredToday, conflictKey = "vocab"),
            sub("1:back", cardId = 1, plan = SubquestionPlan(), conflictKey = "vocab"),
            sub("2:row1", cardId = 2, plan = answeredToday, conflictKey = null),
            sub("2:row2", cardId = 2, plan = SubquestionPlan(), conflictKey = null),
        )
        val selection = SubquestionWorkload.ofSelection(items, askedInRound = emptyList(), today = today)
        assertEquals(listOf("2:row2"), selection.remaining.map { it.key })
        assertEquals(listOf("1:front", "2:row1"), selection.doneToday.map { it.key })
        assertFalse(selection.done)
        assertTrue(DemandFilter.EasyOnly.matches(Demand.Easy))
        assertFalse(DemandFilter.EasyOnly.matches(Demand.Medium))
    }

    private fun sub(
        key: String,
        cardId: Long,
        plan: SubquestionPlan,
        demand: Demand = Demand.Medium,
        conflictKey: String? = null,
    ) = Subquestion(key = key, cardId = cardId, plan = plan, demand = demand, conflictKey = conflictKey)
}
