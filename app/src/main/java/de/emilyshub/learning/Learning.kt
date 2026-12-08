package de.emilyshub.learning

import androidx.room.withTransaction
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.learningcore.AskedToday
import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.MissedSubquestions
import de.emilyshub.learningcore.Rating
import de.emilyshub.learningcore.RoundBalance
import de.emilyshub.learningcore.Stuck
import de.emilyshub.learningcore.Subquestion
import de.emilyshub.learningcore.SubquestionPlan
import de.emilyshub.learningcore.SubquestionWorkload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.Serializable
import java.time.Clock
import java.time.LocalDate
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

/** Draft values for creating or editing a [LearningCard]. */
data class LearningCardDraft(
    val subjectId: Long,
    val topicId: Long? = null,
    val text: String,
    val note: String = "",
    val source: String = "",
    val edition: String = "",
)

/** Result of saving a [LearningCard]. */
sealed interface CardSaveResult {
    data class Saved(val id: Long) : CardSaveResult
    data object NoCloze : CardSaveResult
    data object TextTooLong : CardSaveResult
    data object NoteTooLong : CardSaveResult
    data object SourceTooLong : CardSaveResult
    data object EditionTooLong : CardSaveResult
}

/** Summary of a [LearningTopic] with its card and Teilfrage counts. */
data class TopicSummary(
    val topic: LearningTopic,
    val cardCount: Int,
    val subquestionCount: Int,
    val sureCount: Int,
)

