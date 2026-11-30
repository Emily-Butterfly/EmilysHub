package de.emilyshub.languages

import de.emilyshub.data.InputText
import java.util.Locale

/**
 * The Wurzel of a card (SPEC.md §15; #172): one or more roots, those of a phrase split by "/", each compared without
 * its separators, spaces and vowel marks, so that "ك-ت-ب", "ك ت ب" and "كتب" are one root; and the Wortfamilie, the
 * other cards of the language with a root in common.
 */
object Roots {
    /** What splits the roots of a phrase. */
    const val SEPARATOR = '/'

    /** The most cards of a Wortfamilie shown. */
    const val FAMILY_MAX = 5

    /** The names of the languages whose cards show their roots until chosen otherwise: Arabic, in German or English. */
    private val ROOTED = setOf("arabisch", "arabic")

    /** Whether the cards of the language named [name] show their roots until chosen otherwise: for Arabic. */
    fun shownByDefault(name: String): Boolean = InputText.singleLine(name).lowercase(Locale.GERMAN) in ROOTED

    /** The roots of [field], each as compared ([compact]), those that come to nothing left out. */
    fun of(field: String): List<String> = field.split(SEPARATOR).map(::compact).filter(String::isNotEmpty)

    /** [root] as roots are compared: as the search compares, without vowel marks, and only its letters and digits. */
    fun compact(root: String): String = InputText.searchable(root).filter(Char::isLetterOrDigit)

    /** Whether [a] and [b] have a root in common. */
    fun shared(a: String, b: String): Boolean {
        val roots = of(a)
        return roots.isNotEmpty() && of(b).any { it in roots }
    }

    /** Whether [word], a word of a search, stands in one of the roots of [field], its separators aside. */
    fun finds(word: String, field: String): Boolean {
        val compact = compact(word)
        return compact.isNotEmpty() && of(field).any { compact in it }
    }

    /**
     * The Wortfamilie of the root [root] among [cards]: those of the language [languageId] but [except] with a root in
     * common, by front, [FAMILY_MAX] at most.
     */
    fun family(root: String, languageId: Long, except: Long?, cards: List<Card>): List<Card> {
        if (of(root).isEmpty()) return emptyList()
        return cards.filter { it.languageId == languageId && it.id != except && shared(root, it.root) }
            .sortedWith(compareBy(InputText.byName) { it.front })
            .take(FAMILY_MAX)
    }
}
