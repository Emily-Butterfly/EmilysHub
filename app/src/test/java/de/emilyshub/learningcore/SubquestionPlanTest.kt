package de.emilyshub.learningcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Domain-independent FSRS-6 scheduling and subquestion plan (ADR 0005; #196):
 * stability, difficulty, first/last review, due date, interval, and "sicher" (from 21 days).
 */
class SubquestionPlanTest {

    private val day1 = LocalDate.parse("2026-11-01")

    @Test
    fun `a new subquestion has no memory, is not due and not sure`() {
        val plan = SubquestionPlan()
        assertTrue(plan.isNew)
        assertNull(plan.memory)
        assertFalse(plan.isSure)
        assertFalse(plan.dueOn(day1))
    }

    @Test
    fun `answering Good schedules stability, difficulty, first and last review, due date and interval`() {
        val after = SubquestionPlan().answered(Rating.Good, day1)
        assertFalse(after.isNew)
        assertEquals(2.3065, checkNotNull(after.stability), TOLERANCE)
        assertEquals(2.1181, checkNotNull(after.difficulty), TOLERANCE)
        assertEquals(day1, after.firstReview)
        assertEquals(day1, after.lastReview)
        assertEquals(2, after.interval)
        assertEquals(day1.plusDays(2), after.due)
        assertFalse(after.dueOn(day1.plusDays(1)))
        assertTrue(after.dueOn(day1.plusDays(2)))
        assertTrue(after.dueOn(day1.plusDays(3)))
    }

    @Test
    fun `answering Again always schedules due for the next day regardless of FSRS interval`() {
        val reviewed = SubquestionPlan()
            .answered(Rating.Good, day1)
            .answered(Rating.Good, day1.plusDays(2))
        // After 11 days, FSRS Again gives stability 1.5383 (raw interval 2), but Again must be due tomorrow (1 day).
        val forgotten = reviewed.answered(Rating.Again, day1.plusDays(13))
        assertEquals(1, forgotten.interval)
        assertEquals(day1.plusDays(14), forgotten.due)
        assertEquals(1.5383, checkNotNull(forgotten.stability), TOLERANCE)
        assertEquals(7.3922, checkNotNull(forgotten.difficulty), TOLERANCE)
    }

    @Test
    fun `countsAsNew false leaves firstReview unset for a new subquestion`() {
        val after = SubquestionPlan().answered(Rating.Good, day1, countsAsNew = false)
        assertNull(after.firstReview)
        assertEquals(day1, after.lastReview)
        assertFalse(after.isNew)
        // A later review does not retroactively set firstReview because the subquestion is no longer new.
        val later = after.answered(Rating.Good, day1.plusDays(2), countsAsNew = true)
        assertNull(later.firstReview)
    }

    @Test
    fun `a subquestion is sure from 21 days interval on, not at 20`() {
        assertFalse(SubquestionPlan(interval = 20).isSure)
        assertTrue(SubquestionPlan(interval = 21).isSure)
        assertTrue(SubquestionPlan(interval = 46).isSure)
        assertEquals(21, SubquestionPlan.SURE_DAYS)
    }

    @Test
    fun `intervals previews the planned interval in days for every rating`() {
        val preview = SubquestionPlan().intervals(day1)
        assertEquals(mapOf(Rating.Again to 1, Rating.Hard to 1, Rating.Good to 2, Rating.Easy to 8), preview)
    }

    private companion object {
        const val TOLERANCE = 0.0001
    }
}
