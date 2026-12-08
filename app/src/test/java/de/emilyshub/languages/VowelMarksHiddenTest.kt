package de.emilyshub.languages

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * When the question leaves out the vowel marks (SPEC.md §15; #174): never, for a card whose way asked is sure (an
 * interval planned last of 21 days or more), or always; uncovered, and asked from its back, always with them (#154).
 */
class VowelMarksHiddenTest {

    private val voweled = "كَتَبَ"
    private val bare = "كتب"

    /** The card asked from its front, with the interval planned last for that way, none while new. */
    private fun front(interval: Int?) = Prompt(
        Card(languageId = 1, front = voweled, back = "schreiben"),
        CardPrompt(cardId = 0, promptKey = CardPrompt.FRONT, position = 0, interval = interval),
    )

    /** The card asked from its back, its front sure and its back with the interval [reverseInterval]. */
    private fun back(reverseInterval: Int?) = Prompt(
        Card(languageId = 1, front = voweled, back = "schreiben", bothWays = reverseInterval != null),
        CardPrompt(cardId = 0, promptKey = CardPrompt.BACK, position = 1, interval = reverseInterval),
    )

    @Test
    fun `never, sure or unsure, the question has its vowel marks`() {
        assertEquals(voweled, VowelMarksHidden.Never.question(front(interval = 60), uncovered = false))
        assertEquals(voweled, VowelMarksHidden.Never.question(front(interval = 3), uncovered = false))
        assertEquals(voweled, VowelMarksHidden.Never.question(front(interval = null), uncovered = false))
    }

    @Test
    fun `for sure cards, a sure card is asked without them, an unsure or new one with them`() {
        assertEquals(bare, VowelMarksHidden.WhenSure.question(front(interval = 60), uncovered = false))
        assertEquals(voweled, VowelMarksHidden.WhenSure.question(front(interval = 3), uncovered = false))
        assertEquals(voweled, VowelMarksHidden.WhenSure.question(front(interval = null), uncovered = false))
    }

    @Test
    fun `for sure cards, sure begins at 21 days`() {
        assertEquals(voweled, VowelMarksHidden.WhenSure.question(front(interval = 20), uncovered = false))
        assertEquals(bare, VowelMarksHidden.WhenSure.question(front(interval = 21), uncovered = false))
    }

    @Test
    fun `always, sure or unsure, the question has none`() {
        assertEquals(bare, VowelMarksHidden.Always.question(front(interval = 60), uncovered = false))
        assertEquals(bare, VowelMarksHidden.Always.question(front(interval = 3), uncovered = false))
        assertEquals(bare, VowelMarksHidden.Always.question(front(interval = null), uncovered = false))
    }

    @Test
    fun `uncovered, it has them whatever was chosen`() {
        VowelMarksHidden.entries.forEach { choice ->
            assertEquals(choice.name, voweled, choice.question(front(interval = 60), uncovered = true))
            assertEquals(choice.name, voweled, choice.question(front(interval = 3), uncovered = true))
        }
    }

    @Test
    fun `asked from its back, nothing changes, sure or not`() {
        VowelMarksHidden.entries.forEach { choice ->
            assertEquals(choice.name, "schreiben", choice.question(back(reverseInterval = 60), uncovered = false))
            assertEquals(choice.name, "schreiben", choice.question(back(reverseInterval = 3), uncovered = false))
        }
    }

    @Test
    fun `for sure cards, only the way asked counts, not the other`() {
        // Its back sure, its front not: asked from its front, with them.
        val card = CardWithPrompts(
            Card(languageId = 1, front = voweled, back = "schreiben", bothWays = true),
            listOf(
                CardPrompt(cardId = 0, promptKey = CardPrompt.FRONT, position = 0, interval = 5),
                CardPrompt(cardId = 0, promptKey = CardPrompt.BACK, position = 1, interval = 40),
            ),
        )
        assertEquals(voweled, VowelMarksHidden.WhenSure.question(checkNotNull(card.prompt(CardPrompt.FRONT)), uncovered = false))
    }

    @Test
    fun `stored as a word, which an unknown one reads as never`() {
        assertEquals(listOf("never", "when_sure", "always"), VowelMarksHidden.entries.map { it.stored })
        VowelMarksHidden.entries.forEach { assertEquals(it, VowelMarksHidden.of(it.stored)) }
        assertEquals(VowelMarksHidden.Never, VowelMarksHidden.of("sometimes"))
    }
}
