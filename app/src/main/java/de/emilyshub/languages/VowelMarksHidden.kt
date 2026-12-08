package de.emilyshub.languages

import de.emilyshub.data.InputText

/**
 * When the practice of a language asks the side in it without its vowel marks (SPEC.md §15; #154, #174): [Never], the
 * default; [WhenSure], for a card whose way asked is "sicher" ([Prompt.sure]), as a tutor writes the words known without
 * them; or [Always]. Uncovered, and asked from its back, the card is always shown as it is. Stored as [stored].
 */
enum class VowelMarksHidden(val stored: String) {
    Never("never"),
    WhenSure("when_sure"),
    Always("always"),
    ;

    /** Whether the question of [prompt] leaves out its vowel marks while it is covered: only ever for vocab fronts. */
    fun hides(prompt: Prompt): Boolean = !prompt.reverse && !prompt.isCloze && when (this) {
        Never -> false
        WhenSure -> prompt.sure
        Always -> true
    }

    /** The question of [prompt] as the practice shows it: without its vowel marks where [hides] says so, unless [uncovered]. */
    fun question(prompt: Prompt, uncovered: Boolean): String =
        if (!uncovered && hides(prompt)) InputText.withoutVowelMarks(prompt.question) else prompt.question

    companion object {
        /** The choice stored as [text]; anything else counts as [Never], the default. */
        fun of(text: String): VowelMarksHidden = entries.firstOrNull { it.stored == text } ?: Never
    }
}
