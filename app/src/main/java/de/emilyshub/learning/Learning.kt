package de.emilyshub.learning

import androidx.room.withTransaction
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.languages.LessonDocuments
import de.emilyshub.learningcore.AskedToday
import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.MissedSubquestions
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.RoundBalance
import de.emilyshub.learningcore.SequenceCard
import de.emilyshub.learningcore.Stuck
import de.emilyshub.learningcore.Subquestion
import de.emilyshub.learningcore.SubquestionPlan
import de.emilyshub.learningcore.SubquestionWorkload
import de.emilyshub.learningcore.generator.GeneratorRegistry
import de.emilyshub.learningcore.generator.GeneratorRule
import de.emilyshub.vault.Vault
import de.emilyshub.wishes.watchingGoals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.Serializable
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.coroutines.CoroutineContext

/** Result of creating or renaming a [Subject] (**Fach**). */
sealed interface SubjectSaveResult {
    data class Saved(val id: Long) : SubjectSaveResult
    data object Blank : SubjectSaveResult
    data object TooLong : SubjectSaveResult
    data object Duplicate : SubjectSaveResult
}

/** Result of creating or renaming a [LearningTopic] (**Thema**). */
sealed interface TopicSaveResult {
    data class Saved(val id: Long) : TopicSaveResult
    data object Blank : TopicSaveResult
    data object TooLong : TopicSaveResult
    data object Duplicate : TopicSaveResult
}

/** Draft values for creating or updating a [LearningExam] (**Prüfung**). */
data class LearningExamDraft(
    val name: String,
    val date: LocalDate,
)

/** Result of creating or updating a [LearningExam]. */
sealed interface LearningExamSaveResult {
    data class Saved(val id: Long) : LearningExamSaveResult
    data object Blank : LearningExamSaveResult
    data object TooLong : LearningExamSaveResult
}

/** Pace required to finish an upcoming exam's open topics: [PerWeek] until the final week, then [Total]. */
sealed interface LearningExamPace {
    data class PerWeek(val topics: Int) : LearningExamPace
    data class Total(val topics: Int) : LearningExamPace
}

/** Status of a [LearningExam] as of a given day: days left, open/total topics, and card/Teilfrage counts. */
data class LearningExamStatus(
    val exam: LearningExam,
    val days: Long,
    val open: Int,
    val topics: Int,
    val cardCount: Int,
    val subquestionCount: Int,
    val sureCount: Int,
) {
    /** Pace needed to finish all [open] topics before [exam]'s date; null if taken, none open, or on/past exam day. */
    val pace: LearningExamPace?
        get() = when {
            exam.taken || open == 0 || days <= 0 -> null
            days <= DAYS_PER_WEEK -> LearningExamPace.Total(open)
            else -> {
                val weeks = (days / DAYS_PER_WEEK).coerceAtLeast(1)
                LearningExamPace.PerWeek(((open + weeks - 1) / weeks).toInt())
            }
        }

    companion object {
        private const val DAYS_PER_WEEK = 7L
    }
}

/** Result of creating or renaming a [LearningKeyword] (**Schlagwort**). */
sealed interface KeywordSaveResult {
    data class Saved(val id: Long) : KeywordSaveResult
    data object Blank : KeywordSaveResult
    data object TooLong : KeywordSaveResult
    data object Duplicate : KeywordSaveResult
}

/** Current **Lernbild** storage usage against the combined ADR 0007 cap (≤ 500 images, ≤ 25 MB total, ≤ 512 KB each). */
data class LearningImageStorage(
    val count: Int,
    val totalBytes: Long,
    val maxCount: Int = Vault.MAX_LEARNING_IMAGES,
    val maxTotalBytes: Long = Vault.MAX_LEARNING_IMAGES_TOTAL_BYTES,
    val maxPerImageBytes: Long = Vault.MAX_LEARNING_IMAGE_BYTES,
) {
    /** Estimated worst-case footprint across 7 nightly single-file backups (ADR 0007). */
    val estimatedBackupBytes: Long get() = totalBytes * LearningImageProcessor.NIGHTLY_BACKUP_COPIES

    val countCapReached: Boolean get() = count >= maxCount
    val bytesCapReached: Boolean get() = totalBytes >= maxTotalBytes
    val canAddMore: Boolean get() = !countCapReached && !bytesCapReached
}

/** Result of importing a **Lernbild** into the encrypted Ablage (ADR 0007; #214). */
sealed interface LearningImageImportResult {
    data class Imported(val image: LearningImage, val deduplicated: Boolean) : LearningImageImportResult
    data object Unreadable : LearningImageImportResult
    data object PixelBomb : LearningImageImportResult
    data object TooLarge : LearningImageImportResult
    data object CountLimitReached : LearningImageImportResult
    data object StorageLimitReached : LearningImageImportResult
}

/** Draft values for creating or editing a [LearningCard]. */
data class LearningCardDraft(
    val subjectId: Long,
    val topicId: Long? = null,
    val text: String,
    val note: String = "",
    val source: String = "",
    val edition: String = "",
    val keywordIds: Set<Long> = emptySet(),
    val imageId: Long? = null,
    val occlusions: List<OcclusionRect> = emptyList(),
    val kind: String = LearningCard.KIND_CLOZE,
    val sequenceSteps: List<String> = emptyList(),
)

/** Result of saving a [LearningCard]. */
sealed interface CardSaveResult {
    data class Saved(val id: Long) : CardSaveResult
    data object NoCloze : CardSaveResult
    data object TooFewSteps : CardSaveResult
    data object TextTooLong : CardSaveResult
    data object NoteTooLong : CardSaveResult
    data object SourceTooLong : CardSaveResult
    data object EditionTooLong : CardSaveResult
}

/** Summary of a [LearningTopic] with its card, Teilfrage counts, and attached **Schlagwörter**. */
data class TopicSummary(
    val topic: LearningTopic,
    val cardCount: Int,
    val subquestionCount: Int,
    val sureCount: Int,
    val keywords: List<LearningKeyword> = emptyList(),
    val inactiveCardCount: Int = 0,
)

/** Result of creating, renaming, or moving a [SubjectFolder] (#216). */
sealed interface FolderSaveResult {
    data class Saved(val id: Long) : FolderSaveResult
    data object Blank : FolderSaveResult
    data object TooLong : FolderSaveResult
    data object Duplicate : FolderSaveResult
    data object Cycle : FolderSaveResult
}

/** Lightweight projection of an inactive (archived) non-generator card for searching and individual activation (#216). */
data class InactiveCardItem(
    val id: Long,
    val preview: String,
    val topicName: String?,
    val source: String,
    val edition: String,
    val searchable: String,
)

/** A group of topics assigned to one [exam], or without an exam (`exam == null`). */
data class LearningTopicGroup(
    val exam: LearningExamStatus?,
    val topics: List<TopicSummary>,
)

/** Structured **Themen** tab plan for a **Fach**: [next] upcoming exam, [upcoming] exams, [withoutExam], and [taken]. */
data class LearningTopicsPlan(
    val next: LearningExamStatus?,
    val upcoming: List<LearningTopicGroup>,
    val withoutExam: LearningTopicGroup,
    val taken: List<LearningTopicGroup>,
) {
    /** All exams of the subject by id. */
    val exams: Map<Long, LearningExam>
        get() = (upcoming + taken).mapNotNull { it.exam?.exam }.associateBy { it.id }

    /** All upcoming (non-taken) exams in date order. */
    val openExams: List<LearningExam>
        get() = upcoming.mapNotNull { it.exam?.exam }
}

/** Summary of a [LearningCard] with its topic name, active Teilfragen, "hakt" state, and effective **Schlagwörter**. */
data class CardSummary(
    val card: LearningCard,
    val topicName: String?,
    val subquestions: List<LearningSubquestion>,
    val stuck: Boolean,
    val keywords: List<LearningKeyword> = emptyList(),
) {
    /** Active Teilfragen of this card. */
    val activeSubquestions: List<LearningSubquestion> get() = subquestions.filter { it.active }

    /** Total active Teilfragen on this card. */
    val totalSubquestions: Int get() = activeSubquestions.size

    /** How many active Teilfragen on this card are "sicher" (interval >= 21 days). */
    val sureCount: Int get() = activeSubquestions.count { it.plan.isSure }

    /** Whether all active Teilfragen on this card are "sicher". */
    val isAllSure: Boolean get() = totalSubquestions > 0 && sureCount == totalSubquestions
}

/** Practice regularity for a **Fach** in [month], [year], and [total] (without each Teilfrage's very first answer). */
data class LearningPractised(
    val month: Tally,
    val daysOfMonth: Int,
    val year: Tally,
    val total: Tally,
) {
    /** Distinct practised [days], total [answers], and [knownPercent] rounded down (excluding 1st answer per Teilfrage). */
    data class Tally(val days: Int, val answers: Int, val knownPercent: Int?)

    companion object {
        fun of(reviews: List<LearningReview>, today: LocalDate, zone: ZoneId): LearningPractised {
            val firstIds = reviews
                .groupBy { it.subquestionId }
                .mapNotNull { (_, ofSub) -> ofSub.minWithOrNull(compareBy<LearningReview> { it.at }.thenBy { it.id })?.id }
                .toSet()
            val dated = reviews.map { it to it.at.atZone(zone).toLocalDate() }
            fun tally(within: (LocalDate) -> Boolean): Tally {
                val those = dated.filter { (_, day) -> within(day) }
                val counted = those.map { it.first }.filter { it.id !in firstIds }
                return Tally(
                    days = those.map { it.second }.distinct().size,
                    answers = those.size,
                    knownPercent = counted.takeIf { it.isNotEmpty() }?.let { all ->
                        all.count { it.grade != Rating.Again.grade } * 100 / all.size
                    },
                )
            }
            val month = YearMonth.from(today)
            return LearningPractised(
                month = tally { YearMonth.from(it) == month },
                daysOfMonth = today.dayOfMonth,
                year = tally { it.year == today.year },
                total = tally { true },
            )
        }
    }
}

/** Forecast of active Teilfragen due [tomorrow] and within the next 7 days ([nextWeek]). */
data class LearningDuePreview(val tomorrow: Int, val nextWeek: Int) {
    companion object {
        private const val PREVIEW_DAYS = 7L

        fun of(activeSubquestions: List<LearningSubquestion>, today: LocalDate): LearningDuePreview {
            val dues = activeSubquestions.mapNotNull { it.due }
            val tomorrow = today.plusDays(1)
            val end = today.plusDays(PREVIEW_DAYS)
            return LearningDuePreview(
                tomorrow = dues.count { it == tomorrow },
                nextWeek = dues.count { !it.isBefore(tomorrow) && !it.isAfter(end) },
            )
        }
    }
}

/** Quiet **Auswertung** of a single **Fach** (#198): counts, practised days/known rate, and 7-day preview (active only). */
data class LearningEvaluation(
    val subject: Subject,
    val totalSubquestions: Int,
    val sureSubquestions: Int,
    val dueTodaySubquestions: Int,
    val stuckSubquestions: Int,
    val practised: LearningPractised,
    val preview: LearningDuePreview?,
)

/** A single Teilfrage ready to be shown in a **Runde** (with its owning [card]). */
data class LearningPrompt(
    val card: LearningCard,
    val subquestion: LearningSubquestion,
) : Serializable {
    val key: Long get() = subquestion.id
    val demand: Demand get() = subquestion.demand
    val isGenerator: Boolean get() = card.kind == LearningCard.KIND_GENERATOR
    val isImageOcclusion: Boolean get() = card.kind == LearningCard.KIND_IMAGE_OCCLUSION
    val isSequence: Boolean get() = card.kind == LearningCard.KIND_SEQUENCE
    val sequenceCard: SequenceCard? get() = if (isSequence) SequenceCard.parse(card.text) else null
    val occlusions: List<OcclusionRect> get() = OcclusionGeometry.decode(card.occlusionJson)
    val generatorRule: GeneratorRule? get() = if (isGenerator) GeneratorRegistry.byId(subquestion.subquestionKey) else null
    val promptText: String get() = ClozeText.prompt(card.text, subquestion.subquestionKey)
    val revealedSegments: List<ClozeSegment> get() = ClozeText.revealed(card.text, subquestion.subquestionKey)
    val answers: List<String> get() = ClozeText.answersFor(card.text, subquestion.subquestionKey)
}

