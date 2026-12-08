package de.emilyshub.stats

import androidx.room.Dao
import androidx.room.Query
import de.emilyshub.languages.CardPrompt
import de.emilyshub.ledger.BookingKind
import de.emilyshub.ledger.Subscription
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceOutcome
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.wishes.WishStatus
import java.time.Instant
import java.time.LocalDate

/** A routine's name, by its id. */
data class RoutineName(val id: Long, val name: String)

/** An exam with the name of its language. */
data class ExamOfLanguage(val name: String, val language: String, val date: LocalDate)

/**
 * What the Wochenrückblick reads (SPEC.md §1, §8; #170), across the areas it looks at, each for a span of days or moments;
 * nothing of the Doku, Tracking or Mein Warum, which have databases of their own.
 */
@Dao
interface WeekReviewDao {
    /** How the occurrences up to [to] ended, for the week and the streaks running at its end. */
    @Query("SELECT routine_id, date, status FROM occurrences WHERE date <= :to")
    suspend fun outcomesUntil(to: LocalDate): List<OccurrenceOutcome>

    @Query("SELECT id, name FROM routines")
    suspend fun routineNames(): List<RoutineName>

    /** The titles of the to-dos ticked off from [from] to before [until], in the order they were. */
    @Query("SELECT title FROM todos WHERE done_at >= :from AND done_at < :until ORDER BY done_at, title")
    suspend fun todosDone(from: Instant, until: Instant): List<String>

    /**
     * "Energie erledigt" of the routines (SPEC.md §8; #184): the energies the occurrences done from [from] to [to] were
     * done with, of those that had one; as they were, whatever their routines ask now.
     */
    @Query("SELECT energy FROM occurrences WHERE status = :done AND date BETWEEN :from AND :to AND energy IS NOT NULL")
    suspend fun occurrenceEnergiesDone(from: LocalDate, to: LocalDate, done: OccurrenceStatus = OccurrenceStatus.Done): List<Energy>

    /** "Energie erledigt" of the to-dos (SPEC.md §8; #184): the energies of those ticked off from [from] to before [until] that have one. */
    @Query("SELECT energy FROM todos WHERE done_at >= :from AND done_at < :until AND energy IS NOT NULL")
    suspend fun todoEnergiesDone(from: Instant, until: Instant): List<Energy>

    /** The titles of the goals reached from [from] to [to], in the order they were. */
    @Query("SELECT title FROM wishes WHERE status = :done AND done_on BETWEEN :from AND :to ORDER BY done_on, title")
    suspend fun goalsReached(from: LocalDate, to: LocalDate, done: WishStatus = WishStatus.Done): List<String>

    @Query("SELECT COALESCE(SUM(minutes), 0) FROM lessons WHERE date BETWEEN :from AND :to")
    suspend fun lessonMinutes(from: LocalDate, to: LocalDate): Long

    /** When the cards were answered from [from] to before [until]. */
    @Query("SELECT at FROM card_reviews WHERE at >= :from AND at < :until")
    suspend fun answered(from: Instant, until: Instant): List<Instant>

    /** The Teilfragen answered last from [from] to [to] (#202). */
    @Query("SELECT * FROM card_prompts WHERE last_review BETWEEN :from AND :to")
    suspend fun promptsAnsweredLast(from: LocalDate, to: LocalDate): List<CardPrompt>

    /** Every answer to the cards [ids], by Teilfrage (#202). */
    @Query("SELECT card_id AS cardId, prompt_key AS promptKey, at FROM card_reviews WHERE card_id IN (:ids)")
    suspend fun answersTo(ids: Collection<Long>): List<CardAnswer>

    /** When Lernen Teilfragen were answered from [from] to before [until] (#199). */
    @Query("SELECT at FROM lern_protokoll WHERE at >= :from AND at < :until")
    suspend fun learningAnswered(from: Instant, until: Instant): List<Instant>

    /** Active Lernen Teilfragen of non-archived cards answered last from [from] to [to] (#199). */
    @Query(
        "SELECT tf.* FROM lern_teilfragen tf INNER JOIN lern_karten k ON k.id = tf.card_id " +
            "WHERE k.archived = 0 AND tf.active = 1 AND tf.last_review BETWEEN :from AND :to",
    )
    suspend fun learningSubquestionsAnsweredLast(from: LocalDate, to: LocalDate): List<de.emilyshub.learning.LearningSubquestion>

    /** Every answer to Lernen Teilfragen [ids] (#199). */
    @Query("SELECT teilfrage_id AS subquestionId, at FROM lern_protokoll WHERE teilfrage_id IN (:ids)")
    suspend fun learningAnswersTo(ids: Collection<Long>): List<LearningAnswer>

    /** What the expenses from [from] to [to] come to, in cents. */
    @Query(
        """
        SELECT COALESCE(SUM(b.amount_cents), 0) FROM bookings b JOIN ledger_categories c ON c.id = b.category_id
        WHERE c.kind = :expense AND b.date BETWEEN :from AND :to
        """,
    )
    suspend fun expenses(from: LocalDate, to: LocalDate, expense: BookingKind = BookingKind.Expense): Long

    @Query("SELECT COUNT(*) FROM rest_days WHERE date BETWEEN :from AND :to")
    suspend fun restDays(from: LocalDate, to: LocalDate): Int

    /** The titles of the open to-dos due from [from] to [to], in the order they are due. */
    @Query(
        """
        SELECT title FROM todos WHERE done_at IS NULL AND due_date BETWEEN :from AND :to
        ORDER BY due_date, due_time IS NOT NULL, due_time, title
        """,
    )
    suspend fun todosDue(from: LocalDate, to: LocalDate): List<String>

    @Query("SELECT * FROM subscriptions")
    suspend fun subscriptions(): List<Subscription>

    /** The exams not taken yet from [from] to [to], with their languages' names, by date. */
    @Query(
        """
        SELECT e.name AS name, l.name AS language, e.date AS date FROM exams e JOIN languages l ON l.id = e.language_id
        WHERE e.taken = 0 AND e.date BETWEEN :from AND :to ORDER BY e.date, e.name
        """,
    )
    suspend fun exams(from: LocalDate, to: LocalDate): List<ExamOfLanguage>
}
