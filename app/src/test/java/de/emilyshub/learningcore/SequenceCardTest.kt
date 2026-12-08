package de.emilyshub.learningcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for [SequenceCard] and [SequenceEvaluator] (#204):
 * serialization/parsing, deterministic non-trivial shuffling via [LearningRandom],
 * FSRS rating suggestion, and sentence word-splitting for Sprachen examples.
 */
class SequenceCardTest {

    @Test
    fun `serialize and parse round-trip preserves prompt, steps, quotes, backslashes, and Arabic`() {
        val original = SequenceCard(
            prompt = "Erregungsleitung am Herzen (\"Reizleitung\")",
            steps = listOf(
                "Sinusknoten",
                "AV-Knoten",
                "His-Bündel \\ Stamm",
                "Tawara-Schenkel",
                "Purkinje-Fasern",
            ),
        )
        val raw = original.serialize()
        val parsed = SequenceCard.parse(raw)
        assertEquals(original, parsed)

        val arabic = SequenceCard(
            prompt = "",
            steps = listOf("كَتَبَ", "الطَّالِبُ", "الدَّرْسَ"),
        )
        assertEquals(arabic, SequenceCard.parse(arabic.serialize()))
    }

    @Test
    fun `parse rejects blank, malformed, single-step, or blank-step payloads`() {
        assertNull(SequenceCard.parse(""))
        assertNull(SequenceCard.parse("not json"))
        assertNull(SequenceCard.parse("""{"prompt":"x","steps":["only one"]}"""))
        assertNull(SequenceCard.parse("""{"prompt":"x","steps":["A","   "]}"""))
        assertNull(SequenceCard.parse("""{"prompt":"x"}"""))
    }

    @Test
    fun `plainText joins prompt and steps for display and search`() {
        val withPrompt = SequenceCard("xABCDE-Schema", listOf("x", "A", "B", "C", "D", "E"))
        assertEquals("xABCDE-Schema\nx → A → B → C → D → E", withPrompt.plainText)

        val withoutPrompt = SequenceCard("", listOf("Depolarisation", "Repolarisation"))
        assertEquals("Depolarisation → Repolarisation", withoutPrompt.plainText)
    }

    @Test
    fun `shuffled is deterministic for the same seed and always differs from original when distinct`() {
        val card = SequenceCard(
            prompt = "Nerven-AP",
            steps = listOf("Ruhepotenzial", "Depolarisation", "Overshoot", "Repolarisation", "Hyperpolarisation"),
        )
        val first = card.shuffled(LearningRandom.seeded(17L))
        val second = card.shuffled(LearningRandom.seeded(17L))
        assertEquals(first, second)
        assertEquals(card.steps.toSet(), first.map { it.text }.toSet())
        assertNotEquals(card.steps, first.map { it.text })
    }

    @Test
    fun `shuffled still produces non-trivial order even if random always returns identity swap`() {
        val identityRandom = object : LearningRandom {
            override fun nextInt(bound: Int): Int = bound - 1
            override fun nextDouble(): Double = 0.0
        }
        val twoSteps = SequenceCard("", listOf("Schritt 1", "Schritt 2"))
        val shuffled = twoSteps.shuffled(identityRandom)
        assertEquals(listOf("Schritt 2", "Schritt 1"), shuffled.map { it.text })
    }

    @Test
    fun `evaluator suggests Good when all items are in exact order, including swapped duplicates`() {
        val expected = listOf("die", "Katze", "sieht", "die", "Maus")
        val exact = SequenceEvaluator.evaluate(expected, expected)
        assertTrue(exact.isAllCorrect)
        assertFalse(exact.isSingleSwap)
        assertEquals(0, exact.errorCount)
        assertEquals(Rating.Good, exact.suggestedRating)
        assertEquals(List(5) { true }, exact.correctPositions)

        // Swapping the two identical "die" items (distinct ids, identical text) is still all correct.
        val itemsWithSwappedDuplicates = listOf(
            SequenceItem(3, "die"),
            SequenceItem(1, "Katze"),
            SequenceItem(2, "sieht"),
            SequenceItem(0, "die"),
            SequenceItem(4, "Maus"),
        )
        val dupEval = SequenceEvaluator.evaluate(expected, itemsWithSwappedDuplicates)
        assertEquals(Rating.Good, dupEval.suggestedRating)
        assertTrue(dupEval.isAllCorrect)
    }

    @Test
    fun `evaluator suggests Hard for a single swap (adjacent or non-adjacent)`() {
        val expected = listOf("Sinusknoten", "AV-Knoten", "His-Bündel", "Tawara-Schenkel", "Purkinje-Fasern")

        // Adjacent inversion: AV-Knoten <-> His-Bündel
        val adjacentSwap = listOf("Sinusknoten", "His-Bündel", "AV-Knoten", "Tawara-Schenkel", "Purkinje-Fasern")
        val adjacentEval = SequenceEvaluator.evaluate(expected, adjacentSwap)
        assertFalse(adjacentEval.isAllCorrect)
        assertTrue(adjacentEval.isSingleSwap)
        assertEquals(Rating.Hard, adjacentEval.suggestedRating)
        assertEquals(listOf(true, false, false, true, true), adjacentEval.correctPositions)

        // Single non-adjacent swap: Sinusknoten <-> Purkinje-Fasern
        val distantSwap = listOf("Purkinje-Fasern", "AV-Knoten", "His-Bündel", "Tawara-Schenkel", "Sinusknoten")
        val distantEval = SequenceEvaluator.evaluate(expected, distantSwap)
        assertTrue(distantEval.isSingleSwap)
        assertEquals(Rating.Hard, distantEval.suggestedRating)
        assertEquals(listOf(false, true, true, true, false), distantEval.correctPositions)
    }

    @Test
    fun `evaluator suggests Again for two swaps, cyclic shifts, or incomplete answers`() {
        val expected = listOf("A", "B", "C", "D")

        // Two swaps: B<->A and D<->C
        val twoSwaps = SequenceEvaluator.evaluate(expected, listOf("B", "A", "D", "C"))
        assertFalse(twoSwaps.isSingleSwap)
        assertEquals(Rating.Again, twoSwaps.suggestedRating)

        // 3-cycle: B, C, A, D (needs 2 swaps)
        val threeCycle = SequenceEvaluator.evaluate(expected, listOf("B", "C", "A", "D"))
        assertFalse(threeCycle.isSingleSwap)
        assertEquals(Rating.Again, threeCycle.suggestedRating)

        // Incomplete
        val incomplete = SequenceEvaluator.evaluate(expected, listOf("A", "B"))
        assertFalse(incomplete.isSingleSwap)
        assertEquals(Rating.Again, incomplete.suggestedRating)
    }

    @Test
    fun `sentence splitting derives words from example without duplicating text and requires at least 2 distinct words`() {
        assertEquals(
            listOf("كَتَبَ", "الطَّالِبُ", "الدَّرْسَ"),
            SequenceCard.wordsOf("  كَتَبَ   الطَّالِبُ\tالدَّرْسَ  "),
        )
        val card = SequenceCard.fromSentence("Der Hund bellt laut.", prompt = "Satzbau")
        assertNotNull(card)
        assertEquals("Satzbau", card!!.prompt)
        assertEquals(listOf("Der", "Hund", "bellt", "laut."), card.steps)

        assertFalse(SequenceCard.canBuildFromSentence(""))
        assertFalse(SequenceCard.canBuildFromSentence("Einzelwort"))
        assertFalse(SequenceCard.canBuildFromSentence("ha ha"))
        assertTrue(SequenceCard.canBuildFromSentence("Guten Morgen!"))
    }
}
