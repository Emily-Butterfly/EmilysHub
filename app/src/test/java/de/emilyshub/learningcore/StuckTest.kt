package de.emilyshub.learningcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Domain-independent "hakt" detection (ADR 0005; #196): at least 4 "Nochmal" among the last 8 answers
 * of a subquestion, excluding its very first answer.
 */
class StuckTest {

    @Test
    fun `a subquestion hakt from 4 Again among its last 8 answers excluding the first, not from 3`() {
        assertFalse(Stuck.isStuck(entries(Rating.Good, Rating.Again, Rating.Again, Rating.Again, Rating.Good, Rating.Good, Rating.Good, Rating.Good, Rating.Good)))
        assertTrue(Stuck.isStuck(entries(Rating.Good, Rating.Again, Rating.Again, Rating.Again, Rating.Again, Rating.Good, Rating.Good, Rating.Good, Rating.Good)))
    }

    @Test
    fun `the very first answer does not count`() {
        assertFalse(Stuck.isStuck(entries(Rating.Again, Rating.Again, Rating.Again, Rating.Again)))
        assertTrue(Stuck.isStuck(entries(Rating.Again, Rating.Again, Rating.Again, Rating.Again, Rating.Again)))
    }

    @Test
    fun `stuckKeys and stuckCards group by subquestion key and roll up to card ids`() {
        val c1a = entries(Rating.Good, Rating.Again, Rating.Again, cardId = 1, key = "1:cloze1")
        val c1b = entries(Rating.Good, Rating.Again, Rating.Again, Rating.Again, Rating.Again, cardId = 1, key = "1:cloze2")
        val c2a = entries(Rating.Good, Rating.Good, cardId = 2, key = "2:cloze1")
        val all = (c1a + c1b + c2a).reversed()

        assertEquals(setOf("1:cloze2"), Stuck.stuckKeys(all))
        assertEquals(setOf(1L), Stuck.stuckCards(all))
    }

    private fun entries(vararg ratings: Rating, cardId: Long = 1, key: String = "1:a"): List<ReviewLogEntry<String>> =
        ratings.mapIndexed { i, rating ->
            ReviewLogEntry(
                id = i + 1L,
                cardId = cardId,
                key = key,
                at = Instant.parse("2026-11-01T09:00:00Z").plusSeconds(86_400L * i),
                grade = rating.grade,
            )
        }
}
