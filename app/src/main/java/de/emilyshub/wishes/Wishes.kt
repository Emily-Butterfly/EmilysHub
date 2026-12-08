package de.emilyshub.wishes

import androidx.room.withTransaction
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.languages.CardGoal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext

/**
 * The wishlist (SPEC.md §6): things to do some day, deliberately without reminders, so that nothing here tells the
 * reminders of a change. Wishes are goals, with subgoals to any depth and to-dos, routines and exams hanging under them; a
 * goal is done once all of its parts that count are. [database] is only called on [io], since the first call opens it.
 * Writes run to the end once started, even if the screen that started them goes away.
 */
class Wishes(
    private val database: () -> HubDatabase,
    private val clock: Clock,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val dao get() = database().wishes()

    /** The goals at the top not yet done, each with its parts: those in progress first, then the open ones, each by title. */
    fun current(): Flow<List<Goal>> =
        tree().map { all -> all.filter { it.wish.status != WishStatus.Done }.sortedWith(inProgressFirst) }

    /**
     * Of the goals [current] has, those with the tag [tagId], at any depth, each with its parts, ordered as [current]
     * orders them; one below another with the tag shows with that one only.
     */
    fun withTag(current: List<Goal>, tagId: Long): List<Goal> =
        GoalTree.highest(current) { it.wish.status != WishStatus.Done && tagId in it.tagIds }.sortedWith(inProgressFirst)

    /** The review (SPEC.md §6): the goals come true, at any depth, the last first, then by title. */
    fun fulfilled(): Flow<List<FulfilledWish>> = tree().map { all ->
        GoalTree.withParents(all)
            .filter { (goal, _) -> goal.wish.status == WishStatus.Done }
            .sortedWith(compareBy(lastDoneFirst) { (goal, _) -> goal })
            .map { (goal, parent) -> FulfilledWish(goal.wish, partOf = parent?.wish?.title) }
    }

    /** The goal with its parts, or null once it is deleted. */
    fun goal(id: Long): Flow<Goal?> = tree().map { all -> all.firstNotNullOfOrNull { it.find(id) } }

    /**
     * The goals to choose from, such as the one a to-do hangs under, as the tree has them: those not done first, as
     * [current] orders them, then those come true. Without [excluding] and those below it, which cannot be its parent.
     */
    fun goalChoices(excluding: Long? = null): Flow<List<GoalChoice>> = tree().map { all ->
        val (done, open) = all.partition { it.wish.status == WishStatus.Done }
        GoalTree.choices(open.sortedWith(inProgressFirst) + done.sortedWith(lastDoneFirst), excluding)
    }

    /** The wish, or null once it is deleted. */
    suspend fun get(id: Long): Wish? = withContext(io) { dao.get(id) }

    /** The wish's tags (SPEC.md §8). */
    suspend fun tagIdsOf(id: Long): Set<Long> = withContext(io) { dao.tagIdsOf(id).toSet() }

    /** The wish [id] as it is saved, to edit (SPEC.md §6), read at once with its tags; null once it is deleted. */
    suspend fun editing(id: Long): WishEditing? = withContext(io) {
        database().withTransaction {
            dao.get(id)?.let { WishEditing(id, it.toDraft(dao.tagIdsOf(id).toSet(), database().cards().goal(id))) }
        }
    }

    /**
     * Saves [draft] as [editing] has it: a new wish, or the changes to the one opened; refused, with nothing saved, for
     * its problems.
     */
    suspend fun save(editing: WishEditing, draft: WishDraft): Saving<WishProblem> {
        val problems = draft.problems
        if (problems.isNotEmpty()) return Saving.Refused(problems)
        val id = editing.id ?: return Saving.Saved(create(draft))
        update(id, draft)
        return Saving.Saved(id)
    }

    /**
     * A new wish; refuses a draft with problems, which the editor shows before. Under a goal, it is a part of it, which
     * opens that goal again if it was done.
     */
    suspend fun create(draft: WishDraft): Long = write {
        val cleaned = checked(draft)
        database().withTransaction {
            database().watchingGoals(today()) { watch ->
                val parentId = dao.stillThere(cleaned.parentId)
                val learningExamId = cleaned.learningExamId?.takeIf { database().learning().exam(it) != null }
                val learningSubjectId = cleaned.learningCardsSubjectId?.takeIf { database().learning().subject(it) != null }
                val resolved = cleaned.copy(
                    parentId = parentId,
                    learningExamId = learningExamId,
                    learningCardsSubjectId = learningSubjectId,
                )
                val id = dao.insert(resolved.toWish(today()))
                watch.goalAdded(id)
                saveTags(id, cleaned.tagIds)
                watch.cardGoal(id)
                saveCardGoal(id, cleaned)
                id
            }
        }
    }

    /**
     * Changes the wish as [draft] has it, as [create] checks it; refuses to hang it under itself or one of the goals
     * below it (SPEC.md §6). The goals it was and is part of are settled anew.
     */
    suspend fun update(id: Long, draft: WishDraft) = write {
        val cleaned = checked(draft)
        database().withTransaction {
            if (dao.get(id) == null) return@withTransaction
            val parentId = dao.stillThere(cleaned.parentId)
            if (parentId != null) {
                val parents = dao.all().associate { it.id to it.parentId }
                require(GoalTree.canHangUnder(id, parentId, parents::get)) { "A goal cannot hang under itself" }
            }
            val learningExamId = cleaned.learningExamId?.takeIf { database().learning().exam(it) != null }
            val learningSubjectId = cleaned.learningCardsSubjectId?.takeIf { database().learning().subject(it) != null }
            val resolved = cleaned.copy(
                parentId = parentId,
                learningExamId = learningExamId,
                learningCardsSubjectId = learningSubjectId,
            )
            database().watchingGoals(today()) { watch ->
                watch.goal(id)
                watch.cardGoal(id)
                watch.learningExam(id)
                watch.learningCards(id)
                dao.update(resolved.toWish(today(), id))
                saveTags(id, cleaned.tagIds)
                saveCardGoal(id, cleaned)
            }
        }
    }

    /**
     * Deletes the wish for good, with its tags and its subgoals; the to-dos, routines and exams of all of them stay, at no
     * goal.
     */
    suspend fun delete(id: Long) = write {
        database().withTransaction {
            if (dao.get(id) == null) return@withTransaction
            database().watchingGoals(today()) { watch ->
                watch.goal(id)
                dao.delete(id)
            }
        }
    }

    /**
     * Deletes the wish for good, with its tags, but not its parts: its subgoals, to-dos, routines and exams move up a
     * level, to the goal it was part of, or to the top and to no goal.
     */
    suspend fun deleteMovingPartsUp(id: Long) = write {
        database().withTransaction {
            val wish = dao.get(id) ?: return@withTransaction
            // Its Karten-Ziel goes with it, and is no part to move up.
            database().cards().deleteGoal(id)
            val partsOpen = database().partsDoneOf(id).any { !it }
            dao.moveSubgoals(from = id, to = wish.parentId)
            dao.moveTodos(from = id, to = wish.parentId)
            dao.moveRoutines(from = id, to = wish.parentId)
            dao.moveExams(from = id, to = wish.parentId)
            dao.delete(id)
            // In its place, its parts: open if one of them is. Not through the watch, as they take its place all at once.
            database().settleGoals(wish.asPart(), GoalPart(wish.parentId, open = partsOpen), today())
        }
    }

    /** The day it is now, which a wish done comes true on unless another is chosen, and none after. */
    private fun today(): LocalDate = LocalDate.now(clock)

    private fun tree(): Flow<List<Goal>> =
        flow {
            val combined = combine(
                dao.observeAll(),
                dao.observeGoalTodos(),
                goalRoutines(),
                dao.observeGoalExams(),
                dao.observeGoalCards(),
                dao.observeGoalLearningExams(),
                dao.observeGoalLearningCards(),
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                GoalTree.build(
                    wishes = values[0] as List<WishWithTags>,
                    todos = values[1] as List<GoalTodo>,
                    routines = values[2] as List<GoalRoutine>,
                    exams = values[3] as List<GoalExam>,
                    cards = values[4] as List<GoalCards>,
                    learningExams = values[5] as List<GoalLearningExam>,
                    learningCards = values[6] as List<GoalLearningCards>,
                )
            }
            emitAll(combined)
        }
            .flowOn(io)

    /**
     * The routines hanging under goals, each with how far it has come towards what it aims at; anew only as that changes,
     * not as the reminders note what they did.
     */
    private fun goalRoutines(): Flow<List<GoalRoutine>> =
        database().routines().observeWithGoal().distinctUntilChanged().map { all -> all.mapNotNull(GoalRoutine::of) }

    private fun Wish.asPart() = GoalPart(parentId, open = status != WishStatus.Done)

    /** The Karten-Ziel of the wish [wishId] as [draft] has it, of a language still there; none without one. */
    private suspend fun saveCardGoal(wishId: Long, draft: WishDraft) {
        val cards = database().cards()
        val languageId = draft.cardLanguageId?.takeIf { database().languages().language(it) != null }
        val count = draft.cardGoalCount
        if (languageId == null || count == null) cards.deleteGoal(wishId) else cards.setGoal(CardGoal(wishId, languageId, count))
    }

    private suspend fun saveTags(wishId: Long, tagIds: Set<Long>) {
        dao.untagAll(wishId)
        dao.tag(wishId, tagIds)
    }

    private suspend fun <T> write(block: suspend () -> T): T = withContext(io + NonCancellable) { block() }

    private fun checked(draft: WishDraft): WishDraft {
        require(draft.problems.isEmpty()) { "Invalid wish: ${draft.problems}" }
        return draft.cleaned()
    }

    private fun Goal.find(id: Long): Goal? = if (wish.id == id) this else subgoals.firstNotNullOfOrNull { it.find(id) }

    private companion object {
        val inProgressFirst = compareBy<Goal> { it.wish.status != WishStatus.InProgress }.thenBy(InputText.byName) { it.wish.title }
        val lastDoneFirst = compareByDescending<Goal> { it.wish.doneOn }.thenBy(InputText.byName) { it.wish.title }
    }
}
