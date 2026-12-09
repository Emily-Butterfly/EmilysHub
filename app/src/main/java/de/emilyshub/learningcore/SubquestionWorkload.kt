package de.emilyshub.learningcore

import java.io.Serializable
import java.time.LocalDate
import java.time.ZoneId

/**
 * A single schedulable **Teilfrage** in the shared learning core (CONTEXT.md; ADR 0005; #196):
 * uniquely identified by [key], belonging to [cardId], with its FSRS-6 [plan], cognitive [demand] (**Anspruch**),
 * and optional [conflictKey].
 *
 * Sibling rule (Geschwister-Regel):
 * - At most one **new** Teilfrage of the same [cardId] enters a day's workload.
 * - Multiple **due** Teilfragen of the same [cardId] may appear on the same day unless they share a non-null
 *   [conflictKey] (meaning they would reveal each other's answer, such as front→back and back→front of a vocab card).
 */
data class Subquestion<K : Serializable>(
    val key: K,
    val cardId: Long,
    val plan: SubquestionPlan,
    val demand: Demand = Demand.Medium,
    val conflictKey: String? = null,
) : Serializable

/**
 * The Teilfragen answered on a day, as daily limits count them (SPEC.md §15; #156; #196):
 * [inWorkload] count against a daily limit (each once, regardless of "Nochmal");
 * [wasDue] were due when answered and still count towards the day's backlog.
 */
data class AskedToday<K>(val inWorkload: Set<K> = emptySet(), val wasDue: Set<K> = emptySet()) {
    companion object {
        /** Of [reviews], those given on [today] in [zone]. */
        fun <K> of(reviews: List<ReviewLogEntry<K>>, today: LocalDate, zone: ZoneId): AskedToday<K> {
            val todays = reviews.filter { it.at.atZone(zone).toLocalDate() == today }
            return AskedToday(
                inWorkload = todays.filter { it.inWorkload }.mapTo(mutableSetOf()) { it.key },
                wasDue = todays.filter { it.wasDue }.mapTo(mutableSetOf()) { it.key },
            )
        }
    }
}

/**
 * The Teilfragen of a day's Tagespensum or selection (CONTEXT.md; ADR 0005; #196):
 * [remaining] still open, [doneToday] already answered today, [firstTime] whether none was ever asked before today,
 * and [waiting] how many due Teilfragen wait beyond the daily limit.
 */
