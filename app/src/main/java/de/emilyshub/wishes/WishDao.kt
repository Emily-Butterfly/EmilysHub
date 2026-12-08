package de.emilyshub.wishes

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.emilyshub.languages.Card
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** The wishes in the database, with their tags; [Wishes] is the way to them. */
@Dao
interface WishDao {
    @Transaction
    @Query("SELECT * FROM wishes")
    fun observeAll(): Flow<List<WishWithTags>>

    @Query("SELECT * FROM wishes WHERE id = :id")
    suspend fun get(id: Long): Wish?

    @Query("SELECT * FROM wishes")
    suspend fun all(): List<Wish>

    /** [id], unless that wish was deleted meanwhile, or none. */
    @Query("SELECT id FROM wishes WHERE id = :id")
    suspend fun stillThere(id: Long?): Long?

    /**
     * The to-dos hanging under goals, each with how much of its checklist is ticked off; but those ticked off that came
     * again, whose next is in their place.
     */
    @Query(
        "SELECT t.id, t.title, t.goal_id, t.done_at IS NOT NULL AS done, " +
            "(SELECT COUNT(*) FROM todo_checklist_items c WHERE c.todo_id = t.id) AS items, " +
            "(SELECT COUNT(*) FROM todo_checklist_items c WHERE c.todo_id = t.id AND c.ticked) AS ticked " +
            "FROM todos t WHERE t.goal_id IS NOT NULL AND t.next_id IS NULL",
    )
    fun observeGoalTodos(): Flow<List<GoalTodo>>

    /** The exams hanging under goals, each with its language and how many of its topics are done (SPEC.md §15). */
    @Query(
        "SELECT e.id, e.name, e.language_id, l.name AS language, e.goal_id, e.taken, " +
            "(SELECT COUNT(*) FROM topics t WHERE t.exam_id = e.id) AS topics, " +
            "(SELECT COUNT(*) FROM topics t WHERE t.exam_id = e.id AND t.done) AS ticked " +
            "FROM exams e JOIN languages l ON l.id = e.language_id WHERE e.goal_id IS NOT NULL",
    )
    fun observeGoalExams(): Flow<List<GoalExam>>

    /** The Karten-Ziele of the goals, each with its language and how many of its cards are sure now (SPEC.md §15). */
    @Query(
        "SELECT g.goal_id, g.language_id, l.name AS language, g.count, " +
            "(SELECT COUNT(*) FROM cards c WHERE c.language_id = g.language_id AND ${Card.SURE_SQL}) AS sure " +
            "FROM card_goals g JOIN languages l ON l.id = g.language_id",
    )
    fun observeGoalCards(): Flow<List<GoalCards>>

    /** The Lernen exams linked to goals, each with its subject and how many of its topics are done (#199). */
    @Query(
        "SELECT e.id, e.name, e.subject_id, s.name AS subject, w.id AS goal_id, e.taken, " +
            "(SELECT COUNT(*) FROM lern_themen t WHERE t.exam_id = e.id) AS topics, " +
            "(SELECT COUNT(*) FROM lern_themen t WHERE t.exam_id = e.id AND t.done) AS ticked " +
            "FROM wishes w JOIN lern_pruefungen e ON e.id = w.learning_exam_id JOIN lern_faecher s ON s.id = e.subject_id",
    )
    fun observeGoalLearningExams(): Flow<List<GoalLearningExam>>

    /** The Lernen sure-subquestions targets of goals, each with its subject and current sure count (#199). */
    @Query(
        "SELECT w.id AS goal_id, w.learning_cards_subject_id AS subject_id, s.name AS subject, " +
            "w.learning_cards_target AS count, " +
            "(SELECT COUNT(*) FROM lern_teilfragen tf INNER JOIN lern_karten k ON k.id = tf.card_id " +
            "WHERE k.subject_id = w.learning_cards_subject_id AND k.archived = 0 AND tf.active = 1 " +
            "AND tf.interval >= ${de.emilyshub.learningcore.SubquestionPlan.SURE_DAYS}) AS sure " +
            "FROM wishes w JOIN lern_faecher s ON s.id = w.learning_cards_subject_id " +
            "WHERE w.learning_cards_subject_id IS NOT NULL AND w.learning_cards_target IS NOT NULL",
    )
    fun observeGoalLearningCards(): Flow<List<GoalLearningCards>>

