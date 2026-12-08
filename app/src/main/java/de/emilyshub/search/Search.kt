package de.emilyshub.search

import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.languages.Roots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext

/** The areas the search looks through, in the order their results show in. */
enum class SearchArea { Routines, Todos, Wishes, Notes, Bookings, Subscriptions, Lessons, Cards, Learning, LearningExams, Inbox }

/** An entry found, by its [title], and its [date] where it has one, such as a lesson or exam: [targetId] opens it in its area. */
data class SearchHit(val id: Long, val title: String, val date: LocalDate? = null, val targetId: Long = id)

/** What was found in one [area], by title, and how many [more] there are beyond those shown. */
data class SearchGroup(val area: SearchArea, val hits: List<SearchHit>, val more: Int = 0)

/**
 * The search over all areas (SPEC.md §8): routines, to-dos, wishes and notes, by their titles, descriptions, the text
 * of notes and their tags; the bookings of the household book (SPEC.md §13), by their descriptions and categories; and
 * its Abos, by their names and notes; and the lessons of Sprachen (SPEC.md §15), by their notes, topics and teachers,
 * each by its language and teacher, the newest first; the cards of the Vokabeltrainer, by their front, back,
 * transcription, note and Beispielsatz (#155), and while its language shows it by its Wurzel, with or without its
 * separators (#172; [Roots.finds]), each by its sides and language (#107); and the entries of the Eingang
 * (SPEC.md §16), by their text, each by its first line, the newest first. Every word typed has to be there, in whatever
 * case, and however its letters were typed, as [InputText.searchable] compares. The database looks for the longest
 * word, as a value of the query, its wildcards escaped; as it tells case apart in letters such as "Ü", and may hold
 * them in two parts, those stand for anything there, and what it finds is then looked at closely here. [database] is
 * only called on [io].
 */
class Search(
    private val database: () -> HubDatabase,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    /** What [typed] finds, area by area, those with nothing left out; nothing for nothing typed. */
    suspend fun find(typed: String): List<SearchGroup> = withContext(io) {
        val words = InputText.searchable(InputText.singleLine(typed).take(MAX_LENGTH)).split(' ').filter(String::isNotEmpty)
        if (words.isEmpty()) return@withContext emptyList()
        // "ß" beyond ASCII stands for anything, so that an "ss" typed finds one.
        val longest = words.maxBy { it.length }
        val pattern = patternFor(longest.replace("ss", "ß"))
        val dao = database().search()
        val found = mapOf(
            SearchArea.Routines to dao.routines(pattern),
            SearchArea.Todos to dao.todos(pattern),
            SearchArea.Wishes to dao.wishes(pattern),
            SearchArea.Notes to dao.notes(pattern),
            SearchArea.Bookings to dao.bookings(pattern),
            SearchArea.Subscriptions to dao.subscriptions(pattern),
        )
        fun matches(text: String) = InputText.searchable(text).let { searchable -> words.all { it in searchable } }
        val byTitle = found.map { (area, candidates) ->
            area to candidates.filter { matches(it.text) }.map { SearchHit(it.id, it.title) }.sortedWith(compareBy(InputText.byName) { it.title })
        }
        val lessons = SearchArea.Lessons to dao.lessons(pattern).filter { matches(it.text) }
            .map { SearchHit(it.id, "${it.language} · ${it.teacher}", it.date) }
            .sortedWith(compareByDescending<SearchHit> { it.date }.thenByDescending { it.id })
        // A root typed with separators finds one written without them, and the other way round: the database finds
        // its letters in order, and [Roots.finds] tells.
        val cards = SearchArea.Cards to dao.cards(pattern, rootPatternFor(Roots.compact(longest).replace("ss", "ß")))
            .filter { card ->
                val roots = card.showRoots ?: Roots.shownByDefault(card.language)
                if (!roots) return@filter matches(card.text)
                val searchable = InputText.searchable(card.text + " " + card.root)
                words.all { it in searchable || Roots.finds(it, card.root) }
            }
            .map { SearchHit(it.id, it.title) }
            .sortedWith(compareBy(InputText.byName) { it.title })
        val learning = SearchArea.Learning to dao.learningCards(pattern).filter { matches(it.text) }
            .map { candidate ->
                val firstLine = candidate.title.lineSequence().first().trim()
                val preview = if (firstLine.length > MAX_LEARNING_TITLE) firstLine.take(MAX_LEARNING_TITLE) + "…" else firstLine
                SearchHit(candidate.id, preview)
            }
            .sortedWith(compareBy(InputText.byName) { it.title })
        val learningExams = SearchArea.LearningExams to dao.learningExams(pattern).filter { matches(it.text) }
            .map { SearchHit(id = it.id, title = "${it.subject} · ${it.name}", date = it.date, targetId = it.subjectId) }
            .sortedWith(compareByDescending<SearchHit> { it.date }.thenByDescending { it.id })
        val inbox = SearchArea.Inbox to dao.inbox(pattern).filter { matches(it.text) }
            .sortedByDescending { it.id }
            .map { SearchHit(it.id, it.title.lineSequence().first()) }
        (byTitle + lessons + cards + learning + learningExams + inbox).mapNotNull { (area, hits) ->
            if (hits.isEmpty()) null else SearchGroup(area, hits.take(MAX_HITS), more = maxOf(hits.size - MAX_HITS, 0))
        }
    }

    private companion object {
        const val ASCII_END = 127

        /** As long as a search term need be. */
        const val MAX_LENGTH = 100

        /** Maximum preview length for a Lernen card title in search results. */
        const val MAX_LEARNING_TITLE = 80

        /** As many per area as make sense to scroll through. */
        const val MAX_HITS = 50

        /**
         * "%k%t%b%" for the root [compact], as [Roots.compact] has it, only letters and digits: each in order with
         * anything between them, so that a root written with separators or without is found; letters beyond ASCII,
         * as in [patternFor], stand for anything.
         */
        fun rootPatternFor(compact: String): String =
            compact.filter { it.code <= ASCII_END }.fold("%") { pattern, c -> "$pattern$c%" }

        /**
         * "%word%", with the wildcards and the escape character in [word] escaped, and letters beyond ASCII, which the
         * database compares in their case and may hold in two parts, standing for anything.
         */
        fun patternFor(word: String): String = buildString {
            // Whether what was put last stands for anything, not for a "%" typed.
            var anything = true
            append('%')
            word.forEach { c ->
                when {
                    c == '%' || c == '_' || c == '\\' -> append('\\').append(c)
                    c.code > ASCII_END -> if (!anything) append('%')
                    else -> append(c)
                }
                anything = c.code > ASCII_END
            }
            if (!anything) append('%')
        }
    }
}