data class SubquestionWorkload<K : Serializable>(
    val remaining: List<Subquestion<K>>,
    val doneToday: List<Subquestion<K>>,
    val firstTime: Boolean = false,
    val waiting: Int = 0,
) {
    /** Whether nothing of it is open any more. */
    val done: Boolean get() = remaining.isEmpty()

    /** How many of [remaining] are new. */
    val newCount: Int get() = remaining.count { it.plan.isNew }

    /** How many of [remaining] are due (all that are not new). */
    val dueCount: Int get() = remaining.size - newCount

    /** Returns a view keeping only Teilfragen matching [demandFilter]. */
    fun filtered(demandFilter: DemandFilter): SubquestionWorkload<K> =
        if (demandFilter == DemandFilter.All) {
            this
        } else {
            copy(
                remaining = remaining.filter { demandFilter.matches(it.demand) },
                doneToday = doneToday.filter { demandFilter.matches(it.demand) },
            )
        }

    companion object {
        /**
         * Plans a day's Tagespensum on [today] from [items] with up to [newPerDay] new Teilfragen, optional daily
         * [limit], already [asked] keys, and [restDay] (Schontag: 0 new Teilfragen while due ones remain).
         * Applies the general Geschwister-Regel:
         * - At most one new Teilfrage per [Subquestion.cardId] per day.
         * - Multiple due Teilfragen of the same card may appear on the same day unless they share a non-null
         *   [Subquestion.conflictKey].
         */
        fun <K : Serializable> of(
            items: List<Subquestion<K>>,
            newPerDay: Int,
            today: LocalDate,
            limit: Int? = null,
            asked: AskedToday<K> = AskedToday(),
            restDay: Boolean = false,
            dueOrder: Comparator<Subquestion<K>>,
            newOrder: Comparator<Subquestion<K>>,
        ): SubquestionWorkload<K> {
            val askedToday = items.filter { it.plan.lastReview == today }
            val busyConflicts = askedToday.mapNotNull { item -> item.conflictKey?.let { item.cardId to it } }.toMutableSet()
            val newCardsToday = items.filter { it.plan.firstReview == today }.mapTo(mutableSetOf()) { it.cardId }

            val allDue = items.filter { it.plan.dueOn(today) }
                .sortedWith(dueOrder)
                .filter { item -> item.conflictKey == null || busyConflicts.add(item.cardId to item.conflictKey) }

            val keys = items.mapTo(mutableSetOf()) { it.key }
            val room = limit?.let { (it - asked.inWorkload.count { key -> key in keys }).coerceAtLeast(0) } ?: Int.MAX_VALUE
            val due = allDue.take(room)
            val waiting = allDue.size - due.size

            val effectiveNewPerDay = if (restDay) 0 else newPerDay
            val newToday = items.count { it.plan.firstReview == today }
            // While a backlog waits beyond the limit, no new ones.
            val newRoom = if (waiting > 0) 0 else minOf((effectiveNewPerDay - newToday).coerceAtLeast(0), room - due.size)
            val new = items.filter { it.plan.isNew }
                .sortedWith(newOrder)
                .filter { item ->
                    val conflict = item.conflictKey?.let { item.cardId to it }
                    if (conflict != null && conflict in busyConflicts) {
                        false
                    } else if (!newCardsToday.add(item.cardId)) {
                        false
                    } else {
                        if (conflict != null) busyConflicts.add(conflict)
                        true
                    }
                }
                .take(newRoom)

            val askedBefore = items.any { it.plan.lastReview?.isBefore(today) == true }
            return SubquestionWorkload(due + new, askedToday, firstTime = !askedBefore, waiting = waiting)
        }

        /**
         * Plans a "Nicht gewusste üben" workload from [missed] and keys already [askedInRound].
         */
        fun <K : Serializable> ofMissed(
            missed: MissedSubquestions<K>,
            askedInRound: Collection<K>,
        ): SubquestionWorkload<K> {
            val asked = askedInRound.toSet() + missed.items.map { it.key }.filter { it !in missed.open }
            return SubquestionWorkload(
                remaining = missed.items.filter { it.key !in asked },
                doneToday = missed.items.filter { it.key in asked },
            )
        }

        /**
         * Plans a topic/exam/tag selection workload on [today]: items already answered today or in [askedInRound] are
         * done; mutually revealing siblings (same non-null [Subquestion.conflictKey]) come at most once per day.
         */
        fun <K : Serializable> ofSelection(
            items: List<Subquestion<K>>,
            askedInRound: Collection<K>,
            today: LocalDate,
        ): SubquestionWorkload<K> {
            val asked = askedInRound.toSet() + items.filter { it.plan.lastReview == today }.map { it.key }
            val busyConflicts = items.filter { it.key in asked }
                .mapNotNull { item -> item.conflictKey?.let { item.cardId to it } }
                .toMutableSet()
            return SubquestionWorkload(
                remaining = items.filter { item ->
                    item.key !in asked && (item.conflictKey == null || busyConflicts.add(item.cardId to item.conflictKey))
                },
                doneToday = items.filter { it.key in asked },
            )
        }
    }
}

/**
 * Teilfragen answered "Nochmal" today (SPEC.md §15; #166; #196): [items] in the order first answered "Nochmal" today,
 * and [open], those whose latest answer today is still "Nochmal".
 */