/** What a **Runde** in **Lernen** practises besides a subject's daily Tagespensum. */
sealed interface LearningSelection : Serializable {
    /** All active Teilfragen of a single topic (**Thema üben**), outside the Tagespensum. */
    data class Topic(val topicId: Long) : LearningSelection

    /** All active Teilfragen of topics assigned to an exam (**Prüfung üben**), outside the Tagespensum. */
    data class Exam(val examId: Long) : LearningSelection

    /** All active Teilfragen matching a **Schlagwort** (**Schlagwort üben**), cross-subject, outside the Tagespensum. */
    data class Keyword(val keywordId: Long) : LearningSelection

    /** A single generator rule level (**Generator üben**), outside the Tagespensum. */
    data class Generator(val subquestionId: Long) : LearningSelection

    /** Teilfragen answered "Nochmal" today (**Nicht gewusste üben**). */
    data object Missed : LearningSelection
}

/** An active Lernen subject with open Teilfragen today (#199), ordered by most open first. */
data class OpenSubject(val id: Long, val name: String, val open: Int)

/** A Lernen exam offered in the Wish editor (#199), with its subject name. */
data class LearningExamChoice(
    val examId: Long,
    val subjectId: Long,
    val subjectName: String,
    val examName: String,
    val date: LocalDate,
    val taken: Boolean,
) {
    val label: String
        get() = if (examName.startsWith(subjectName, ignoreCase = true)) examName else "$subjectName · $examName"
}

/** Snapshot of an active [Subject]'s daily workload for the Lernen home screen. */
data class SubjectWorkload(
    val subject: Subject,
    val remaining: List<LearningPrompt>,
    val doneToday: List<LearningPrompt>,
    val missedOpenCount: Int,
    val totalCards: Int,
    val totalSubquestions: Int,
    val isRestDay: Boolean,
    val waiting: Int = 0,
    val effectiveLimit: Int? = null,
    internal val firstGradesToday: Map<Long, Int> = emptyMap(),
) {
    /** Number of due (previously reviewed) Teilfragen still open today. */
    val dueCount: Int get() = remaining.count { !it.subquestion.plan.isNew }

    /** Number of new Teilfragen still open today (0 on a Schontag). */
    val newCount: Int get() = remaining.count { it.subquestion.plan.isNew }

    /** Whether nothing of today's Tagespensum is left open. */
    val done: Boolean get() = remaining.isEmpty()
}

/** Live data observed by the Lernen practice screen. */
data class LearningRoundData(
    val subject: Subject?,
    val selectionTitle: String?,
    val remaining: List<LearningPrompt>,
    val doneToday: List<LearningPrompt>,
    val balance: RoundBalance,
    val missedOpenCount: Int,
    val isRestDay: Boolean,
    val waiting: Int = 0,
    internal val firstGradesToday: Map<Long, Int> = emptyMap(),
) {
    /**
     * Applies [askedInRound] in memory without re-querying Room: moves any item in [remaining] already asked in this
     * round into [doneToday] and computes [balance] over [askedInRound] (or [doneToday] when [askedInRound] is empty).
     */
    fun forAsked(askedInRound: Collection<Long>): LearningRoundData {
        if (askedInRound.isEmpty()) return this
        val askedSet = askedInRound.toSet()
        val doneKeys = doneToday.mapTo(mutableSetOf()) { it.key }
        val newlyDone = remaining.filter { it.key in askedSet && it.key !in doneKeys }
        val newRemaining = remaining.filter { it.key !in askedSet }
        val newDoneToday = if (newlyDone.isEmpty()) doneToday else doneToday + newlyDone
        return copy(
            remaining = newRemaining,
            doneToday = newDoneToday,
            balance = RoundBalance.ofFirstGrades(askedSet, firstGradesToday),
        )
    }
}

/** Snapshot returned by [Learning.answer] so 1-step undo ([Learning.undoAnswer]) can restore exact state. */
data class LearningAnswerRecord(
    val subquestionId: Long,
    val cardId: Long,
    val previousPlan: SubquestionPlan,
    val reviewId: Long,
) : Serializable

/**
 * Domain module for **Lernen** under Sonstiges (CONTEXT.md; ADR 0005; ADR 0006; ADR 0007; #197, #214):
 * manages subjects (**Fächer**), topics (**Themen**), Lückentext and image-occlusion cards with individually scheduled
 * **Teilfragen**, encrypted **Lernbilder** in the **Ablage**, FSRS-6 practice rounds (sharing [de.emilyshub.learningcore]),
 * Schontag awareness, and 1-step undo. Completely isolated from Dokumentation and Tracking.
 */