/** Summary of a [LearningCard] with its topic name, active Teilfragen, and "hakt" state. */
data class CardSummary(
    val card: LearningCard,
    val topicName: String?,
    val subquestions: List<LearningSubquestion>,
    val stuck: Boolean,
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

/** A single Teilfrage ready to be shown in a **Runde** (with its owning [card]). */
data class LearningPrompt(
    val card: LearningCard,
    val subquestion: LearningSubquestion,
) : Serializable {
    val key: Long get() = subquestion.id
    val demand: Demand get() = subquestion.demand
    val promptText: String get() = ClozeText.prompt(card.text, subquestion.subquestionKey)
    val revealedSegments: List<ClozeSegment> get() = ClozeText.revealed(card.text, subquestion.subquestionKey)
    val answers: List<String> get() = ClozeText.answersFor(card.text, subquestion.subquestionKey)
}

/** What a **Runde** in **Lernen** practises besides a subject's daily Tagespensum. */
sealed interface LearningSelection : Serializable {
    /** All active Teilfragen of a single topic (**Thema üben**), outside the Tagespensum. */
    data class Topic(val topicId: Long) : LearningSelection

    /** Teilfragen answered "Nochmal" today (**Nicht gewusste üben**). */
    data object Missed : LearningSelection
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
) {
    /** Number of due (previously reviewed) Teilfragen still open today. */
    val dueCount: Int get() = remaining.count { !it.subquestion.plan.isNew }

    /** Number of new Teilfragen still open today (0 on a Schontag). */
    val newCount: Int get() = remaining.count { it.subquestion.plan.isNew }

    /** Whether nothing of today's Tagespensum is left open. */
    val done: Boolean get() = remaining.isEmpty()
}

/** Live data observed by the Lernen practice screen for a [subject]. */
data class LearningRoundData(
    val subject: Subject?,
    val topicName: String?,
    val remaining: List<LearningPrompt>,
    val doneToday: List<LearningPrompt>,
    val balance: RoundBalance,
    val missedOpenCount: Int,
    val isRestDay: Boolean,
)

/** Snapshot returned by [Learning.answer] so 1-step undo ([Learning.undoAnswer]) can restore exact state. */
data class LearningAnswerRecord(
    val subquestionId: Long,
    val cardId: Long,
    val previousPlan: SubquestionPlan,
    val reviewId: Long,
) : Serializable

/**
 * Domain module for **Lernen** under Sonstiges (CONTEXT.md; ADR 0005; ADR 0006; #197):
 * manages subjects (**Fächer**), topics (**Themen**), Lückentext cards with individually scheduled **Teilfragen**,
 * FSRS-6 practice rounds (sharing [de.emilyshub.learningcore]), Schontag awareness, and 1-step undo.
 * Completely isolated from Dokumentation and Tracking.
 */
class Learning(
    private val database: () -> HubDatabase,
    private val clock: Clock,
    private val io: CoroutineContext = Dispatchers.IO,
) {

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

    /** Creates a new **Fach** with [name] and [newPerDay] new Teilfragen per day. */
    suspend fun createSubject(
        name: String,
        newPerDay: Int = Subject.DEFAULT_NEW_PER_DAY,
    ): SubjectSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext SubjectSaveResult.Blank
        if (clean.length > Subject.NAME_MAX) return@withContext SubjectSaveResult.TooLong
        val dao = database().learning()
        val key = InputText.searchable(clean)
        if (dao.allSubjects().any { InputText.searchable(it.name) == key }) {
            return@withContext SubjectSaveResult.Duplicate
        }
        val clamped = newPerDay.coerceIn(Subject.MIN_NEW_PER_DAY, Subject.MAX_NEW_PER_DAY)
        val id = dao.insertSubject(Subject(name = clean, newPerDay = clamped, createdAt = clock.instant()))
        SubjectSaveResult.Saved(id)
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
    suspend fun setSubjectNewPerDay(subjectId: Long, newPerDay: Int) = withContext(io) {
        val dao = database().learning()
        val existing = dao.subject(subjectId) ?: return@withContext
        dao.updateSubject(existing.copy(newPerDay = newPerDay.coerceIn(Subject.MIN_NEW_PER_DAY, Subject.MAX_NEW_PER_DAY)))
    }

    /** Archives or unarchives a **Fach**: archived subjects retain all data but are not practised. */
    suspend fun setSubjectArchived(id: Long, archived: Boolean) = withContext(io) {
        val dao = database().learning()
        val existing = dao.subject(id) ?: return@withContext
        dao.updateSubject(existing.copy(archived = archived))
    }

    /** Number of cards currently in [subjectId] (used to decide whether deletion requires explicit confirmation). */
    suspend fun cardCount(subjectId: Long): Int = withContext(io) {
        database().learning().cardCount(subjectId)
    }

    /** Deletes a **Fach** and all its topics, cards, Teilfragen, and review logs. */
    suspend fun deleteSubject(id: Long) = withContext(io) {
        database().learning().deleteSubject(id)
    }

    // --- Topics (Themen) ---

    /** Observes all topics of [subjectId] with card and "sicher" Teilfrage counts, open topics first. */
    fun observeTopics(subjectId: Long): Flow<List<TopicSummary>> {
        val dao = database().learning()
        return combine(
            dao.observeTopics(subjectId),
            dao.observeCards(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
        ) { topics, cards, subquestions ->
            val subsByCard = subquestions.filter { it.active }.groupBy { it.cardId }
            val cardsByTopic = cards.groupBy { it.topicId }
            topics
                .sortedWith(compareBy<LearningTopic> { it.done }.then(compareBy(InputText.byName) { it.name }))
                .map { topic ->
                    val topicCards = cardsByTopic[topic.id].orEmpty()
                    val topicSubs = topicCards.flatMap { subsByCard[it.id].orEmpty() }
                    TopicSummary(
                        topic = topic,
                        cardCount = topicCards.size,
                        subquestionCount = topicSubs.size,
                        sureCount = topicSubs.count { it.plan.isSure },
                    )
                }
        }.flowOn(io)
    }

    /** Creates a new **Thema** under [subjectId]. */
    suspend fun createTopic(subjectId: Long, name: String): TopicSaveResult = withContext(io) {
        val clean = InputText.singleLine(name)
        if (!InputText.isVisible(clean)) return@withContext TopicSaveResult.Blank
        if (clean.length > LearningTopic.NAME_MAX) return@withContext TopicSaveResult.TooLong
        val dao = database().learning()
        val key = InputText.searchable(clean)
        if (dao.topicsOf(subjectId).any { InputText.searchable(it.name) == key }) {
            return@withContext TopicSaveResult.Duplicate
        }
        val id = dao.insertTopic(LearningTopic(subjectId = subjectId, name = clean, createdAt = clock.instant()))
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

    /** Deletes a **Thema**; its cards stay intact with `topicId = null` (`ON DELETE SET NULL`). */
    suspend fun deleteTopic(id: Long) = withContext(io) {
        database().learning().deleteTopic(id)
    }

    // --- Cards (Lückentext-Karten) ---

    /** Observes all cards of [subjectId] with their topic name, Teilfragen, and "hakt" state. */
    fun observeCards(subjectId: Long): Flow<List<CardSummary>> {
        val dao = database().learning()
        return combine(
            dao.observeCards(subjectId),
            dao.observeTopics(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
            dao.observeReviewsOfSubject(subjectId),
        ) { cards, topics, subquestions, reviews ->
            val topicNames = topics.associate { it.id to it.name }
            val subsByCard = subquestions.groupBy { it.cardId }
            val stuckCards = Stuck.stuckCards(reviews.map { it.toCore() })
            cards.map { card ->
                CardSummary(
                    card = card,
                    topicName = card.topicId?.let(topicNames::get),
                    subquestions = subsByCard[card.id].orEmpty(),
                    stuck = card.id in stuckCards,
                )
            }
        }.flowOn(io)
    }

    /** Loads a single card by [id] for editing. */
    suspend fun card(id: Long): LearningCard? = withContext(io) {
        database().learning().card(id)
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
     * Creates (`cardId == null`) or updates (`cardId != null`) a Lückentext card and reconciles its **Teilfragen**
     * (`lern_teilfragen`): unchanged cloze keys preserve their FSRS-6 scheduling, new keys are added, and removed
     * keys are deactivated (if already reviewed) or removed (if never reviewed).
     */
    suspend fun saveCard(cardId: Long?, draft: LearningCardDraft): CardSaveResult = withContext(io) {
        val rawText = draft.text.trim()
        val rawNote = draft.note.trim()
        val rawSource = InputText.singleLine(draft.source)
        val rawEdition = InputText.singleLine(draft.edition)

        if (rawText.length > LearningCard.TEXT_MAX) return@withContext CardSaveResult.TextTooLong
        if (rawNote.length > LearningCard.NOTE_MAX) return@withContext CardSaveResult.NoteTooLong
        if (rawSource.length > LearningCard.SOURCE_MAX) return@withContext CardSaveResult.SourceTooLong
        if (rawEdition.length > LearningCard.EDITION_MAX) return@withContext CardSaveResult.EditionTooLong

        val parsed = ClozeText.parse(rawText)
        if (parsed.groups.isEmpty()) return@withContext CardSaveResult.NoCloze

        val searchText = ClozeText.searchText(rawText, rawNote, rawSource, rawEdition)
        val db = database()
        val dao = db.learning()

        val savedId = db.withTransaction {
            val id: Long = if (cardId == null) {
                dao.insertCard(
                    LearningCard(
                        subjectId = draft.subjectId,
                        topicId = draft.topicId,
                        kind = LearningCard.KIND_CLOZE,
                        text = rawText,
                        note = rawNote,
                        source = rawSource,
                        edition = rawEdition,
                        searchText = searchText,
                        createdAt = clock.instant(),
                    ),
                )
            } else {
                val existing = dao.card(cardId) ?: return@withTransaction null
                dao.updateCard(
                    existing.copy(
                        topicId = draft.topicId,
                        text = rawText,
                        note = rawNote,
                        source = rawSource,
                        edition = rawEdition,
                        searchText = searchText,
                    ),
                )
                cardId
            }

            val existingSubs = dao.subquestionsOfCard(id).associateBy { it.subquestionKey }
            val newKeys = parsed.groups.map { it.key }.toSet()

            for (group in parsed.groups) {
                val prev = existingSubs[group.key]
                if (prev == null) {
                    dao.insertSubquestion(
                        LearningSubquestion(
                            cardId = id,
                            subquestionKey = group.key,
                            demand = Demand.Medium,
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
            id
        } ?: return@withContext CardSaveResult.NoCloze

        CardSaveResult.Saved(savedId)
    }

    /** Deletes a card and cascades to its Teilfragen and review logs. */
    suspend fun deleteCard(id: Long) = withContext(io) {
        database().learning().deleteCard(id)
    }

    // --- Workloads & Practice (Runde) ---

    /**
     * Observes today's workloads for all **active** (non-archived) subjects, showing due and new Teilfragen separately
     * and respecting Schontag (0 new Teilfragen while due ones remain).
     */
    fun observeHomeWorkloads(today: LocalDate): Flow<List<SubjectWorkload>> {
        val db = database()
        val dao = db.learning()
        val startOfDay = today.atStartOfDay(clock.zone).toInstant()
        return combine(
            dao.observeSubjects(),
            dao.observeAllCards(),
            dao.observeAllSubquestions(),
            dao.observeReviewsSince(startOfDay),
            db.routines().observeIsRestDay(today),
        ) { subjects, cards, subquestions, reviews, isRestDay ->
            val cardsById = cards.associateBy { it.id }
            val cardsBySubject = cards.groupBy { it.subjectId }
            val activeSubsBySubject = subquestions
                .filter { it.active }
                .groupBy { sub -> cardsById[sub.cardId]?.subjectId }
            val reviewsBySubject = reviews.groupBy { rev -> cardsById[rev.cardId]?.subjectId }

            subjects
                .filter { !it.archived }
                .sortedWith(compareBy(InputText.byName) { it.name })
                .map { subject ->
                    val subjectCards = cardsBySubject[subject.id].orEmpty()
                    val subjectSubs = activeSubsBySubject[subject.id].orEmpty()
                    val subjectReviews = reviewsBySubject[subject.id].orEmpty().map { it.toCore() }
                    val coreItems = subjectSubs.map { it.toCore() }
                    val asked = AskedToday.of(subjectReviews, today, clock.zone)
                    val workload = SubquestionWorkload.of(
                        items = coreItems,
                        newPerDay = subject.newPerDay,
                        today = today,
                        asked = asked,
                        restDay = isRestDay,
                        dueOrder = DUE_ORDER,
                        newOrder = NEW_ORDER,
                    )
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
                    )
                }
        }.flowOn(io)
    }

    /**
     * Observes the live round data for [subjectId] with optional [selection] (null = daily Tagespensum,
     * [LearningSelection.Topic] = Thema üben, [LearningSelection.Missed] = Nicht gewusste üben).
     */
    fun observeRound(
        subjectId: Long,
        selection: LearningSelection?,
        today: LocalDate,
        askedInRound: Collection<Long> = emptyList(),
    ): Flow<LearningRoundData> {
        val db = database()
        val dao = db.learning()
        val startOfDay = today.atStartOfDay(clock.zone).toInstant()
        return combine(
            dao.observeSubject(subjectId),
            dao.observeTopics(subjectId),
            dao.observeCards(subjectId),
            dao.observeSubquestionsOfSubject(subjectId),
            dao.observeReviewsSince(startOfDay),
            db.routines().observeIsRestDay(today),
        ) { values ->
            val subject = values[0] as Subject?
            @Suppress("UNCHECKED_CAST")
            val topics = values[1] as List<LearningTopic>
            @Suppress("UNCHECKED_CAST")
            val cards = values[2] as List<LearningCard>
            @Suppress("UNCHECKED_CAST")
            val subquestions = values[3] as List<LearningSubquestion>
            @Suppress("UNCHECKED_CAST")
            val allReviews = values[4] as List<LearningReview>
            val isRestDay = values[5] as Boolean

            val cardsById = cards.associateBy { it.id }
            val subjectReviews = allReviews.filter { it.cardId in cardsById }.map { it.toCore() }
            val activeSubs = subquestions.filter { it.active && it.cardId in cardsById }
            val subById = activeSubs.associateBy { it.id }

            val topicName = (selection as? LearningSelection.Topic)?.let { sel ->
                topics.firstOrNull { it.id == sel.topicId }?.name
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
                LearningSelection.Missed -> SubquestionWorkload.ofMissed(missedAll, askedInRound)
            }

            fun toPrompts(list: List<Subquestion<Long>>): List<LearningPrompt> = list.mapNotNull { item ->
                val sub = subById[item.key] ?: return@mapNotNull null
                val card = cardsById[sub.cardId] ?: return@mapNotNull null
                LearningPrompt(card, sub)
            }

            val balanceKeys = if (askedInRound.isNotEmpty()) {
                askedInRound
            } else {
                workload.doneToday.map { it.key }
            }
            LearningRoundData(
                subject = subject,
                topicName = topicName,
                remaining = toPrompts(workload.remaining),
                doneToday = toPrompts(workload.doneToday),
                balance = RoundBalance.of(balanceKeys, subjectReviews, today, clock.zone),
                missedOpenCount = missedAll.open.size,
                isRestDay = isRestDay,
            )
        }.flowOn(io)
    }

    /**
     * Records an answer [rating] for [subquestionId] using FSRS-6 and appends a row to `lern_protokoll`.
     * Returns a [LearningAnswerRecord] for 1-step undo.
     */
    suspend fun answer(
        subquestionId: Long,
        rating: Rating,
        inWorkload: Boolean = true,
    ): LearningAnswerRecord? = withContext(io) {
        val db = database()
        val dao = db.learning()
        val now = clock.instant()
        val today = now.atZone(clock.zone).toLocalDate()
        db.withTransaction {
            val sub = dao.subquestion(subquestionId) ?: return@withTransaction null
            val previousPlan = sub.plan
            val wasDue = previousPlan.dueOn(today)
            val nextPlan = previousPlan.answered(rating, today, countsAsNew = inWorkload)
            dao.updateSubquestion(sub.withPlan(nextPlan))
            val reviewId = dao.insertReview(
                LearningReview(
                    subquestionId = sub.id,
                    cardId = sub.cardId,
                    at = now,
                    grade = rating.grade,
                    wasDue = wasDue,
                    inWorkload = inWorkload,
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

    /** Undoes the last persisted answer [record]: restores the previous FSRS-6 plan and removes the log row. */
    suspend fun undoAnswer(record: LearningAnswerRecord) = withContext(io) {
        val db = database()
        val dao = db.learning()
        db.withTransaction {
            val sub = dao.subquestion(record.subquestionId) ?: return@withTransaction
            dao.updateSubquestion(sub.withPlan(record.previousPlan))
            dao.deleteReview(record.reviewId)
        }
    }

    companion object {
        private val DUE_ORDER: Comparator<Subquestion<Long>> =
            compareBy<Subquestion<Long>> { it.plan.due ?: LocalDate.MIN }.thenBy { it.key }

        private val NEW_ORDER: Comparator<Subquestion<Long>> =
            compareBy<Subquestion<Long>> { it.cardId }.thenBy { it.key }
    }
}
