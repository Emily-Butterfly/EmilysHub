package de.emilyshub.learning

import de.emilyshub.data.InputText
import de.emilyshub.learningcore.AskedToday
import de.emilyshub.learningcore.BacklogItem
import de.emilyshub.learningcore.BacklogShares
import de.emilyshub.learningcore.Subquestion
import de.emilyshub.learningcore.SubquestionWorkload
import java.time.LocalDate
import java.time.ZoneId

/**
 * Daily backlog limits ("Grenzen nach einer Pause") for **Lernen** (#199; ADR 0005):
 * per-subject cap ([PER_SUBJECT], 20–500 in steps of 10) and overall Lernen cap across all active subjects
 * ([OVERALL], 20–1 000 in steps of 10), both defaulting to no limit (`null`).
 * Strictly independent of Sprachen (`DailyLimits` / `card_settings`), so a medical backlog never crowds out languages.
 */
object LearningDailyLimits {
    val PER_SUBJECT = 20..500
    val OVERALL = 20..1_000
    const val STEP = 10

    val PER_SUBJECT_CHOICES: List<Int> = (PER_SUBJECT.first..PER_SUBJECT.last step STEP).toList()
    val OVERALL_CHOICES: List<Int> = (OVERALL.first..OVERALL.last step STEP).toList()

    fun isValidPerSubject(limit: Int?): Boolean = limit == null || (limit in PER_SUBJECT && limit % STEP == 0)

    fun isValidOverall(limit: Int?): Boolean = limit == null || (limit in OVERALL && limit % STEP == 0)

    fun backlog(items: List<Subquestion<Long>>, asked: AskedToday<Long>, today: LocalDate): Int =
        BacklogShares.backlog(items, asked, today)

    fun shares(limit: Int, backlogs: List<BacklogItem>): Map<Long, Int> =
        BacklogShares.shares(limit, backlogs, InputText.byName)

    fun limitOf(own: Int?, share: Int?): Int? = BacklogShares.limitOf(own, share)

    /** Planned workload and effective daily limit for a single active subject on a day. */
    data class PlannedSubject(
        val workload: SubquestionWorkload<Long>,
        val effectiveLimit: Int?,
    )

    /**
     * Computes each active subject's workload on [today] under its own [Subject.dailyLimit] and its proportional
     * backlog share of [overall] (in [zone]), respecting [restDay] (Schontag: 0 new Teilfragen).
     */
    fun workloads(
        subjects: List<Subject>,
        cards: List<LearningCard>,
        subquestions: List<LearningSubquestion>,
        reviews: List<LearningReview>,
        overall: Int?,
        today: LocalDate,
        zone: ZoneId,
        restDay: Boolean = false,
        dueOrder: Comparator<Subquestion<Long>>,
        newOrder: Comparator<Subquestion<Long>>,
    ): Map<Long, PlannedSubject> = workloadsByCardRef(
        subjects = subjects,
        cardRefs = cards.map { LearningCardSubjectRef(id = it.id, subjectId = it.subjectId, archived = it.archived) },
        subquestions = subquestions,
        reviews = reviews,
        overall = overall,
        today = today,
        zone = zone,
        restDay = restDay,
        dueOrder = dueOrder,
        newOrder = newOrder,
    )

    /**
     * Computes each active subject's workload on [today] from lightweight [cardRefs] (without loading full card texts).
     */
    fun workloadsByCardRef(
        subjects: List<Subject>,
        cardRefs: List<LearningCardSubjectRef>,
        subquestions: List<LearningSubquestion>,
        reviews: List<LearningReview>,
        overall: Int?,
        today: LocalDate,
        zone: ZoneId,
        restDay: Boolean = false,
        dueOrder: Comparator<Subquestion<Long>>,
        newOrder: Comparator<Subquestion<Long>>,
    ): Map<Long, PlannedSubject> {
        val activeSubjects = subjects.filterNot { it.archived }
        val activeCardIds = cardRefs.filterNot { it.archived }.mapTo(mutableSetOf()) { it.id }
        val subjectOfCard = cardRefs.associate { it.id to it.subjectId }
        val itemsBySubject = subquestions
            .filter { it.active && it.cardId in activeCardIds }
            .groupBy { subjectOfCard[it.cardId] }
            .mapValues { (_, list) -> list.map { it.toCore() } }
        val reviewsBySubject = reviews.groupBy { subjectOfCard[it.cardId] }
        val askedBySubject = activeSubjects.associate { subject ->
            subject.id to AskedToday.of(
                reviewsBySubject[subject.id].orEmpty().map { it.toCore() },
                today,
                zone,
            )
        }
        val shares = overall?.let { limit ->
            shares(
                limit,
                activeSubjects.map { subject ->
                    BacklogItem(
                        id = subject.id,
                        name = subject.name,
                        backlog = backlog(itemsBySubject[subject.id].orEmpty(), askedBySubject.getValue(subject.id), today),
                    )
                },
            )
        }.orEmpty()

        return activeSubjects.associate { subject ->
            val effectiveLimit = limitOf(subject.dailyLimit, shares[subject.id])
            val workload = SubquestionWorkload.of(
                items = itemsBySubject[subject.id].orEmpty(),
                newPerDay = subject.newPerDay,
                today = today,
                limit = effectiveLimit,
                asked = askedBySubject.getValue(subject.id),
                restDay = restDay,
                dueOrder = dueOrder,
                newOrder = newOrder,
            )
            subject.id to PlannedSubject(workload, effectiveLimit)
        }
    }
}