data class MissedSubquestions<K : Serializable>(val items: List<Subquestion<K>>, val open: Set<K>) {
    companion object {
        /** Computes missed Teilfragen on [today] in [zone] from [items] and [reviews]. */
        fun <K : Serializable> of(
            items: List<Subquestion<K>>,
            reviews: List<ReviewLogEntry<K>>,
            today: LocalDate,
            zone: ZoneId,
        ): MissedSubquestions<K> {
            val todays = reviews.filter { it.at.atZone(zone).toLocalDate() == today }
                .sortedWith(compareBy(ReviewLogEntry<K>::at, ReviewLogEntry<K>::id))
            val again = todays.filter { it.grade == Rating.Again.grade }.map { it.key }.distinct()
            val last = todays.associateBy { it.key }
            val open = again.filter { last[it]?.grade == Rating.Again.grade }.toSet()
            val byKey = items.associateBy { it.key }
            val matched = again.mapNotNull(byKey::get)
            return MissedSubquestions(matched, open.filterTo(mutableSetOf()) { key -> matched.any { it.key == key } })
        }
    }
}

/**
 * How a round came out (SPEC.md §15; #147; #196): of the Teilfragen asked that day, how many were [known] at their
 * first answer of that day, and how many not ([again], "Nochmal").
 */
data class RoundBalance(val known: Int, val again: Int) {
    companion object {
        /** First answer grade of each key on [today] in [zone] from [reviews]. */
        fun <K> firstGradesOn(
            reviews: List<ReviewLogEntry<K>>,
            today: LocalDate,
            zone: ZoneId,
        ): Map<K, Int> = reviews.filter { it.at.atZone(zone).toLocalDate() == today }
            .sortedWith(compareBy(ReviewLogEntry<K>::at, ReviewLogEntry<K>::id))
            .groupBy { it.key }
            .mapValues { (_, answers) -> answers.first().grade }

        /** Computes the balance of [asked] from precomputed [firstGrades] on that day. */
        fun <K> ofFirstGrades(
            asked: Collection<K>,
            firstGrades: Map<K, Int>,
        ): RoundBalance {
            val grades = asked.toSet().mapNotNull(firstGrades::get)
            val again = grades.count { it == Rating.Again.grade }
            return RoundBalance(known = grades.size - again, again = again)
        }

        /** Computes the balance of [asked] by their first answer on [today] in [zone] from [reviews]. */
        fun <K> of(
            asked: Collection<K>,
            reviews: List<ReviewLogEntry<K>>,
            today: LocalDate,
            zone: ZoneId,
        ): RoundBalance = ofFirstGrades(asked, firstGradesOn(reviews, today, zone))
    }
}

/** A language's or subject's [backlog] on a day, by its [id] and [name], to share an overall daily limit out by (#156; #196). */
data class BacklogItem(val id: Long, val name: String, val backlog: Int)

/**
 * Shared backlog-proportional daily limit allocation ("Grenzen nach einer Pause"; #156; ADR 0005; #196).
 * Sprachen and Lernen keep separate pools and call this independently.
 */
object BacklogShares {
    /** The backlog of [items] on [today]: due items plus those answered today while due ([asked]). */
    fun <K : Serializable> backlog(items: List<Subquestion<K>>, asked: AskedToday<K>, today: LocalDate): Int {
        val keys = items.mapTo(mutableSetOf()) { it.key }
        return items.count { it.plan.dueOn(today) && it.key !in asked.wasDue } + asked.wasDue.count { it in keys }
    }

    /**
     * Shares [limit] proportionally across [backlogs] by largest remainder, breaking ties with [byName].
     */
    fun shares(
        limit: Int,
        backlogs: List<BacklogItem>,
        byName: Comparator<in String> = compareBy { it },
    ): Map<Long, Int> {
        val owing = backlogs.filter { it.backlog > 0 }
        val total = owing.sumOf { it.backlog.toLong() }
        if (total == 0L) return emptyMap()
        val exact = owing.map { it to limit.toLong() * it.backlog }
        val whole = exact.associate { (item, share) -> item.id to (share / total).toInt() }.toMutableMap()
        val left = limit - whole.values.sum()
        exact.sortedWith(
            compareByDescending<Pair<BacklogItem, Long>> { (_, share) -> share % total }
                .then(compareBy(byName) { it.first.name }),
        )
            .take(left)
            .forEach { (item, _) -> whole[item.id] = whole.getValue(item.id) + 1 }
        return whole
    }

    /** The effective daily limit: the smaller of [own] and [share], or none without either. */
    fun limitOf(own: Int?, share: Int?): Int? = listOfNotNull(own, share).minOrNull()
}
