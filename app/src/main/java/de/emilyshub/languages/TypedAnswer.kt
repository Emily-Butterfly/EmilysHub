package de.emilyshub.languages

import de.emilyshub.data.InputText

/**
 * How an answer typed in the practice compares with the side asked for (SPEC.md §15; #153): only a suggestion, the
 * rating stays with the person. Compared as the search compares ([InputText.searchable]): case, spaces at the edges and
 * Arabic vowel marks do not count. Of a side with several meanings split by comma or semicolon ("Buch, Heft"), one is
 * enough, as is all of it.
 */
enum class TypedAnswer {
    /** The same, but for case and spaces. */
    Right,

    /** The same but for the Arabic vowel marks, which the person may want to see (tolerant mode). */
    RightButMarks,

    /** Consonants match, but Arabic vowel marks (Harakāt) or Shadda are missing or wrong in strict mode (#203). */
    WrongMarks,

    Wrong,
    ;

    companion object {
        /** What splits a side into its meanings: comma and semicolon, also as Arabic writes them. */
        private val MEANINGS = Regex("[,;،؛]")

        /**
         * How [typed] compares with [answer], the side asked for. With [strictMarks] (#203), missing or wrong Arabic
         * vowel marks (Harakāt) or Shadda yield [WrongMarks] instead of [RightButMarks].
         */
        fun check(typed: String, answer: String, strictMarks: Boolean = false): TypedAnswer {
            val given = InputText.singleLine(typed)
            if (!InputText.isVisible(given)) return Wrong
            val meanings = (answer.split(MEANINGS) + answer).map(InputText::singleLine).filter(InputText::isVisible)
            return meanings.minOfOrNull { compare(given, it, strictMarks) } ?: Wrong
        }

        /**
         * How [typed] compares with the expected [answers] of a cloze Teilfrage (#203): a single answer delegates to
         * [check]; multiple distinct blanks in the same group match space- or comma-separated.
         */
        fun checkAll(typed: String, answers: List<String>, strictMarks: Boolean = false): TypedAnswer {
            val given = InputText.singleLine(typed)
            if (!InputText.isVisible(given) || answers.isEmpty()) return Wrong
            val clean = answers.map(InputText::singleLine).filter(InputText::isVisible)
            if (clean.isEmpty()) return Wrong
            if (clean.size == 1 || clean.distinct().size == 1) {
                return check(given, clean.first(), strictMarks)
            }
            return listOf(clean.joinToString(" "), clean.joinToString(", "))
                .minOf { compare(given, it, strictMarks) }
        }

        private fun compare(given: String, meaning: String, strictMarks: Boolean): TypedAnswer = when {
            spelt(given) == spelt(meaning) -> Right
            InputText.searchable(given) == InputText.searchable(meaning) ->
                if (strictMarks) WrongMarks else RightButMarks
            else -> Wrong
        }

        /** [text] as compared with its marks: as the search has it, but with them; the tatweel only stretches a word. */
        private fun spelt(text: String) = InputText.comparable(text).replace("ß", "ss").replace(TATWEEL, "")

        private const val TATWEEL = "\u0640"
    }
}
