package de.emilyshub.search

import androidx.room.Dao
import androidx.room.Query
import de.emilyshub.notes.Note
import java.time.LocalDate

/**
 * What the search looks through, in the database: each entry with all its text in one, its [Candidate.text], kept only
 * if that is LIKE the [pattern], escaped with a backslash. [Search] is the way to it.
 */
@Dao
interface SearchDao {
    @Query(
        "SELECT * FROM (SELECT r.id, r.name AS title, r.name || ' ' || r.description || ' ' || IFNULL((SELECT " +
            "group_concat(t.name, ' ') FROM routine_tags rt JOIN tags t ON t.id = rt.tag_id WHERE rt.routine_id = r.id), '') " +
            "AS text FROM routines r) WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun routines(pattern: String): List<Candidate>

    /** Of a to-do coming again, the one now only. */
    @Query(
        "SELECT * FROM (SELECT t.id, t.title, t.title || ' ' || t.description || ' ' || IFNULL((SELECT " +
            "group_concat(g.name, ' ') FROM todo_tags tt JOIN tags g ON g.id = tt.tag_id WHERE tt.todo_id = t.id), '') " +
            "AS text FROM todos t WHERE t.next_id IS NULL) WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun todos(pattern: String): List<Candidate>

    @Query(
        "SELECT * FROM (SELECT w.id, w.title, w.title || ' ' || w.description || ' ' || w.period || ' ' || IFNULL((SELECT " +
            "group_concat(g.name, ' ') FROM wish_tags wt JOIN tags g ON g.id = wt.tag_id WHERE wt.wish_id = w.id), '') " +
            "AS text FROM wishes w) WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun wishes(pattern: String): List<Candidate>

    @Query(
        "SELECT * FROM (SELECT n.id, n.title, n.title || ' ' || n.text || ' ' || IFNULL((SELECT " +
            "group_concat(g.name, ' ') FROM note_tags nt JOIN tags g ON g.id = nt.tag_id WHERE nt.note_id = n.id), '') " +
            "AS text FROM notes n WHERE ${Note.NOT_ARCHIVED}) WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun notes(pattern: String): List<Candidate>

    /** By its description, or its category without one. */
    @Query(
        "SELECT * FROM (SELECT b.id, CASE WHEN b.description = '' THEN c.name ELSE b.description END AS title, " +
            "b.description || ' ' || c.name AS text FROM bookings b JOIN ledger_categories c ON c.id = b.category_id) " +
            "WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun bookings(pattern: String): List<Candidate>

    /** The Abos of the household book, by their names and notes. */
    @Query(
        "SELECT * FROM (SELECT s.id, s.name AS title, s.name || ' ' || s.note AS text FROM subscriptions s) " +
            "WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun subscriptions(pattern: String): List<Candidate>

    /** The lessons of Sprachen, by their notes, the topics they treated and the names of their teachers (SPEC.md §15). */
    @Query(
        "SELECT * FROM (SELECT s.id, s.date, l.name AS language, t.name AS teacher, s.note || ' ' || t.name || ' ' || " +
            "IFNULL((SELECT group_concat(p.name, ' ') FROM lesson_topics lt JOIN topics p ON p.id = lt.topic_id " +
            "WHERE lt.lesson_id = s.id), '') AS text FROM lessons s JOIN languages l ON l.id = s.language_id " +
            "JOIN teachers t ON t.id = s.teacher_id) WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun lessons(pattern: String): List<LessonCandidate>

    /**
     * The cards of the Vokabeltrainer, by their front, back, transcription, note and Beispielsatz (#155), titled by
     * their sides and language (SPEC.md §8, §15; #107); and by their Wurzel (#172), by [rootPattern], its letters in
     * order with anything between them, so that separators count for nothing, whether their language shows it or not:
     * [Search] tells which is found.
     */
    @Query(
        "SELECT * FROM (SELECT c.id, c.front || ' – ' || c.back || ' · ' || l.name AS title, " +
            "c.front || ' ' || c.back || ' ' || c.transcription || ' ' || c.note || ' ' || c.example AS text, " +
            "c.root, l.name AS language, l.show_roots AS showRoots " +
            "FROM cards c JOIN languages l ON l.id = c.language_id) " +
            "WHERE text LIKE :pattern ESCAPE '\\' OR root LIKE :rootPattern",
    )
    suspend fun cards(pattern: String, rootPattern: String): List<CardCandidate>

    /** The entries of the Eingang (SPEC.md §16), by their text, which [Search] titles by its first line. */
    @Query("SELECT id, text AS title, text FROM inbox WHERE text LIKE :pattern ESCAPE '\\'")
    suspend fun inbox(pattern: String): List<Candidate>

    /** Cards of Lernen (#197, #198), by stripped plaintext, subject, topic, and direct/inherited Schlagwörter. */
    @Query(
        "SELECT * FROM (SELECT k.id, f.name || ' · ' || k.search_text AS title, " +
            "k.search_text || ' ' || f.name || ' ' || " +
            "IFNULL((SELECT t.name FROM lern_themen t WHERE t.id = k.topic_id), '') || ' ' || " +
            "IFNULL((SELECT group_concat(sw.name, ' ') FROM lern_karte_schlagwoerter ks " +
            "JOIN lern_schlagwoerter sw ON sw.id = ks.keyword_id WHERE ks.card_id = k.id), '') || ' ' || " +
            "IFNULL((SELECT group_concat(sw.name, ' ') FROM lern_thema_schlagwoerter ts " +
            "JOIN lern_schlagwoerter sw ON sw.id = ts.keyword_id WHERE ts.topic_id = k.topic_id), '') AS text " +
            "FROM lern_karten k INNER JOIN lern_faecher f ON f.id = k.subject_id) " +
            "WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun learningCards(pattern: String): List<Candidate>

    /** Exams (Prüfungen) of Lernen (#198), by exam name, result, subject name, and assigned topic names. */
    @Query(
        "SELECT * FROM (SELECT p.id, p.subject_id AS subjectId, p.date, f.name AS subject, p.name, " +
            "p.name || ' ' || p.result || ' ' || f.name || ' ' || " +
            "IFNULL((SELECT group_concat(t.name, ' ') FROM lern_themen t WHERE t.exam_id = p.id), '') AS text " +
            "FROM lern_pruefungen p INNER JOIN lern_faecher f ON f.id = p.subject_id) " +
            "WHERE text LIKE :pattern ESCAPE '\\'",
    )
    suspend fun learningExams(pattern: String): List<LearningExamCandidate>
}

/** An exam of Lernen the database found (#198). */
data class LearningExamCandidate(
    val id: Long,
    val subjectId: Long,
    val date: LocalDate,
    val subject: String,
    val name: String,
    val text: String,
)

/** A lesson of Sprachen the database found (SPEC.md §15): its [date], [language] and [teacher], and all its text in one. */
data class LessonCandidate(val id: Long, val date: LocalDate, val language: String, val teacher: String, val text: String)

/**
 * A card the database found (#172): as a [Candidate], with its Wurzel ([root]) apart, and its [language]'s name and
 * whether it shows roots ([showRoots]), none as its name says, for [Search] to tell whether its root counts.
 */
data class CardCandidate(
    val id: Long,
    val title: String,
    val text: String,
    val root: String,
    val language: String,
    val showRoots: Boolean?,
)

/** An entry the database found, with all its text in one, for [Search] to look at more closely. */
data class Candidate(val id: Long, val title: String, val text: String)