    /**
     * Whether each subgoal, to-do, exam, Karten-Ziel, and Lernen part of the goal is done.
     * Its routines are for the routines to tell.
     */
    @Query(
        "SELECT status = :done FROM wishes WHERE parent_id = :goalId " +
            "UNION ALL SELECT done_at IS NOT NULL FROM todos WHERE goal_id = :goalId AND next_id IS NULL " +
            "UNION ALL SELECT taken FROM exams WHERE goal_id = :goalId " +
            "UNION ALL SELECT (SELECT COUNT(*) FROM cards c WHERE c.language_id = g.language_id AND ${Card.SURE_SQL}) " +
            ">= g.count FROM card_goals g WHERE g.goal_id = :goalId " +
            "UNION ALL SELECT e.taken FROM wishes w JOIN lern_pruefungen e ON e.id = w.learning_exam_id WHERE w.id = :goalId " +
            "UNION ALL SELECT (SELECT COUNT(*) FROM lern_teilfragen tf INNER JOIN lern_karten k ON k.id = tf.card_id " +
            "WHERE k.subject_id = w.learning_cards_subject_id AND k.archived = 0 AND tf.active = 1 " +
            "AND tf.interval >= ${de.emilyshub.learningcore.SubquestionPlan.SURE_DAYS}) >= w.learning_cards_target " +
            "FROM wishes w WHERE w.id = :goalId AND w.learning_cards_subject_id IS NOT NULL AND w.learning_cards_target IS NOT NULL",
    )
    suspend fun partsBesideRoutinesDone(goalId: Long, done: WishStatus = WishStatus.Done): List<Boolean>

    @Query("UPDATE wishes SET status = :status, done_on = :doneOn WHERE id = :id")
    suspend fun setStatus(id: Long, status: WishStatus, doneOn: LocalDate?)

    @Insert
    suspend fun insert(wish: Wish): Long

    @Update
    suspend fun update(wish: Wish)

    @Query("DELETE FROM wishes WHERE id = :id")
    suspend fun delete(id: Long)

    /** Hangs the subgoals of the goal [from] under the goal [to]; none: at the top. */
    @Query("UPDATE wishes SET parent_id = :to WHERE parent_id = :from")
    suspend fun moveSubgoals(from: Long, to: Long?)

    /** Hangs the to-dos of the goal [from] under the goal [to]; none: at no goal. */
    @Query("UPDATE todos SET goal_id = :to WHERE goal_id = :from")
    suspend fun moveTodos(from: Long, to: Long?)

    /** Hangs the exams of the goal [from] under the goal [to]; none: at no goal. */
    @Query("UPDATE exams SET goal_id = :to WHERE goal_id = :from")
    suspend fun moveExams(from: Long, to: Long?)

    /** Hangs the routines of the goal [from] under the goal [to]; none: at no goal. */
    @Query("UPDATE routines SET goal_id = :to WHERE goal_id = :from")
    suspend fun moveRoutines(from: Long, to: Long?)

    @Query("SELECT tag_id FROM wish_tags WHERE wish_id = :wishId")
    suspend fun tagIdsOf(wishId: Long): List<Long>

    @Query("DELETE FROM wish_tags WHERE wish_id = :wishId")
    suspend fun untagAll(wishId: Long)

    /** Tags the wish with those of [tagIds] that are still there: one deleted meanwhile is left out. */
    @Query("INSERT INTO wish_tags (wish_id, tag_id) SELECT :wishId, id FROM tags WHERE id IN (:tagIds)")
    suspend fun tag(wishId: Long, tagIds: Collection<Long>)
}
