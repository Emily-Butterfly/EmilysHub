package de.emilyshub.learningcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Injectable randomness seam at the boundary of the learning core (ADR 0005; #196),
 * enabling deterministic shuffling, exercise generators, and control-case selection in tests.
 */
class LearningRandomTest {

    @Test
    fun `seeded random produces identical sequences, shuffles and picks for the same seed`() {
        val a = LearningRandom.seeded(42L)
        val b = LearningRandom.seeded(42L)

        val intsA = List(10) { a.nextInt(100) }
        val intsB = List(10) { b.nextInt(100) }
        assertEquals(intsA, intsB)

        val rangeA = List(10) { a.nextInt(5, 15) }
        val rangeB = List(10) { b.nextInt(5, 15) }
        assertEquals(rangeA, rangeB)
        assertTrue(rangeA.all { it in 5 until 15 })

        val doublesA = List(10) { a.nextDouble() }
        val doublesB = List(10) { b.nextDouble() }
        assertEquals(doublesA, doublesB)
        assertTrue(doublesA.all { it >= 0.0 && it < 1.0 })

        val items = listOf("a", "b", "c", "d", "e", "f")
        val shuffledA = a.shuffled(items)
        val shuffledB = b.shuffled(items)
        assertEquals(shuffledA, shuffledB)
        assertEquals(items.toSet(), shuffledA.toSet())
        assertEquals(a.pick(items), b.pick(items))
    }

    @Test
    fun `different seeds produce distinct shuffles`() {
        val items = (1..20).toList()
        val s1 = LearningRandom.seeded(1L).shuffled(items)
        val s2 = LearningRandom.seeded(2L).shuffled(items)
        assertNotEquals(s1, s2)
        assertEquals(items.toSet(), s1.toSet())
        assertEquals(items.toSet(), s2.toSet())
    }

    @Test
    fun `system random returns values within bounds`() {
        val random = LearningRandom.System
        repeat(20) {
            assertTrue(random.nextInt(10) in 0 until 10)
            assertTrue(random.nextInt(3, 7) in 3 until 7)
            val d = random.nextDouble()
            assertTrue(d >= 0.0 && d < 1.0)
        }
        val items = listOf(1, 2, 3)
        assertEquals(items.toSet(), random.shuffled(items).toSet())
        assertTrue(random.pick(items) in items)
    }

    @Test
    fun `shuffled handles empty and single-element lists without touching the generator`() {
        val throwing = object : LearningRandom {
            override fun nextInt(bound: Int): Int = error("should not be called")
            override fun nextDouble(): Double = error("should not be called")
        }
        assertEquals(emptyList<String>(), throwing.shuffled(emptyList<String>()))
        assertEquals(listOf("only"), throwing.shuffled(listOf("only")))
    }
}
