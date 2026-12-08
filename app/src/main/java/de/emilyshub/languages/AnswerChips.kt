package de.emilyshub.languages

import de.emilyshub.data.InputText

/**
 * Configurable ending and pattern chips (e.g. `-u / -a / -i / -un / -an / -in` or Arabic Harakāt `ـُ / ـَ / ـِ`)
 * offered as thumb-friendly keyboard input helpers for grammar cloze cards (#203).
 */
object AnswerChips {
    /** Preset for Latin-transcribed Arabic case endings (Iʿrāb). */
    const val CASE_ENDINGS_LATIN = "-u / -a / -i / -un / -an / -in"

    /** Preset for Arabic case ending vowel marks (Harakāt & Tanwīn). */
    const val CASE_ENDINGS_ARABIC = "ـُ / ـَ / ـِ / ـٌ / ـً / ـٍ"

    private val SEPARATORS = Regex("[/,;|،؛\\n]+")
    private const val TATWEEL = "\u0640"

    /** Parses [raw] into distinct visible chip labels, preserving order. */
    fun parse(raw: String): List<String> = raw
        .split(SEPARATORS)
        .map(InputText::singleLine)
        .filter(InputText::isVisible)
        .distinct()

    /** Formats [chips] into canonical slash-separated storage text. */
    fun format(chips: List<String>): String = chips
        .map(InputText::singleLine)
        .filter(InputText::isVisible)
        .distinct()
        .joinToString(" / ")

    /**
     * Applies tapping [chip] to the current [typed] input:
     * - If [chip] is a pure Arabic vowel/shadda mark chip (optionally with a display tatweel `ـ`) and [typed] already
     *   contains a word stem (not empty and not another chip), appends the mark to [typed].
     * - Otherwise sets the input to [chip] (replacing any previously tapped chip).
     */
    fun applyTap(typed: String, chip: String, allChips: List<String>): String {
        val isPureMarkChip = InputText.hasVowelMarks(chip) && InputText.withoutVowelMarks(chip).isEmpty()
        if (isPureMarkChip && typed.isNotEmpty() && typed !in allChips && InputText.withoutVowelMarks(typed).isNotEmpty()) {
            return typed + chip.replace(TATWEEL, "")
        }
        return chip
    }
}