class Learning(
    private val database: () -> HubDatabase,
    private val clock: Clock,
    private val io: CoroutineContext = Dispatchers.IO,
    private val documents: LessonDocuments? = null,
    private val vault: Vault? = null,
    private val onWorkloadDone: suspend (subjectId: Long) -> Unit = {},
) {

    // --- Subject Folders (Ordner für Fächer, #216) ---

    /** All subject folders ordered by name. */
    fun observeFolders(): Flow<List<SubjectFolder>> =
        database().learning().observeFolders().map { list ->
            list.sortedWith(compareBy(InputText.byName) { it.name })
        }.flowOn(io)

    /** Creates a new [SubjectFolder] with [name] inside [parentId] (null = top-level). */
    suspend fun createFolder(name: String, parentId: Long? = null): FolderSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext FolderSaveResult.Blank
        if (clean.length > SubjectFolder.NAME_MAX) return@withContext FolderSaveResult.TooLong
        val dao = database().learning()
        val all = dao.allFolders()
        if (parentId != null && all.none { it.id == parentId }) return@withContext FolderSaveResult.Blank
        val key = InputText.searchable(clean)
        if (all.any { it.parentId == parentId && InputText.searchable(it.name) == key }) {
            return@withContext FolderSaveResult.Duplicate
        }
        val id = dao.insertFolder(SubjectFolder(name = clean, parentId = parentId, createdAt = clock.instant()))
        FolderSaveResult.Saved(id)
    }

    /** Renames [id] to [name] (unique among sibling folders). */
    suspend fun renameFolder(id: Long, name: String): FolderSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext FolderSaveResult.Blank
        if (clean.length > SubjectFolder.NAME_MAX) return@withContext FolderSaveResult.TooLong
        val dao = database().learning()
        val all = dao.allFolders()
        val existing = all.firstOrNull { it.id == id } ?: return@withContext FolderSaveResult.Blank
        val key = InputText.searchable(clean)
        if (all.any { it.id != id && it.parentId == existing.parentId && InputText.searchable(it.name) == key }) {
            return@withContext FolderSaveResult.Duplicate
        }
        dao.updateFolder(existing.copy(name = clean))
        FolderSaveResult.Saved(id)
    }

    /** Moves folder [id] into [newParentId] (null = top-level), rejecting cycles and sibling name collisions. */
    suspend fun moveFolder(id: Long, newParentId: Long?): FolderSaveResult = withContext(io) {
        if (newParentId == id) return@withContext FolderSaveResult.Cycle
        val dao = database().learning()
        val all = dao.allFolders()
        val byId = all.associateBy { it.id }
        val existing = byId[id] ?: return@withContext FolderSaveResult.Blank
        if (existing.parentId == newParentId) return@withContext FolderSaveResult.Saved(id)
        if (newParentId != null) {
            if (newParentId !in byId) return@withContext FolderSaveResult.Blank
            // Walk up from target parent to reject moving a folder into one of its own descendants.
            var cursor: Long? = newParentId
            val visited = mutableSetOf<Long>()
            while (cursor != null) {
                if (cursor == id || !visited.add(cursor)) return@withContext FolderSaveResult.Cycle
                cursor = byId[cursor]?.parentId
            }
        }
        val key = InputText.searchable(existing.name)
        if (all.any { it.id != id && it.parentId == newParentId && InputText.searchable(it.name) == key }) {
            return@withContext FolderSaveResult.Duplicate
        }
        dao.updateFolder(existing.copy(parentId = newParentId))
        FolderSaveResult.Saved(id)
    }

    /** Deletes folder [id], lifting its direct child folders and subjects up to its parent folder. */
    suspend fun deleteFolder(id: Long) = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        db.withTransaction {
            val existing = dao.folder(id) ?: return@withTransaction
            dao.moveChildFolders(fromParentId = id, toParentId = existing.parentId)
            dao.moveSubjectsFromFolder(fromFolderId = id, toFolderId = existing.parentId)
            dao.deleteFolder(id)
        }
    }

    // --- Subjects (Fächer) ---

    /** All subjects (active and archived), ordered by name. */
    fun observeSubjects(): Flow<List<Subject>> =
        database().learning().observeSubjects().combine(kotlinx.coroutines.flow.flowOf(Unit)) { list, _ ->
            list.sortedWith(compareBy(InputText.byName) { it.name })
        }.flowOn(io)

    /** Active (non-archived) subjects, ordered by name. */
    fun observeActiveSubjects(): Flow<List<Subject>> =
        database().learning().observeSubjects().combine(kotlinx.coroutines.flow.flowOf(Unit)) { list, _ ->
            list.filter { !it.archived }.sortedWith(compareBy(InputText.byName) { it.name })
        }.flowOn(io)

    /** A single subject by [id]. */
    fun observeSubject(id: Long): Flow<Subject?> =
        database().learning().observeSubject(id).flowOn(io)

    /** Creates a new **Fach** with [name], [newPerDay] new Teilfragen per day, and optional enclosing [folderId]. */
    suspend fun createSubject(
        name: String,
        newPerDay: Int = Subject.DEFAULT_NEW_PER_DAY,
        folderId: Long? = null,
    ): SubjectSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext SubjectSaveResult.Blank
        if (clean.length > Subject.NAME_MAX) return@withContext SubjectSaveResult.TooLong
        val dao = database().learning()
        val key = InputText.searchable(clean)
        if (dao.allSubjects().any { InputText.searchable(it.name) == key }) {
            return@withContext SubjectSaveResult.Duplicate
        }
        val validFolderId = folderId?.takeIf { dao.folder(it) != null }
        val clamped = newPerDay.coerceIn(Subject.MIN_NEW_PER_DAY, Subject.MAX_NEW_PER_DAY)
        val id = dao.insertSubject(
            Subject(name = clean, newPerDay = clamped, createdAt = clock.instant(), folderId = validFolderId),
        )
        SubjectSaveResult.Saved(id)
    }

    /** Moves [subjectId] into [folderId] (null = top-level in Lernen; #216). */
    suspend fun setSubjectFolder(subjectId: Long, folderId: Long?) = withContext(io + NonCancellable) {
        val dao = database().learning()
        val existing = dao.subject(subjectId) ?: return@withContext
        val target = folderId?.takeIf { dao.folder(it) != null }
        if (existing.folderId != target) {
            dao.updateSubject(existing.copy(folderId = target))
        }
    }

    /** Pins or unpins [subjectId] at the top of Lernen (#216). */
    suspend fun setSubjectPinned(subjectId: Long, pinned: Boolean) = withContext(io + NonCancellable) {
        val dao = database().learning()
        val existing = dao.subject(subjectId) ?: return@withContext
        if (existing.pinned != pinned) {
            dao.updateSubject(existing.copy(pinned = pinned))
        }
    }

    /** Observes all inactive (archived) non-generator cards of [subjectId] for search and individual activation (#216). */
    fun observeInactiveCards(subjectId: Long): Flow<List<InactiveCardItem>> {
        val dao = database().learning()
        return combine(dao.observeCards(subjectId), dao.observeTopics(subjectId)) { cards, topics ->
            val topicNames = topics.associate { it.id to it.name }
            cards
                .filter { it.archived && it.kind != LearningCard.KIND_GENERATOR }
                .map { card ->
                    val topicName = card.topicId?.let(topicNames::get)
                    val preview = when (card.kind) {
                        LearningCard.KIND_SEQUENCE ->
                            de.emilyshub.learningcore.SequenceCard.parse(card.text)?.let { seq ->
                                seq.prompt.ifEmpty { seq.steps.joinToString(" → ") }
                            } ?: card.text
                        else -> ClozeText.parse(card.text).plainText
                    }
                    val combinedSearch = buildString {
                        append(card.searchText.ifBlank { preview })
                        if (!topicName.isNullOrBlank()) {
                            append(' ')
                            append(topicName)
                        }
                        if (card.note.isNotBlank()) {
                            append(' ')
                            append(card.note)
                        }
                    }
                    InactiveCardItem(
                        id = card.id,
                        preview = preview,
                        topicName = topicName,
                        source = card.source,
                        edition = card.edition,
                        searchable = InputText.searchable(combinedSearch),
                    )
                }
        }.flowOn(io)
    }

    /** Renames an existing **Fach** [id] to [name]. */
    suspend fun renameSubject(id: Long, name: String): SubjectSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext SubjectSaveResult.Blank
        if (clean.length > Subject.NAME_MAX) return@withContext SubjectSaveResult.TooLong
        val dao = database().learning()
        val existing = dao.subject(id) ?: return@withContext SubjectSaveResult.Blank
        val key = InputText.searchable(clean)
        if (dao.allSubjects().any { it.id != id && InputText.searchable(it.name) == key }) {
            return@withContext SubjectSaveResult.Duplicate
        }
        dao.updateSubject(existing.copy(name = clean))
        SubjectSaveResult.Saved(id)
    }

    /** Sets how many new Teilfragen per day [subjectId] adds to its Tagespensum. */
    suspend fun setSubjectNewPerDay(subjectId: Long, newPerDay: Int) = withContext(io + NonCancellable) {
        val dao = database().learning()
        val existing = dao.subject(subjectId) ?: return@withContext
        changingWorkloads {
            dao.updateSubject(existing.copy(newPerDay = newPerDay.coerceIn(Subject.MIN_NEW_PER_DAY, Subject.MAX_NEW_PER_DAY)))
        }
    }

    /** Sets the per-subject daily backlog limit for [subjectId] (20–500 in steps of 10, or null for no limit; #199). */
    suspend fun setSubjectDailyLimit(subjectId: Long, limit: Int?) = withContext(io + NonCancellable) {
        require(LearningDailyLimits.isValidPerSubject(limit)) { "Invalid per-subject daily limit: $limit" }
        val dao = database().learning()
        val existing = dao.subject(subjectId) ?: return@withContext
        changingWorkloads {
            dao.updateSubject(existing.copy(dailyLimit = limit))
        }
    }

    /** Observes the overall Lernen daily backlog limit across all active subjects (null = no limit; #199). */
    fun observeOverallLimit(): Flow<Int?> =
        database().learning().observeSettings().map { it?.dailyLimit }.flowOn(io)

    /** Sets the overall Lernen daily backlog limit (20–1000 in steps of 10, or null for no limit; #199). */
    suspend fun setOverallLimit(limit: Int?) = withContext(io + NonCancellable) {
        require(LearningDailyLimits.isValidOverall(limit)) { "Invalid overall daily limit: $limit" }
        val dao = database().learning()
        changingWorkloads {
            dao.setSettings(LearningSettings(dailyLimit = limit))
        }
    }

    /** Observes all exams of active subjects for selection in the Wish editor (#199). */
    fun observeAllExamChoices(): Flow<List<LearningExamChoice>> {
        val dao = database().learning()
        return combine(dao.observeSubjects(), dao.observeAllExams()) { subjects, exams ->
            val activeById = subjects.filterNot { it.archived }.associateBy { it.id }
            exams.mapNotNull { exam ->
                val subject = activeById[exam.subjectId] ?: return@mapNotNull null
                LearningExamChoice(
                    examId = exam.id,
                    subjectId = subject.id,
                    subjectName = subject.name,
                    examName = exam.name,
                    date = exam.date,
                    taken = exam.taken,
                )
            }.sortedWith(compareBy<LearningExamChoice> { it.taken }.thenBy { it.date }.thenBy(InputText.byName) { it.label })
        }.flowOn(io)
    }

    /** Archives or unarchives a **Fach**: archived subjects retain all data but are not practised. */
    suspend fun setSubjectArchived(id: Long, archived: Boolean) = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        val existing = dao.subject(id) ?: return@withContext
        changingWorkloads {
            db.withTransaction {
                dao.updateSubject(existing.copy(archived = archived))
                if (archived) dao.unlinkRoutines(id)
            }
        }
    }

    /** Number of cards currently in [subjectId] (used to decide whether deletion requires explicit confirmation). */
    suspend fun cardCount(subjectId: Long): Int = withContext(io) {
        database().learning().cardCount(subjectId)
    }

    /** Deletes a **Fach** and all its topics, cards, Teilfragen, review logs, and now-unreferenced Lernbilder. */
    suspend fun deleteSubject(id: Long) = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        val today = LocalDate.now(clock)
        changingWorkloads {
            db.withTransaction {
                db.watchingGoals(today) { watch ->
                    dao.wishIdsForCardsSubject(id).forEach { watch.learningCards(it) }
                    dao.examsOf(id).forEach { exam ->
                        dao.wishIdsForExam(exam.id).forEach { watch.learningExam(it) }
                    }
                    dao.unlinkRoutines(id)
                    dao.deleteSubject(id)
                }
            }
        }
        cleanupOrphanImages()
    }

    // --- Topics (Themen) & Exams (Prüfungen) ---

    /** Observes all topics of [subjectId] with card, "sicher" Teilfrage counts, and **Schlagwörter**, open first. */
    fun observeTopics(subjectId: Long): Flow<List<TopicSummary>> {
        val dao = database().learning()
        return combine(
            dao.observeTopics(subjectId),
            dao.observeCards(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
            dao.observeKeywords(),
            dao.observeAllTopicKeywords(),
        ) { topics, cards, subquestions, keywords, topicKeywords ->
            buildTopicSummaries(topics, cards, subquestions, keywords, topicKeywords)
        }.flowOn(io)
    }

    /**
     * Observes the structured **Themen** tab plan for [subjectId] on [today]: the next upcoming exam on top,
     * upcoming exams ordered by date, topics without an exam, and taken exams (latest first).
     */
    fun observeTopicsPlan(subjectId: Long, today: LocalDate): Flow<LearningTopicsPlan> {
        val dao = database().learning()
        return combine(
            dao.observeTopics(subjectId),
            dao.observeExams(subjectId),
            dao.observeCards(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
            dao.observeKeywords(),
            dao.observeAllTopicKeywords(),
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val topics = values[0] as List<LearningTopic>
            @Suppress("UNCHECKED_CAST")
            val exams = values[1] as List<LearningExam>
            @Suppress("UNCHECKED_CAST")
            val cards = values[2] as List<LearningCard>
            @Suppress("UNCHECKED_CAST")
            val subquestions = values[3] as List<LearningSubquestion>
            @Suppress("UNCHECKED_CAST")
            val keywords = values[4] as List<LearningKeyword>
            @Suppress("UNCHECKED_CAST")
            val topicKeywords = values[5] as List<LearningTopicKeyword>

            val summaries = buildTopicSummaries(topics, cards, subquestions, keywords, topicKeywords)
            val summariesByExam = summaries.groupBy { it.topic.examId }

            fun statusOf(exam: LearningExam): LearningExamStatus {
                val examSummaries = summariesByExam[exam.id].orEmpty()
                return LearningExamStatus(
                    exam = exam,
                    days = ChronoUnit.DAYS.between(today, exam.date),
                    open = examSummaries.count { !it.topic.done },
                    topics = examSummaries.size,
                    cardCount = examSummaries.sumOf { it.cardCount },
                    subquestionCount = examSummaries.sumOf { it.subquestionCount },
                    sureCount = examSummaries.sumOf { it.sureCount },
                )
            }

            fun groupOf(exam: LearningExam): LearningTopicGroup = LearningTopicGroup(
                exam = statusOf(exam),
                topics = summariesByExam[exam.id].orEmpty(),
            )

            val byDate = compareBy<LearningExam> { it.date }.thenBy { it.id }
            val upcoming = exams.filterNot { it.taken }.sortedWith(byDate).map(::groupOf)
            val taken = exams.filter { it.taken }.sortedWith(byDate.reversed()).map(::groupOf)
            val withoutExam = LearningTopicGroup(exam = null, topics = summariesByExam[null].orEmpty())
            LearningTopicsPlan(
                next = upcoming.firstOrNull()?.exam,
                upcoming = upcoming,
                withoutExam = withoutExam,
                taken = taken,
            )
        }.flowOn(io)
    }

    /** Creates a new **Thema** under [subjectId], optionally assigned to [examId] and tagged with [keywordIds]. */
    suspend fun createTopic(
        subjectId: Long,
        name: String,
        examId: Long? = null,
        keywordIds: Set<Long> = emptySet(),
    ): TopicSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext TopicSaveResult.Blank
        if (clean.length > LearningTopic.NAME_MAX) return@withContext TopicSaveResult.TooLong
        val db = database()
        val dao = db.learning()
        val key = InputText.searchable(clean)
        if (dao.topicsOf(subjectId).any { InputText.searchable(it.name) == key }) {
            return@withContext TopicSaveResult.Duplicate
        }
        val id = db.withTransaction {
            val insertedId = dao.insertTopic(
                LearningTopic(
                    subjectId = subjectId,
                    name = clean,
                    createdAt = clock.instant(),
                    examId = examId,
                ),
            )
            keywordIds.forEach { kwId -> dao.insertTopicKeyword(LearningTopicKeyword(insertedId, kwId)) }
            insertedId
        }
        TopicSaveResult.Saved(id)
    }

    /** Renames an existing **Thema** [id]. */
    suspend fun renameTopic(id: Long, name: String): TopicSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext TopicSaveResult.Blank
        if (clean.length > LearningTopic.NAME_MAX) return@withContext TopicSaveResult.TooLong
        val dao = database().learning()
        val existing = dao.topic(id) ?: return@withContext TopicSaveResult.Blank
        val key = InputText.searchable(clean)
        if (dao.topicsOf(existing.subjectId).any { it.id != id && InputText.searchable(it.name) == key }) {
            return@withContext TopicSaveResult.Duplicate
        }
        dao.updateTopic(existing.copy(name = clean))
        TopicSaveResult.Saved(id)
    }

    /** Ticks a **Thema** off (`done = true`) or reopens it (`done = false`). */
    suspend fun setTopicDone(id: Long, done: Boolean) = withContext(io) {
        val dao = database().learning()
        val existing = dao.topic(id) ?: return@withContext
        dao.updateTopic(existing.copy(done = done))
    }

    /** Assigns [topicId] to [examId] (or removes it from any exam when `examId == null`). */
    suspend fun moveTopicToExam(topicId: Long, examId: Long?) = withContext(io) {
        val dao = database().learning()
        val existing = dao.topic(topicId) ?: return@withContext
        dao.updateTopic(existing.copy(examId = examId))
    }

    /** Replaces the **Schlagwörter** attached to [topicId]. */
    suspend fun setTopicKeywords(topicId: Long, keywordIds: Set<Long>) = withContext(io) {
        val db = database()
        val dao = db.learning()
        db.withTransaction {
            dao.clearTopicKeywords(topicId)
            keywordIds.forEach { kwId -> dao.insertTopicKeyword(LearningTopicKeyword(topicId, kwId)) }
        }
    }

    /** Loads the **Schlagwort** IDs directly attached to [topicId]. */
    suspend fun topicKeywordIds(topicId: Long): Set<Long> = withContext(io) {
        database().learning().topicKeywordIds(topicId).toSet()
    }

    /** Deletes a **Thema**; its cards stay intact with `topicId = null` (`ON DELETE SET NULL`). */
    suspend fun deleteTopic(id: Long) = withContext(io) {
        database().learning().deleteTopic(id)
    }

    /** Creates a new **Prüfung** under [subjectId]. */
    suspend fun createExam(subjectId: Long, draft: LearningExamDraft): LearningExamSaveResult = withContext(io) {
        val clean = InputText.singleLine(draft.name)
        if (!InputText.isVisible(clean)) return@withContext LearningExamSaveResult.Blank
        if (clean.length > LearningExam.NAME_MAX) return@withContext LearningExamSaveResult.TooLong
        val id = database().learning().insertExam(
            LearningExam(
                subjectId = subjectId,
                name = clean,
                date = draft.date,
                createdAt = clock.instant(),
            ),
        )
        LearningExamSaveResult.Saved(id)
    }

    /** Updates name and date of an existing **Prüfung** [examId]. */
    suspend fun updateExam(examId: Long, draft: LearningExamDraft): LearningExamSaveResult = withContext(io) {
        val clean = InputText.singleLine(draft.name)
        if (!InputText.isVisible(clean)) return@withContext LearningExamSaveResult.Blank
        if (clean.length > LearningExam.NAME_MAX) return@withContext LearningExamSaveResult.TooLong
        val dao = database().learning()
        val existing = dao.exam(examId) ?: return@withContext LearningExamSaveResult.Blank
        dao.updateExam(existing.copy(name = clean, date = draft.date))
        LearningExamSaveResult.Saved(examId)
    }

    /** Marks a **Prüfung** [examId] as taken (with optional free-text [result]) or reopens it. */
    suspend fun setExamTaken(examId: Long, taken: Boolean, result: String = "") = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        val existing = dao.exam(examId) ?: return@withContext
        val cleanResult = if (taken) result.trim().take(LearningExam.RESULT_MAX) else ""
        val today = LocalDate.now(clock)
        db.withTransaction {
            db.watchingGoals(today) { watch ->
                dao.wishIdsForExam(examId).forEach { watch.learningExam(it) }
                dao.updateExam(existing.copy(taken = taken, result = cleanResult))
            }
        }
    }

    /** Deletes a **Prüfung**; its topics stay intact with `examId = null` (`ON DELETE SET NULL`). */
    suspend fun deleteExam(examId: Long) = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        val today = LocalDate.now(clock)
        db.withTransaction {
            db.watchingGoals(today) { watch ->
                dao.wishIdsForExam(examId).forEach { watch.learningExam(it) }
                dao.deleteExam(examId)
            }
        }
    }

    // --- Keywords (bereichsinterne Schlagwörter) ---

    /** Observes all **Schlagwörter** in **Lernen** (strictly separate from everyday tags), ordered by name. */
    fun observeKeywords(): Flow<List<LearningKeyword>> =
        database().learning().observeKeywords().combine(flowOf(Unit)) { list, _ ->
            list.sortedWith(compareBy(InputText.byName) { it.name })
        }.flowOn(io)

    /** Creates a new **Schlagwort** in **Lernen**. */
    suspend fun createKeyword(name: String): KeywordSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext KeywordSaveResult.Blank
        if (clean.length > LearningKeyword.NAME_MAX) return@withContext KeywordSaveResult.TooLong
        val dao = database().learning()
        val key = InputText.searchable(clean)
        if (dao.allKeywords().any { InputText.searchable(it.name) == key }) {
            return@withContext KeywordSaveResult.Duplicate
        }
        val id = dao.insertKeyword(LearningKeyword(name = clean, createdAt = clock.instant()))
        KeywordSaveResult.Saved(id)
    }

    /** Renames an existing **Schlagwort** [id]. */
    suspend fun renameKeyword(id: Long, name: String): KeywordSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext KeywordSaveResult.Blank
        if (clean.length > LearningKeyword.NAME_MAX) return@withContext KeywordSaveResult.TooLong
        val dao = database().learning()
        val existing = dao.keyword(id) ?: return@withContext KeywordSaveResult.Blank
        val key = InputText.searchable(clean)
        if (dao.allKeywords().any { it.id != id && InputText.searchable(it.name) == key }) {
            return@withContext KeywordSaveResult.Duplicate
        }
        dao.updateKeyword(existing.copy(name = clean))
        KeywordSaveResult.Saved(id)
    }

    /** Deletes a **Schlagwort** and cascades its topic/card links. */
    suspend fun deleteKeyword(id: Long) = withContext(io) {
        database().learning().deleteKeyword(id)
    }

    // --- Cards (Lückentext-Karten) ---

    /** Observes all cards of [subjectId] with their topic name, Teilfragen, "hakt" state, and effective **Schlagwörter**. */
    fun observeCards(subjectId: Long): Flow<List<CardSummary>> {
        val dao = database().learning()
        return combine(
            dao.observeCards(subjectId),
            dao.observeTopics(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
            dao.observeReviewsOfSubject(subjectId),
            dao.observeKeywords(),
            dao.observeAllTopicKeywords(),
            dao.observeAllCardKeywords(),
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val cards = values[0] as List<LearningCard>
            @Suppress("UNCHECKED_CAST")
            val topics = values[1] as List<LearningTopic>
            @Suppress("UNCHECKED_CAST")
            val subquestions = values[2] as List<LearningSubquestion>
            @Suppress("UNCHECKED_CAST")
            val reviews = values[3] as List<LearningReview>
            @Suppress("UNCHECKED_CAST")
            val keywords = values[4] as List<LearningKeyword>
            @Suppress("UNCHECKED_CAST")
            val topicKeywords = values[5] as List<LearningTopicKeyword>
            @Suppress("UNCHECKED_CAST")
            val cardKeywords = values[6] as List<LearningCardKeyword>

            val topicNames = topics.associate { it.id to it.name }
            val subsByCard = subquestions.groupBy { it.cardId }
            val stuckCards = Stuck.stuckCards(reviews.map { it.toCore() })
            val keywordsById = keywords.associateBy { it.id }
            val kwIdsByTopic = topicKeywords.groupBy({ it.topicId }, { it.keywordId })
            val kwIdsByCard = cardKeywords.groupBy({ it.cardId }, { it.keywordId })

            cards.filter { !it.archived }.map { card ->
                val effectiveKwIds = buildSet {
                    addAll(kwIdsByCard[card.id].orEmpty())
                    card.topicId?.let { addAll(kwIdsByTopic[it].orEmpty()) }
                }
                val effectiveKeywords = effectiveKwIds
                    .mapNotNull(keywordsById::get)
                    .sortedWith(compareBy(InputText.byName) { it.name })
                CardSummary(
                    card = card,
                    topicName = card.topicId?.let(topicNames::get),
                    subquestions = subsByCard[card.id].orEmpty(),
                    stuck = card.id in stuckCards,
                    keywords = effectiveKeywords,
                )
            }
        }.flowOn(io)
    }

    /** Loads a single card by [id] for editing. */
    suspend fun card(id: Long): LearningCard? = withContext(io) {
        database().learning().card(id)
    }

    /** Loads the **Schlagwort** IDs directly attached to [cardId]. */
    suspend fun cardKeywordIds(cardId: Long): Set<Long> = withContext(io) {
        database().learning().cardKeywordIds(cardId).toSet()
    }

    /**
     * Checks whether another card in [subjectId] already has the exact same normalized text (non-blocking hint;
     * Lernen intentionally has no hard duplicate block).
     */
    suspend fun hasDuplicateText(subjectId: Long, text: String, excludeCardId: Long? = null): Boolean = withContext(io) {
        val normalized = InputText.searchable(ClozeText.parse(text).plainText)
        if (normalized.isEmpty()) return@withContext false
        database().learning().cardsOf(subjectId).any { existing ->
            existing.id != excludeCardId &&
                InputText.searchable(ClozeText.parse(existing.text).plainText) == normalized
        }
    }

    /**
     * Creates (`cardId == null`) or updates (`cardId != null`) a Lückentext or image-occlusion card,
     * reconciles its **Teilfragen** (`lern_teilfragen`), updates its direct **Schlagwörter** (`lern_karte_schlagwoerter`),
     * and cleans up any Lernbild that became unreferenced.
     */
    suspend fun saveCard(cardId: Long?, draft: LearningCardDraft): CardSaveResult = withContext(io) {
        val rawNote = draft.note.trim()
        val rawSource = InputText.singleLine(draft.source)
        val rawEdition = InputText.singleLine(draft.edition)

        if (rawNote.length > LearningCard.NOTE_MAX) return@withContext CardSaveResult.NoteTooLong
        if (rawSource.length > LearningCard.SOURCE_MAX) return@withContext CardSaveResult.SourceTooLong
        if (rawEdition.length > LearningCard.EDITION_MAX) return@withContext CardSaveResult.EditionTooLong

        val isSequence = draft.kind == LearningCard.KIND_SEQUENCE
        val isOcclusion = !isSequence && draft.imageId != null && draft.occlusions.isNotEmpty()
        val storedText: String
        val subquestionKeys: List<String>
        val searchText: String
        val kind: String
        val defaultDemand: Demand
        val storedImageId: Long?
        val occlusionJson: String?

        if (isSequence) {
            val steps = draft.sequenceSteps
                .map { InputText.singleLine(it) }
                .filter { InputText.isVisible(it) }
            if (steps.size !in SequenceCard.MIN_STEPS..SequenceCard.MAX_STEPS) {
                return@withContext CardSaveResult.TooFewSteps
            }
            val prompt = InputText.singleLine(draft.text)
            val seq = SequenceCard(prompt = prompt, steps = steps)
            storedText = seq.serialize()
            if (storedText.length > LearningCard.TEXT_MAX) return@withContext CardSaveResult.TextTooLong
            subquestionKeys = listOf(LearningCard.SEQUENCE_KEY)
            searchText = sequenceSearchText(seq, rawNote, rawSource, rawEdition)
            kind = LearningCard.KIND_SEQUENCE
            defaultDemand = Demand.Easy
            storedImageId = null
            occlusionJson = null
        } else {
            val rawText = draft.text.trim()
            if (rawText.length > LearningCard.TEXT_MAX) return@withContext CardSaveResult.TextTooLong
            val parsed = ClozeText.parse(rawText)
            subquestionKeys = if (isOcclusion) {
                OcclusionGeometry.groups(draft.occlusions)
            } else {
                parsed.groups.map { it.key }
            }
            if (subquestionKeys.isEmpty()) return@withContext CardSaveResult.NoCloze
            val occlusionLabels = draft.occlusions.mapNotNull { it.label.takeIf(String::isNotBlank) }.joinToString(" ")
            storedText = rawText
            searchText = listOf(
                ClozeText.searchText(rawText, rawNote, rawSource, rawEdition),
                occlusionLabels,
            ).filter { it.isNotBlank() }.joinToString(" ")
            kind = if (isOcclusion) LearningCard.KIND_IMAGE_OCCLUSION else LearningCard.KIND_CLOZE
            defaultDemand = Demand.Medium
            storedImageId = draft.imageId
            occlusionJson = if (isOcclusion) OcclusionGeometry.encode(draft.occlusions) else null
        }

        val db = database()
        val dao = db.learning()
        var previousImageId: Long? = null

        val savedId = db.withTransaction {
            val id: Long = if (cardId == null) {
                dao.insertCard(
                    LearningCard(
                        subjectId = draft.subjectId,
                        topicId = draft.topicId,
                        kind = kind,
                        text = storedText,
                        note = rawNote,
                        source = rawSource,
                        edition = rawEdition,
                        searchText = searchText,
                        createdAt = clock.instant(),
                        imageId = storedImageId,
                        occlusionJson = occlusionJson,
                    ),
                )
            } else {
                val existing = dao.card(cardId) ?: return@withTransaction null
                previousImageId = existing.imageId
                dao.updateCard(
                    existing.copy(
                        topicId = draft.topicId,
                        kind = kind,
                        text = storedText,
                        note = rawNote,
                        source = rawSource,
                        edition = rawEdition,
                        searchText = searchText,
                        imageId = storedImageId,
                        occlusionJson = occlusionJson,
                    ),
                )
                cardId
            }

            val existingSubs = dao.subquestionsOfCard(id).associateBy { it.subquestionKey }
            val newKeys = subquestionKeys.toSet()

            for (key in subquestionKeys) {
                val prev = existingSubs[key]
                if (prev == null) {
                    dao.insertSubquestion(
                        LearningSubquestion(
                            cardId = id,
                            subquestionKey = key,
                            demand = defaultDemand,
                            active = true,
                        ),
                    )
                } else if (!prev.active) {
                    dao.updateSubquestion(prev.copy(active = true))
                }
            }

            for ((key, prev) in existingSubs) {
                if (key !in newKeys) {
                    if (prev.plan.isNew) {
                        dao.deleteSubquestion(prev.id)
                    } else if (prev.active) {
                        dao.updateSubquestion(prev.copy(active = false))
                    }
                }
            }

            dao.clearCardKeywords(id)
            draft.keywordIds.forEach { kwId -> dao.insertCardKeyword(LearningCardKeyword(id, kwId)) }
            id
        } ?: return@withContext CardSaveResult.NoCloze

        if (previousImageId != null && previousImageId != storedImageId) {
            cleanupOrphanImages()
        }
        CardSaveResult.Saved(savedId)
    }

    /** Deletes a card, cascades its Teilfragen/review logs, and cleans up any now-unreferenced Lernbild. */
    suspend fun deleteCard(id: Long) = withContext(io) {
        database().learning().deleteCard(id)
        cleanupOrphanImages()
    }

    // --- Lernbilder (ADR 0007; #214) ---

    /** Live **Lernbild** storage usage against the combined cap (500 images / 25 MB total / 7× nightly backup estimate). */
    fun observeImageStorage(): Flow<LearningImageStorage> =
        database().learning().observeAllImages().map { images ->
            LearningImageStorage(
                count = images.size,
                totalBytes = images.sumOf { it.bytes },
            )
        }.flowOn(io)

    /** Snapshot of current **Lernbild** storage usage. */
    suspend fun imageStorage(): LearningImageStorage = withContext(io) {
        val images = database().learning().allImages()
        LearningImageStorage(count = images.size, totalBytes = images.sumOf { it.bytes })
    }

    /** Metadata row for [imageId], or null if missing. */
    suspend fun learningImage(imageId: Long): LearningImage? = withContext(io) {
        database().learning().image(imageId)
    }

    /** Decrypted WebP bytes for [imageId] from the encrypted Ablage; null if missing or unreadable. */
    suspend fun readLearningImageBytes(imageId: Long): ByteArray? = withContext(io) {
        val image = database().learning().image(imageId) ?: return@withContext null
        vault?.read(image.file)
    }

    /** Decodes a display [android.graphics.Bitmap] for [imageId] off the main thread (`io`). */
    suspend fun decodeLearningImagePreview(imageId: Long): android.graphics.Bitmap? = withContext(io) {
        val bytes = readLearningImageBytes(imageId) ?: return@withContext null
        de.emilyshub.languages.Photos.preview(bytes, LearningImageProcessor.MAX_OUTPUT_EDGE)
    }

    /** Imports a **Lernbild** from SAF [address] through [LessonDocuments] into the encrypted Ablage. */
    suspend fun importLearningImage(address: String): LearningImageImportResult = withContext(io) {
        val picked = documents?.read(address, LearningImageProcessor.MAX_INPUT_BYTES + 1)
            ?: return@withContext LearningImageImportResult.Unreadable
        if (picked.bytes.size > LearningImageProcessor.MAX_INPUT_BYTES) {
            return@withContext LearningImageImportResult.TooLarge
        }
        importLearningImageBytes(picked.bytes)
    }

    /**
     * Imports raw image [rawBytes] into the encrypted Ablage (`Vault`, ADR 0007):
     * deduplicates by source hash or normalized WebP SHA-256, guards against pixel bombs, flattens onto white,
     * scales to ≤ 1 200 px, encodes as `WEBP_LOSSY` (≤ 512 KB), and enforces the combined 500-file / 25 MB cap.
     */
    suspend fun importLearningImageBytes(rawBytes: ByteArray): LearningImageImportResult = withContext(io) {
        val activeVault = vault ?: return@withContext LearningImageImportResult.Unreadable
        if (rawBytes.isEmpty()) return@withContext LearningImageImportResult.Unreadable
        if (rawBytes.size > LearningImageProcessor.MAX_INPUT_BYTES) return@withContext LearningImageImportResult.TooLarge

        val db = database()
        val dao = db.learning()

        // Fast-path source-hash deduplication before bitmap decoding.
        val sourceSha256 = LearningImageProcessor.sha256Hex(rawBytes)
        dao.imageBySourceSha256(sourceSha256)?.let { existing ->
            if (activeVault.read(existing.file) != null) {
                return@withContext LearningImageImportResult.Imported(existing, deduplicated = true)
            }
        }

        val processed = LearningImageProcessor.process(rawBytes)
        val ready = when (processed) {
            is ProcessedLearningImage.Ready -> processed
            ProcessedLearningImage.Unreadable -> return@withContext LearningImageImportResult.Unreadable
            ProcessedLearningImage.PixelBomb -> return@withContext LearningImageImportResult.PixelBomb
            ProcessedLearningImage.TooLargeAfterEncode -> return@withContext LearningImageImportResult.TooLarge
        }

        activeVault.changing(db) {
            dao.imageBySha256(ready.sha256)?.let { existing ->
                return@changing LearningImageImportResult.Imported(existing, deduplicated = true)
            }
            val current = dao.allImages()
            if (current.size >= Vault.MAX_LEARNING_IMAGES) {
                return@changing LearningImageImportResult.CountLimitReached
            }
            val usedBytes = current.sumOf { it.bytes }
            if (usedBytes + ready.webpBytes.size.toLong() > Vault.MAX_LEARNING_IMAGES_TOTAL_BYTES) {
                return@changing LearningImageImportResult.StorageLimitReached
            }
            val file = activeVault.keep(ready.webpBytes)
            take(file)
            val entity = LearningImage(
                sha256 = ready.sha256,
                sourceSha256 = ready.sourceSha256,
                file = file,
                bytes = ready.webpBytes.size.toLong(),
                width = ready.width,
                height = ready.height,
                createdAt = clock.instant(),
            )
            val id = dao.insertImage(entity)
            LearningImageImportResult.Imported(entity.copy(id = id), deduplicated = false)
        }
    }

    /** Deletes any `lern_bilder` rows no longer referenced by any card and releases their encrypted Ablage files. */
    suspend fun cleanupOrphanImages() = withContext(io) {
        val db = database()
        val dao = db.learning()
        val activeVault = vault
        if (activeVault != null) {
            activeVault.changing(db) {
                val orphans = dao.orphanImages()
                for (orphan in orphans) {
                    dao.deleteImage(orphan.id)
                    release(orphan.file)
                }
            }
        } else {
            for (orphan in dao.orphanImages()) {
                dao.deleteImage(orphan.id)
            }
        }
    }

    // --- Evaluation (Auswertung) ---

    /**
     * Observes the quiet **Auswertung** for [subjectId] as of [today]: total, sure, due today, and stuck Teilfragen,
     * practised days/answers/known-rate (excluding each Teilfrage's very first answer), and 7-day preview (omitted for
     * archived subjects).
     */
    fun observeEvaluation(subjectId: Long, today: LocalDate): Flow<LearningEvaluation?> {
        val dao = database().learning()
        return combine(
            dao.observeSubject(subjectId),
            dao.observeCards(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
            dao.observeReviewsOfSubject(subjectId),
        ) { subject, cards, subquestions, reviews ->
            subject ?: return@combine null
            val activeCardIds = cards.filter { !it.archived }.mapTo(mutableSetOf()) { it.id }
            val activeSubs = subquestions.filter { it.active && it.cardId in activeCardIds }
            val stuckKeys = Stuck.stuckKeys(reviews.map { it.toCore() })
            LearningEvaluation(
                subject = subject,
                totalSubquestions = activeSubs.size,
                sureSubquestions = activeSubs.count { it.plan.isSure },
                dueTodaySubquestions = activeSubs.count { it.plan.dueOn(today) },
                stuckSubquestions = activeSubs.count { it.id in stuckKeys },
                practised = LearningPractised.of(reviews, today, clock.zone),
                preview = if (subject.archived) null else LearningDuePreview.of(activeSubs, today),
            )
        }.flowOn(io)
    }

    // --- Workloads & Practice (Runde) ---

    /**
     * Observes today's workloads for all **active** (non-archived) subjects, applying per-subject and overall Lernen
     * backlog limits (#199) and respecting Schontag (0 new Teilfragen while due ones remain).
     */
    fun observeHomeWorkloads(today: LocalDate): Flow<List<SubjectWorkload>> {
        val db = database()
        val dao = db.learning()
        val since = sinceBefore(today)
        return combine(
            dao.observeSubjects(),
            dao.observeAllCards(),
            dao.observeAllSubquestions(),
            dao.observeReviewsSince(since),
            dao.observeSettings(),
            db.routines().observeIsRestDay(today),
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val subjects = values[0] as List<Subject>
            @Suppress("UNCHECKED_CAST")
            val cards = values[1] as List<LearningCard>
            @Suppress("UNCHECKED_CAST")
            val subquestions = values[2] as List<LearningSubquestion>
            @Suppress("UNCHECKED_CAST")
            val reviews = values[3] as List<LearningReview>
            val settings = values[4] as LearningSettings?
            val isRestDay = values[5] as Boolean

            val planned = LearningDailyLimits.workloads(
                subjects = subjects,
                cards = cards,
                subquestions = subquestions,
                reviews = reviews,
                overall = settings?.dailyLimit,
                today = today,
                zone = clock.zone,
                restDay = isRestDay,
                dueOrder = DUE_ORDER,
                newOrder = NEW_ORDER,
            )

            val allCardsById = cards.associateBy { it.id }
            val activeCards = cards.filter { !it.archived }
            val cardsById = activeCards.associateBy { it.id }
            val cardsBySubject = activeCards.groupBy { it.subjectId }
            val activeSubsBySubject = subquestions
                .filter { it.active && it.cardId in cardsById }
                .groupBy { sub -> cardsById[sub.cardId]?.subjectId }
            val reviewsBySubject = reviews.groupBy { rev -> allCardsById[rev.cardId]?.subjectId }

            subjects
                .filter { !it.archived }
                .sortedWith(compareBy(InputText.byName) { it.name })
                .map { subject ->
                    val subjectCards = cardsBySubject[subject.id].orEmpty()
                    val subjectSubs = activeSubsBySubject[subject.id].orEmpty()
                    val subjectReviews = reviewsBySubject[subject.id].orEmpty().map { it.toCore() }
                    val coreItems = subjectSubs.map { it.toCore() }
                    val plannedSubject = planned.getValue(subject.id)
                    val workload = plannedSubject.workload
                    val missed = MissedSubquestions.of(coreItems, subjectReviews, today, clock.zone)
                    val subById = subjectSubs.associateBy { it.id }
                    fun toPrompts(list: List<Subquestion<Long>>): List<LearningPrompt> = list.mapNotNull { item ->
                        val sub = subById[item.key] ?: return@mapNotNull null
                        val card = cardsById[sub.cardId] ?: return@mapNotNull null
                        LearningPrompt(card, sub)
                    }
                    SubjectWorkload(
                        subject = subject,
                        remaining = toPrompts(workload.remaining),
                        doneToday = toPrompts(workload.doneToday),
                        missedOpenCount = missed.open.size,
                        totalCards = subjectCards.size,
                        totalSubquestions = subjectSubs.size,
                        isRestDay = isRestDay,
                        waiting = workload.waiting,
                        effectiveLimit = plannedSubject.effectiveLimit,
                        firstGradesToday = RoundBalance.firstGradesOn(subjectReviews, today, clock.zone),
                    )
                }
        }.flowOn(io)
    }

    /**
     * Active subjects with open Teilfragen on [today] (excluding [except]), sorted by most open first, then by name.
     * Powers the Heute top bar Lernen icon (#199).
     */
    fun observeOpenSubjects(today: LocalDate, except: Long? = null): Flow<List<OpenSubject>> =
        observeHomeWorkloads(today).map { list ->
            list.filter { it.subject.id != except && it.remaining.isNotEmpty() }
                .map { OpenSubject(it.subject.id, it.subject.name, it.remaining.size) }
                .sortedWith(compareByDescending(OpenSubject::open).then(compareBy(InputText.byName, OpenSubject::name)))
        }

    /**
     * While collected, on each day in [days]: notifies [onWorkloadDone] for any active subject whose Tagespensum
     * is complete at its daily limit with more due Teilfragen waiting beyond it (#199).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun tellDoneAtLimit(days: Flow<LocalDate>) {
        days.flatMapLatest { today ->
            observeHomeWorkloads(today)
                .map { list -> list.filter { it.done && it.waiting > 0 }.mapTo(mutableSetOf()) { it.subject.id } }
                .distinctUntilChanged()
        }.collect { doneSubjects -> doneSubjects.forEach { onWorkloadDone(it) } }
    }

    private fun sinceBefore(today: LocalDate): java.time.Instant =
        today.minusDays(1).atStartOfDay(clock.zone).toInstant()

    private suspend fun currentWorkloads(today: LocalDate): Map<Long, LearningDailyLimits.PlannedSubject> {
        val db = database()
        val dao = db.learning()
        return LearningDailyLimits.workloadsByCardRef(
            subjects = dao.allSubjects(),
            cardRefs = dao.allCardSubjectRefs(),
            subquestions = dao.allSubquestions(),
            reviews = dao.reviewsSince(sinceBefore(today)),
            overall = dao.settings()?.dailyLimit,
            today = today,
            zone = clock.zone,
            restDay = db.routines().isRestDay(today),
            dueOrder = DUE_ORDER,
            newOrder = NEW_ORDER,
        )
    }

    private suspend fun isSubjectWorkloadDone(subjectId: Long, today: LocalDate): Boolean {
        val db = database()
        val dao = db.learning()
        val overall = dao.settings()?.dailyLimit
        if (overall != null) {
            return currentWorkloads(today)[subjectId]?.workload?.done == true
        }
        val subject = dao.subject(subjectId) ?: return false
        if (subject.archived) return false
        val activeSubs = dao.activeSubquestionsOfSubject(subjectId).map { it.toCore() }
        val reviews = dao.reviewsOfSubjectSince(subjectId, sinceBefore(today)).map { it.toCore() }
        val asked = AskedToday.of(reviews, today, clock.zone)
        val workload = SubquestionWorkload.of(
            items = activeSubs,
            newPerDay = subject.newPerDay,
            today = today,
            limit = subject.dailyLimit,
            asked = asked,
            restDay = db.routines().isRestDay(today),
            dueOrder = DUE_ORDER,
            newOrder = NEW_ORDER,
        )
        return workload.done
    }

    private suspend fun <T> changingWorkloads(change: suspend () -> T): T {
        val today = LocalDate.now(clock)
        val before = currentWorkloads(today)
        val result = change()
        val after = currentWorkloads(today)
        after.filter { (id, planned) -> planned.workload.done && before[id]?.workload?.done == false }
            .keys
            .forEach { onWorkloadDone(it) }
        return result
    }

    /**
     * Observes the live round data for [subjectId] (or cross-subject when `subjectId == null` with
     * [LearningSelection.Keyword]) and optional [selection]:
     * - `null`: daily Tagespensum of [subjectId] (respecting per-subject and overall Lernen daily limits)
     * - [LearningSelection.Topic]: Thema üben (outside Tagespensum)
     * - [LearningSelection.Exam]: Prüfung üben (all topics of that exam, outside Tagespensum)
     * - [LearningSelection.Keyword]: Schlagwort üben (across all active subjects when `subjectId == null`, outside Tagespensum)
     * - [LearningSelection.Missed]: Nicht gewusste üben
     */
    fun observeRound(
        subjectId: Long?,
        selection: LearningSelection?,
        today: LocalDate,
        askedInRound: Collection<Long> = emptyList(),
    ): Flow<LearningRoundData> {
        if (selection is LearningSelection.Keyword && subjectId == null) {
            return observeKeywordRound(selection.keywordId, today, askedInRound)
        }
        val sid = subjectId ?: return flowOf(
            LearningRoundData(
                subject = null,
                selectionTitle = null,
                remaining = emptyList(),
                doneToday = emptyList(),
                balance = RoundBalance(0, 0),
                missedOpenCount = 0,
                isRestDay = false,
            ),
        )
        if (selection == null) {
            return observeHomeWorkloads(today).map { workloads ->
                val sw = workloads.firstOrNull { it.subject.id == sid }
                val firstGrades = sw?.firstGradesToday.orEmpty()
                val doneKeys = sw?.doneToday.orEmpty().map { it.key }
                LearningRoundData(
                    subject = sw?.subject,
                    selectionTitle = null,
                    remaining = sw?.remaining.orEmpty(),
                    doneToday = sw?.doneToday.orEmpty(),
                    balance = RoundBalance.ofFirstGrades(doneKeys, firstGrades),
                    missedOpenCount = sw?.missedOpenCount ?: 0,
                    isRestDay = sw?.isRestDay ?: false,
                    waiting = sw?.waiting ?: 0,
                    firstGradesToday = firstGrades,
                ).forAsked(askedInRound)
            }.flowOn(io)
        }
        val db = database()
        val dao = db.learning()
        val startOfDay = today.atStartOfDay(clock.zone).toInstant()
        return combine(
            dao.observeSubject(sid),
            dao.observeTopics(sid),
            dao.observeExams(sid),
            dao.observeCards(sid),
            dao.observeSubquestionsOfSubject(sid),
            dao.observeReviewsSince(startOfDay),
            db.routines().observeIsRestDay(today),
            dao.observeKeywords(),
            dao.observeAllTopicKeywords(),
            dao.observeAllCardKeywords(),
        ) { values ->
            val subject = values[0] as Subject?
            @Suppress("UNCHECKED_CAST")
            val topics = values[1] as List<LearningTopic>
            @Suppress("UNCHECKED_CAST")
            val exams = values[2] as List<LearningExam>
            @Suppress("UNCHECKED_CAST")
            val cards = values[3] as List<LearningCard>
            @Suppress("UNCHECKED_CAST")
            val subquestions = values[4] as List<LearningSubquestion>
            @Suppress("UNCHECKED_CAST")
            val allReviews = values[5] as List<LearningReview>
            val isRestDay = values[6] as Boolean
            @Suppress("UNCHECKED_CAST")
            val keywords = values[7] as List<LearningKeyword>
            @Suppress("UNCHECKED_CAST")
            val topicKeywords = values[8] as List<LearningTopicKeyword>
            @Suppress("UNCHECKED_CAST")
            val cardKeywords = values[9] as List<LearningCardKeyword>

            val allCardsById = cards.associateBy { it.id }
            val cardsById = cards.filter { !it.archived }.associateBy { it.id }
            val subjectReviews = allReviews.filter { it.cardId in allCardsById }.map { it.toCore() }
            val activeSubs = subquestions.filter { it.active && it.cardId in cardsById }
            val subById = activeSubs.associateBy { it.id }

            val selectionTitle = when (selection) {
                is LearningSelection.Topic -> topics.firstOrNull { it.id == selection.topicId }?.name
                is LearningSelection.Exam -> exams.firstOrNull { it.id == selection.examId }?.name
                is LearningSelection.Keyword -> keywords.firstOrNull { it.id == selection.keywordId }?.name
                is LearningSelection.Generator -> subById[selection.subquestionId]?.let { sub ->
                    GeneratorRegistry.byId(sub.subquestionKey)?.title ?: cardsById[sub.cardId]?.text
                }
                LearningSelection.Missed, null -> null
            }

            val allCore = activeSubs.map { it.toCore() }
            val missedAll = MissedSubquestions.of(allCore, subjectReviews, today, clock.zone)

            val workload: SubquestionWorkload<Long> = when (selection) {
                null -> {
                    val asked = AskedToday.of(subjectReviews, today, clock.zone)
                    SubquestionWorkload.of(
                        items = allCore,
                        newPerDay = subject?.newPerDay ?: Subject.DEFAULT_NEW_PER_DAY,
                        today = today,
                        asked = asked,
                        restDay = isRestDay,
                        dueOrder = DUE_ORDER,
                        newOrder = NEW_ORDER,
                    )
                }
                is LearningSelection.Topic -> {
                    val topicSubs = activeSubs
                        .filter { cardsById[it.cardId]?.topicId == selection.topicId }
                        .map { it.toCore() }
                    SubquestionWorkload.ofSelection(topicSubs, askedInRound, today)
                }
                is LearningSelection.Exam -> {
                    val examTopicIds = topics.filter { it.examId == selection.examId }.mapTo(mutableSetOf()) { it.id }
                    val examSubs = activeSubs
                        .filter { cardsById[it.cardId]?.topicId in examTopicIds }
                        .map { it.toCore() }
                    SubquestionWorkload.ofSelection(examSubs, askedInRound, today)
                }
                is LearningSelection.Keyword -> {
                    val topicIdsWithKw = topicKeywords.filter { it.keywordId == selection.keywordId }.mapTo(mutableSetOf()) { it.topicId }
                    val cardIdsWithKw = cardKeywords.filter { it.keywordId == selection.keywordId }.mapTo(mutableSetOf()) { it.cardId }
                    val kwSubs = activeSubs
                        .filter { sub ->
                            val card = cardsById[sub.cardId] ?: return@filter false
                            card.id in cardIdsWithKw || (card.topicId != null && card.topicId in topicIdsWithKw)
                        }
                        .map { it.toCore() }
                    SubquestionWorkload.ofSelection(kwSubs, askedInRound, today)
                }
                is LearningSelection.Generator -> {
                    val genSubs = activeSubs
                        .filter { it.id == selection.subquestionId }
                        .map { it.toCore() }
                    SubquestionWorkload.ofSelection(genSubs, askedInRound, today)
                }
                LearningSelection.Missed -> SubquestionWorkload.ofMissed(missedAll, askedInRound)
            }

            fun toPrompts(list: List<Subquestion<Long>>): List<LearningPrompt> = list.mapNotNull { item ->
                val sub = subById[item.key] ?: return@mapNotNull null
                val card = cardsById[sub.cardId] ?: return@mapNotNull null
                LearningPrompt(card, sub)
            }

            val firstGrades = RoundBalance.firstGradesOn(subjectReviews, today, clock.zone)
            val doneKeys = workload.doneToday.map { it.key }
            LearningRoundData(
                subject = subject,
                selectionTitle = selectionTitle,
                remaining = toPrompts(workload.remaining),
                doneToday = toPrompts(workload.doneToday),
                balance = RoundBalance.ofFirstGrades(doneKeys, firstGrades),
                missedOpenCount = missedAll.open.size,
                isRestDay = isRestDay,
                firstGradesToday = firstGrades,
            ).forAsked(askedInRound)
        }.flowOn(io)
    }

    private fun observeKeywordRound(
        keywordId: Long,
        today: LocalDate,
        askedInRound: Collection<Long>,
    ): Flow<LearningRoundData> {
        val db = database()
        val dao = db.learning()
        val startOfDay = today.atStartOfDay(clock.zone).toInstant()
        return combine(
            dao.observeSubjects(),
            dao.observeAllCards(),
            dao.observeAllSubquestions(),
            dao.observeReviewsSince(startOfDay),
            db.routines().observeIsRestDay(today),
            dao.observeKeyword(keywordId),
            dao.observeAllTopicKeywords(),
            dao.observeAllCardKeywords(),
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val subjects = values[0] as List<Subject>
            @Suppress("UNCHECKED_CAST")
            val cards = values[1] as List<LearningCard>
            @Suppress("UNCHECKED_CAST")
            val subquestions = values[2] as List<LearningSubquestion>
            @Suppress("UNCHECKED_CAST")
            val allReviews = values[3] as List<LearningReview>
            val isRestDay = values[4] as Boolean
            val keyword = values[5] as LearningKeyword?
            @Suppress("UNCHECKED_CAST")
            val topicKeywords = values[6] as List<LearningTopicKeyword>
            @Suppress("UNCHECKED_CAST")
            val cardKeywords = values[7] as List<LearningCardKeyword>

            val activeSubjectIds = subjects.filterNot { it.archived }.mapTo(mutableSetOf()) { it.id }
            val topicIdsWithKw = topicKeywords.filter { it.keywordId == keywordId }.mapTo(mutableSetOf()) { it.topicId }
            val cardIdsWithKw = cardKeywords.filter { it.keywordId == keywordId }.mapTo(mutableSetOf()) { it.cardId }

            val matchingCards = cards
                .filter { card ->
                    !card.archived &&
                        card.subjectId in activeSubjectIds &&
                        (card.id in cardIdsWithKw || (card.topicId != null && card.topicId in topicIdsWithKw))
                }
                .associateBy { it.id }

            val activeSubs = subquestions.filter { it.active && it.cardId in matchingCards }
            val subById = activeSubs.associateBy { it.id }
            val matchingReviews = allReviews.filter { it.cardId in matchingCards }.map { it.toCore() }
            val coreItems = activeSubs.map { it.toCore() }

            val workload = SubquestionWorkload.ofSelection(coreItems, askedInRound, today)
            val missedAll = MissedSubquestions.of(coreItems, matchingReviews, today, clock.zone)

            fun toPrompts(list: List<Subquestion<Long>>): List<LearningPrompt> = list.mapNotNull { item ->
                val sub = subById[item.key] ?: return@mapNotNull null
                val card = matchingCards[sub.cardId] ?: return@mapNotNull null
                LearningPrompt(card, sub)
            }

            val firstGrades = RoundBalance.firstGradesOn(matchingReviews, today, clock.zone)
            val doneKeys = workload.doneToday.map { it.key }
            LearningRoundData(
                subject = null,
                selectionTitle = keyword?.name,
                remaining = toPrompts(workload.remaining),
                doneToday = toPrompts(workload.doneToday),
                balance = RoundBalance.ofFirstGrades(doneKeys, firstGrades),
                missedOpenCount = missedAll.open.size,
                isRestDay = isRestDay,
                firstGradesToday = firstGrades,
            ).forAsked(askedInRound)
        }.flowOn(io)
    }

    private fun buildTopicSummaries(
        topics: List<LearningTopic>,
        cards: List<LearningCard>,
        subquestions: List<LearningSubquestion>,
        keywords: List<LearningKeyword>,
        topicKeywords: List<LearningTopicKeyword>,
    ): List<TopicSummary> {
        val subsByCard = subquestions.filter { it.active }.groupBy { it.cardId }
        val cardsByTopic = cards.filter { !it.archived }.groupBy { it.topicId }
        val inactiveByTopic = cards.filter { it.archived && it.kind != LearningCard.KIND_GENERATOR }.groupBy { it.topicId }
        val keywordsById = keywords.associateBy { it.id }
        val kwIdsByTopic = topicKeywords.groupBy({ it.topicId }, { it.keywordId })
        return topics
            .sortedWith(compareBy<LearningTopic> { it.done }.then(compareBy(InputText.byName) { it.name }))
            .map { topic ->
                val topicCards = cardsByTopic[topic.id].orEmpty()
                val topicSubs = topicCards.flatMap { subsByCard[it.id].orEmpty() }
                val topicKws = kwIdsByTopic[topic.id].orEmpty()
                    .mapNotNull(keywordsById::get)
                    .sortedWith(compareBy(InputText.byName) { it.name })
                TopicSummary(
                    topic = topic,
                    cardCount = topicCards.size,
                    subquestionCount = topicSubs.size,
                    sureCount = topicSubs.count { it.plan.isSure },
                    keywords = topicKws,
                    inactiveCardCount = inactiveByTopic[topic.id]?.size ?: 0,
                )
            }
    }

    /**
     * Records an answer [rating] for [subquestionId] using FSRS-6 and appends a row to `lern_protokoll`.
     * Returns a [LearningAnswerRecord] for 1-step undo.
     */
    suspend fun answer(
        subquestionId: Long,
        rating: Rating,
        inWorkload: Boolean = true,
    ): LearningAnswerRecord? = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        val now = clock.instant()
        val today = now.atZone(clock.zone).toLocalDate()
        var answeredSubjectId: Long? = null
        val record = db.withTransaction {
            val sub = dao.subquestion(subquestionId) ?: return@withTransaction null
            val card = dao.card(sub.cardId)
            answeredSubjectId = card?.subjectId
            val origin = if (card?.kind == LearningCard.KIND_GENERATOR) {
                LearningReview.ORIGIN_GENERATOR
            } else {
                LearningReview.ORIGIN_CARD
            }
            val previousPlan = sub.plan
            val wasDue = previousPlan.dueOn(today)
            val nextPlan = previousPlan.answered(rating, today, countsAsNew = inWorkload)
            db.watchingGoals(today) { watch ->
                if (card != null && previousPlan.isSure != nextPlan.isSure) {
                    dao.wishIdsForCardsSubject(card.subjectId).forEach { watch.learningCards(it) }
                }
                dao.updateSubquestion(sub.withPlan(nextPlan))
                val reviewId = dao.insertReview(
                    LearningReview(
                        subquestionId = sub.id,
                        cardId = sub.cardId,
                        at = now,
                        grade = rating.grade,
                        wasDue = wasDue,
                        inWorkload = inWorkload,
                        origin = origin,
                    ),
                )
                LearningAnswerRecord(
                    subquestionId = sub.id,
                    cardId = sub.cardId,
                    previousPlan = previousPlan,
                    reviewId = reviewId,
                )
            }
        }
        val sid = answeredSubjectId
        if (record != null && inWorkload && sid != null) {
            if (isSubjectWorkloadDone(sid, today)) {
                onWorkloadDone(sid)
            }
        }
        record
    }

    /** Undoes the last persisted answer [record]: restores the previous FSRS-6 plan and removes the log row. */
    suspend fun undoAnswer(record: LearningAnswerRecord) = withContext(io + NonCancellable) {
        val db = database()
        val dao = db.learning()
        val today = LocalDate.now(clock)
        db.withTransaction {
            val sub = dao.subquestion(record.subquestionId) ?: return@withTransaction
            val card = dao.card(record.cardId)
            db.watchingGoals(today) { watch ->
                if (card != null && sub.plan.isSure != record.previousPlan.isSure) {
                    dao.wishIdsForCardsSubject(card.subjectId).forEach { watch.learningCards(it) }
                }
                dao.updateSubquestion(sub.withPlan(record.previousPlan))
                dao.deleteReview(record.reviewId)
            }
        }
    }

    // --- Generators (#208) ---

    /**
     * Activates generator rule [ruleId] inside [subjectId] as a single FSRS-scheduled **Teilfrage** (0 bytes of stored
     * task instances). Idempotent: re-activates if previously deactivated, preserving existing FSRS state and protocol.
     * Returns the **Teilfrage** id, or `null` if [ruleId] is unknown.
     */
    suspend fun activateGenerator(subjectId: Long, ruleId: String): Long? = withContext(io) {
        val rule = GeneratorRegistry.byId(ruleId) ?: return@withContext null
        val db = database()
        val dao = db.learning()
        val now = clock.instant()
        val key = "generator:${rule.id}"
        db.withTransaction {
            val existingCard = dao.cardsOf(subjectId).firstOrNull {
                it.kind == LearningCard.KIND_GENERATOR && it.learnKey == key
            }
            val cardId = if (existingCard != null) {
                if (existingCard.archived || existingCard.source != rule.source || existingCard.edition != rule.edition) {
                    dao.updateCard(
                        existingCard.copy(
                            text = rule.title,
                            note = rule.subtitle,
                            source = rule.source,
                            edition = rule.edition,
                            searchText = "${rule.title} ${rule.subtitle}",
                            archived = false,
                        ),
                    )
                }
                existingCard.id
            } else {
                dao.insertCard(
                    LearningCard(
                        subjectId = subjectId,
                        topicId = null,
                        kind = LearningCard.KIND_GENERATOR,
                        text = rule.title,
                        note = rule.subtitle,
                        source = rule.source,
                        edition = rule.edition,
                        searchText = "${rule.title} ${rule.subtitle}",
                        createdAt = now,
                        learnKey = key,
                        archived = false,
                    ),
                )
            }
            val existingSub = dao.subquestionsOfCard(cardId).firstOrNull { it.subquestionKey == rule.id }
            if (existingSub != null) {
                if (!existingSub.active) {
                    dao.updateSubquestion(existingSub.copy(active = true))
                }
                existingSub.id
            } else {
                dao.insertSubquestion(
                    LearningSubquestion(
                        cardId = cardId,
                        subquestionKey = rule.id,
                        demand = rule.demand,
                        active = true,
                    ),
                )
            }
        }
    }

    /**
     * Deactivates generator rule [ruleId] inside [subjectId] by archiving its card, preserving FSRS state and
     * historical `lern_protokoll` rows.
     */
    suspend fun deactivateGenerator(subjectId: Long, ruleId: String) = withContext(io) {
        val db = database()
        val dao = db.learning()
        val key = "generator:$ruleId"
        val existingCard = dao.cardsOf(subjectId).firstOrNull {
            it.kind == LearningCard.KIND_GENERATOR && it.learnKey == key
        } ?: return@withContext
        if (!existingCard.archived) {
            dao.updateCard(existingCard.copy(archived = true))
        }
    }

    /**
     * Observes active generator **Teilfragen** in [subjectId], keyed by [GeneratorRule.id].
     */
    fun observeGeneratorStatus(subjectId: Long): Flow<Map<String, LearningSubquestion>> {
        val dao = database().learning()
        return combine(
            dao.observeCards(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
        ) { cards, subquestions ->
            val activeGenCardIds = cards
                .filter { !it.archived && it.kind == LearningCard.KIND_GENERATOR }
                .mapTo(mutableSetOf()) { it.id }
            subquestions
                .filter { it.active && it.cardId in activeGenCardIds }
                .associateBy { it.subquestionKey }
        }.flowOn(io)
    }

    /** Archives or unarchives a single card, keeping its FSRS state and historical review logs intact. */
    suspend fun setCardArchived(id: Long, archived: Boolean) = withContext(io) {
        val dao = database().learning()
        val existing = dao.card(id) ?: return@withContext
        if (existing.archived != archived) {
            dao.updateCard(existing.copy(archived = archived))
        }
    }

    /** Activates or deactivates all non-generator cards in [subjectId], preserving FSRS state and logs. */
    suspend fun setSubjectCardsArchived(subjectId: Long, archived: Boolean) = withContext(io) {
        changingWorkloads {
            database().learning().setSubjectCardsArchived(subjectId, archived)
        }
    }

    /** Activates or deactivates all non-generator cards in [topicId], preserving FSRS state and logs. */
    suspend fun setTopicCardsArchived(topicId: Long, archived: Boolean) = withContext(io) {
        changingWorkloads {
            database().learning().setTopicCardsArchived(topicId, archived)
        }
    }

    // --- Lerndatei-Abgleich (#200) ---

    /** Reads and strictly validates a JSON **Lerndatei** from [address] (up to 5 MB, recognized by content). */
    suspend fun readLearningFile(address: String): LearningFile = withContext(io) {
        val picked = documents?.read(address, LearningFiles.MAX_BYTES + 1) ?: return@withContext LearningFile.NotLearningFile
        LearningFiles.read(picked.bytes)
    }

    /**
     * Computes a non-destructive preview of reconciling [read] against [subjectId]:
     * matches cards by stable `learn_key`, computes field diffs (`alt → neu`), lists dropped/added Teilfragen,
     * pre-selects „Neu einplanen“ where requested, and lists cards missing from the file without deleting them.
     */
    suspend fun evaluateSync(subjectId: Long, read: LearningFile.Read): LearningSyncPlan = withContext(io) {
        val dao = database().learning()
        computeSyncPlan(dao, subjectId, read)
    }

    /**
     * Applies a validated **Lerndatei** [read] to [subjectId] in a single transaction:
     * creates missing topics and Schlagwörter, inserts new cards (optionally inactive when [importAddedInactive]
     * is set so large decks can be activated topic by topic), updates changed cards while preserving FSRS-6
     * scheduling by default (or resetting it for cards in [rescheduleCardIds]), deactivates dropped Teilfragen
     * while preserving historical `lern_protokoll`, and applies explicit [missingCardActions] (defaulting to
     * [MissingCardAction.Keep] so no card is ever silently deleted).
     */
    suspend fun applySync(
        subjectId: Long,
        read: LearningFile.Read,
        rescheduleCardIds: Set<Long> = emptySet(),
        missingCardActions: Map<Long, MissingCardAction> = emptyMap(),
        importAddedInactive: Boolean = false,
    ): LearningSyncApplied = withContext(io) {
        val db = database()
        val dao = db.learning()
        db.withTransaction {
            val plan = computeSyncPlan(dao, subjectId, read)
            val now = clock.instant()

            val topicsByKey = dao.topicsOf(subjectId)
                .associateBy { InputText.comparable(it.name) }
                .toMutableMap()
            val keywordsByKey = dao.allKeywords()
                .associateBy { InputText.comparable(it.name) }
                .toMutableMap()

            suspend fun ensureTopic(name: String?): Long? {
                if (name == null) return null
                val key = InputText.comparable(name)
                topicsByKey[key]?.let { return it.id }
                val id = dao.insertTopic(LearningTopic(subjectId = subjectId, name = name, createdAt = now))
                topicsByKey[key] = LearningTopic(id = id, subjectId = subjectId, name = name, createdAt = now)
                return id
            }

            suspend fun ensureKeywords(names: List<String>): List<Long> = names.map { name ->
                val key = InputText.comparable(name)
                keywordsByKey[key]?.id ?: run {
                    val id = dao.insertKeyword(LearningKeyword(name = name, createdAt = now))
                    keywordsByKey[key] = LearningKeyword(id = id, name = name, createdAt = now)
                    id
                }
            }

            var created = 0
            for (incoming in plan.added) {
                val topicId = ensureTopic(incoming.topic)
                val keywordIds = ensureKeywords(incoming.keywords)
                val incomingKeys = syncSubquestionKeys(incoming.kind, incoming.text)
                val cardId = dao.insertCard(
                    LearningCard(
                        subjectId = subjectId,
                        topicId = topicId,
                        kind = incoming.kind,
                        text = incoming.text,
                        note = incoming.note,
                        source = incoming.source,
                        edition = incoming.edition,
                        searchText = syncSearchText(incoming),
                        createdAt = now,
                        learnKey = incoming.id,
                        archived = importAddedInactive,
                    ),
                )
                for (key in incomingKeys) {
                    val demand = incoming.subquestionDemands[key] ?: incoming.demand
                    dao.insertSubquestion(
                        LearningSubquestion(
                            cardId = cardId,
                            subquestionKey = key,
                            demand = demand,
                            active = true,
                        ),
                    )
                }
                keywordIds.forEach { kwId -> dao.insertCardKeyword(LearningCardKeyword(cardId, kwId)) }
                created++
            }

            var changed = 0
            var rescheduled = 0
            for (change in plan.changed) {
                val incoming = change.incoming
                val topicId = ensureTopic(incoming.topic)
                val keywordIds = ensureKeywords(incoming.keywords)
                val incomingKeysList = syncSubquestionKeys(incoming.kind, incoming.text)
                dao.updateCard(
                    change.card.copy(
                        topicId = topicId,
                        kind = incoming.kind,
                        text = incoming.text,
                        note = incoming.note,
                        source = incoming.source,
                        edition = incoming.edition,
                        searchText = syncSearchText(incoming),
                        learnKey = incoming.id,
                        archived = false,
                    ),
                )

                val existingSubs = dao.subquestionsOfCard(change.card.id).associateBy { it.subquestionKey }
                val incomingKeys = incomingKeysList.toSet()
                val shouldReschedule = change.card.id in rescheduleCardIds

                for (key in incomingKeysList) {
                    val demand = incoming.subquestionDemands[key] ?: incoming.demand
                    val prev = existingSubs[key]
                    if (prev == null) {
                        dao.insertSubquestion(
                            LearningSubquestion(
                                cardId = change.card.id,
                                subquestionKey = key,
                                demand = demand,
                                active = true,
                            ),
                        )
                    } else {
                        val updated = if (shouldReschedule) {
                            prev.withPlan(SubquestionPlan()).copy(active = true, demand = demand)
                        } else {
                            prev.copy(active = true, demand = demand)
                        }
                        if (updated != prev) dao.updateSubquestion(updated)
                    }
                }
                for ((key, prev) in existingSubs) {
                    if (key !in incomingKeys && prev.active) {
                        // Always deactivate rather than delete so historical lern_protokoll stays intact.
                        dao.updateSubquestion(prev.copy(active = false))
                    }
                }

                dao.clearCardKeywords(change.card.id)
                keywordIds.forEach { kwId -> dao.insertCardKeyword(LearningCardKeyword(change.card.id, kwId)) }
                changed++
                if (shouldReschedule) rescheduled++
            }

            var archived = 0
            var deleted = 0
            for (missing in plan.missingInFile) {
                when (missingCardActions[missing.id] ?: MissingCardAction.Keep) {
                    MissingCardAction.Keep -> Unit
                    MissingCardAction.Archive -> {
                        dao.updateCard(missing.copy(archived = true))
                        archived++
                    }
                    MissingCardAction.Delete -> {
                        dao.deleteCard(missing.id)
                        deleted++
                    }
                }
            }

            LearningSyncApplied(
                created = created,
                changed = changed,
                rescheduled = rescheduled,
                archived = archived,
                deleted = deleted,
            )
        }
    }

    private suspend fun computeSyncPlan(
        dao: LearningDao,
        subjectId: Long,
        read: LearningFile.Read,
    ): LearningSyncPlan {
        val existingCards = dao.cardsOf(subjectId)
        val existingTopics = dao.topicsOf(subjectId)
        val existingKeywords = dao.allKeywords()

        val cardsByKey = existingCards
            .filter { it.learnKey != null }
            .associateBy { InputText.comparable(it.learnKey!!) }
        val topicNameById = existingTopics.associate { it.id to it.name }
        val existingTopicKeys = existingTopics.mapTo(mutableSetOf()) { InputText.comparable(it.name) }
        val keywordNameById = existingKeywords.associate { it.id to it.name }
        val existingKeywordKeys = existingKeywords.mapTo(mutableSetOf()) { InputText.comparable(it.name) }

        val added = mutableListOf<LearningFileCard>()
        val changed = mutableListOf<LearningCardChange>()
        var unchanged = 0

        val newTopicsByKey = linkedMapOf<String, String>()
        val newKeywordsByKey = linkedMapOf<String, String>()

        for (incoming in read.cards) {
            incoming.topic?.let { topicName ->
                val tKey = InputText.comparable(topicName)
                if (tKey !in existingTopicKeys) newTopicsByKey.putIfAbsent(tKey, topicName)
            }
            for (kwName in incoming.keywords) {
                val kwKey = InputText.comparable(kwName)
                if (kwKey !in existingKeywordKeys) newKeywordsByKey.putIfAbsent(kwKey, kwName)
            }

            val existing = cardsByKey[InputText.comparable(incoming.id)]
            if (existing == null) {
                added += incoming
                continue
            }

            val fields = mutableListOf<LearningFieldChange>()
            if (existing.kind != incoming.kind || existing.text != incoming.text) {
                fields += LearningFieldChange(
                    LearningField.Text,
                    syncDiffText(existing.kind, existing.text),
                    syncDiffText(incoming.kind, incoming.text),
                )
            }
            if (existing.note != incoming.note) {
                fields += LearningFieldChange(LearningField.Note, existing.note, incoming.note)
            }
            if (existing.source != incoming.source) {
                fields += LearningFieldChange(LearningField.Source, existing.source, incoming.source)
            }
            if (existing.edition != incoming.edition) {
                fields += LearningFieldChange(LearningField.Edition, existing.edition, incoming.edition)
            }

            val oldTopicName = existing.topicId?.let(topicNameById::get).orEmpty()
            val newTopicName = incoming.topic.orEmpty()
            if (InputText.comparable(oldTopicName) != InputText.comparable(newTopicName)) {
                fields += LearningFieldChange(LearningField.Topic, oldTopicName, newTopicName)
            }

            val oldKwNames = dao.cardKeywordIds(existing.id)
                .mapNotNull(keywordNameById::get)
                .sortedWith(InputText.byName)
            val newKwNames = incoming.keywords.sortedWith(InputText.byName)
            if (oldKwNames.map(InputText::comparable).toSet() != newKwNames.map(InputText::comparable).toSet()) {
                fields += LearningFieldChange(
                    LearningField.Keywords,
                    oldKwNames.joinToString(", "),
                    newKwNames.joinToString(", "),
                )
            }

            val existingSubs = dao.subquestionsOfCard(existing.id)
            val existingActiveByKey = existingSubs.filter { it.active }.associateBy { it.subquestionKey }
            val incomingKeys = syncSubquestionKeys(incoming.kind, incoming.text)
            val incomingKeySet = incomingKeys.toSet()

            val dropped = existingActiveByKey.keys.filter { it !in incomingKeySet }
            val addedSubs = incomingKeys.filter { it !in existingActiveByKey }
            val demandChanged = incomingKeys.any { key ->
                val targetDemand = incoming.subquestionDemands[key] ?: incoming.demand
                val prev = existingActiveByKey[key]
                prev != null && prev.demand != targetDemand
            }

            if (fields.isEmpty() && dropped.isEmpty() && addedSubs.isEmpty() && !demandChanged && !existing.archived && existing.learnKey == incoming.id) {
                unchanged++
            } else {
                changed += LearningCardChange(
                    card = existing,
                    incoming = incoming,
                    fields = fields,
                    droppedSubquestions = dropped,
                    addedSubquestions = addedSubs,
                    defaultReschedule = incoming.reschedule,
                )
            }
        }

        val fileKeys = read.cards.mapTo(mutableSetOf()) { InputText.comparable(it.id) }
        val duplicateKeys = read.duplicate.mapTo(mutableSetOf()) { InputText.comparable(it.id) }
        val missingInFile = existingCards.filter { card ->
            !card.archived &&
                card.kind != LearningCard.KIND_GENERATOR &&
                card.learnKey != null &&
                InputText.comparable(card.learnKey) !in fileKeys &&
                InputText.comparable(card.learnKey) !in duplicateKeys
        }

        return LearningSyncPlan(
            added = added,
            changed = changed,
            unchanged = unchanged,
            missingInFile = missingInFile,
            newTopics = newTopicsByKey.values.sortedWith(InputText.byName),
            newKeywords = newKeywordsByKey.values.sortedWith(InputText.byName),
        )
    }

    private fun syncSubquestionKeys(kind: String, text: String): List<String> = when (kind) {
        LearningCard.KIND_SEQUENCE -> listOf(LearningCard.SEQUENCE_KEY)
        else -> ClozeText.parse(text).groups.map { it.key }
    }

    private fun syncSearchText(incoming: LearningFileCard): String = when (incoming.kind) {
        LearningCard.KIND_SEQUENCE -> SequenceCard.parse(incoming.text)?.let { seq ->
            sequenceSearchText(seq, incoming.note, incoming.source, incoming.edition)
        }.orEmpty()
        else -> ClozeText.parse(incoming.text).plainText
    }

    private fun syncDiffText(kind: String, text: String): String = when (kind) {
        LearningCard.KIND_SEQUENCE -> SequenceCard.parse(text)?.plainText ?: text
        else -> text
    }

    private fun sequenceSearchText(seq: SequenceCard, note: String, source: String, edition: String): String =
        listOf(seq.plainText, note, source, edition)
            .filter { it.isNotBlank() }
            .joinToString(" ")

    companion object {
        private val DUE_ORDER: Comparator<Subquestion<Long>> =
            compareBy<Subquestion<Long>> { it.plan.due ?: LocalDate.MIN }.thenBy { it.key }

        private val NEW_ORDER: Comparator<Subquestion<Long>> =
            compareBy<Subquestion<Long>> { it.cardId }.thenBy { it.key }
    }
}
