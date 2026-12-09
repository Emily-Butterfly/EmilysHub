package de.emilyshub.learningcore

import java.io.Serializable

/** Default size of a "kleine Runde" (5 Teilfragen; #194; #196). */
const val SMALL_ROUND_SIZE = 5

/**
 * Options chosen before starting a **Runde** (CONTEXT.md; #194; #196):
 * [demandFilter] filters by **Anspruch** (e.g. "Nur leicht"), and [maxItems] caps the round to a small round
 * (e.g. [SMALL_ROUND_SIZE] = 5 Teilfragen).
 */
data class RoundOptions(
    val demandFilter: DemandFilter = DemandFilter.All,
    val maxItems: Int? = null,
) : Serializable {
    init {
        require(maxItems == null || maxItems > 0) { "maxItems must be positive, was $maxItems" }
    }

    companion object {
        val Default = RoundOptions()
        val Small = RoundOptions(maxItems = SMALL_ROUND_SIZE)
    }
}

/**
 * Core progress state of a **Runde** (CONTEXT.md; ADR 0005; #196):
 * [again] holds keys answered "Nochmal" in this round, which return at the end in that order;
 * [asked] holds all distinct keys asked so far in this round, in order.
 */
data class RoundCore<K : Serializable>(
    val again: List<K> = emptyList(),
    val asked: List<K> = emptyList(),
) : Serializable {

    /**
     * Applies [options] ([RoundOptions.demandFilter] and [RoundOptions.maxItems]) to [remaining] and [doneToday],
     * returning the `(remainingInRound, doneInRound)` pair for this round.
     */
    fun <T> applyOptions(
        remaining: List<T>,
        doneToday: List<T>,
        keyOf: (T) -> K,
        demandOf: (T) -> Demand,
        options: RoundOptions,
    ): Pair<List<T>, List<T>> {
        val filteredRemaining = if (options.demandFilter == DemandFilter.All) {
            remaining
        } else {
            remaining.filter { options.demandFilter.matches(demandOf(it)) }
        }
        val filteredDone = if (options.demandFilter == DemandFilter.All) {
            doneToday
        } else {
            doneToday.filter { options.demandFilter.matches(demandOf(it)) }
        }
        val askedSet = if (asked.isEmpty()) emptySet() else asked.toSet()
        val pendingDone = if (askedSet.isEmpty()) {
            emptyList()
        } else {
            val doneKeys = filteredDone.mapTo(mutableSetOf(), keyOf)
            filteredRemaining.filter { keyOf(it) in askedSet && keyOf(it) !in doneKeys }
        }
        val effectiveRemaining = if (askedSet.isEmpty()) {
            filteredRemaining
        } else {
            filteredRemaining.filter { keyOf(it) !in askedSet }
        }
        val effectiveDone = if (pendingDone.isEmpty()) filteredDone else filteredDone + pendingDone
        val limit = options.maxItems ?: return effectiveRemaining to effectiveDone
        val doneInRound = effectiveDone.filter { keyOf(it) in askedSet }
        val slotsLeft = (limit - asked.size).coerceAtLeast(0)
        val remainingInRound = effectiveRemaining.take(slotsLeft)
        return remainingInRound to doneInRound
    }

    /** The next item to show: the first of [remaining], then the first of [again] found in [doneToday]; none once all are done. */
    fun <T> current(remaining: List<T>, doneToday: List<T>, keyOf: (T) -> K): T? =
        remaining.firstOrNull() ?: again.firstNotNullOfOrNull { key -> doneToday.find { keyOf(it) == key } }

    /**
     * Which item of how many the shown one is ("7 von 23"): counting those already done today (or in this small round),
     * and keeping a repeated "Nochmal" item at its original position.
     */
    fun <T> position(remaining: List<T>, doneToday: List<T>, keyOf: (T) -> K): Pair<Int, Int> {
        val total = doneToday.size + remaining.size
        val shown = current(remaining, doneToday, keyOf) ?: return total to total
        val shownKey = keyOf(shown)
        val counted = if (doneToday.any { keyOf(it) == shownKey }) 1 else 0
        return (doneToday.size + 1 - counted) to total
    }

    /** After [key] was answered [rating]: "Nochmal" appends it to [again], anything else removes it. */
    fun answered(key: K, rating: Rating): RoundCore<K> = RoundCore(
        again = again.filter { it != key } + listOfNotNull(key.takeIf { rating == Rating.Again }),
        asked = if (key in asked) asked else asked + key,
    )
}

/**
 * Domain-independent state machine of an open **Runde** (CONTEXT.md; ADR 0005; #196):
 * holds the [round] progress, [options] (demand filter & small round cap), [last] answer for 1-step undo,
 * [step] counter (incremented on every answer and undo so the UI re-covers the card), and transient [onItsWay]
 * while a write or undo is in flight.
 */
data class RoundSession<K : Serializable, T : Serializable, A : Serializable>(
    val round: RoundCore<K> = RoundCore(),
    val options: RoundOptions = RoundOptions.Default,
    val last: LastStep<K, A>? = null,
    val step: Int = 0,
    @Transient val onItsWay: InFlight<T, A>? = null,
) : Serializable {

    /** Whether no answer or undo is currently in flight. */
    val idle: Boolean get() = onItsWay == null

    /** Whether the last answer can be taken back right now (1-step undo). */
    val canTakeBack: Boolean get() = last != null && idle

    /** The `(remaining, done)` lists after applying [options]. */
    fun view(
        remaining: List<T>,
        doneToday: List<T>,
        keyOf: (T) -> K,
        demandOf: (T) -> Demand = { Demand.Medium },
    ): Pair<List<T>, List<T>> = round.applyOptions(remaining, doneToday, keyOf, demandOf, options)

    /** The item currently shown: an in-flight item, else the round's next; none once all are done. */
    fun shown(
        remaining: List<T>,
        doneToday: List<T>,
        keyOf: (T) -> K,
        demandOf: (T) -> Demand = { Demand.Medium },
    ): T? {
        onItsWay?.item?.let { return it }
        val (rem, done) = view(remaining, doneToday, keyOf, demandOf)
        return round.current(rem, done, keyOf)
    }

    /** Which item of how many is shown ("7 von 23"). */
    fun position(
        remaining: List<T>,
        doneToday: List<T>,
        keyOf: (T) -> K,
        demandOf: (T) -> Demand = { Demand.Medium },
    ): Pair<Int, Int> {
        val (rem, done) = view(remaining, doneToday, keyOf, demandOf)
        return round.position(rem, done, keyOf)
    }

    /** Marks [item] as currently being answered so it stays shown until persisted. */
    fun answering(item: T): RoundSession<K, T, A> = copy(onItsWay = InFlight(item, takenBack = false))

    /** Advances the round after [key] was answered [rating] and persisted as [record]. */
    fun answered(key: K, rating: Rating, record: A?): RoundSession<K, T, A> = copy(
        round = round.answered(key, rating),
        step = step + 1,
        last = record?.let { LastStep(it, round) },
        onItsWay = null,
    )

    /** Starts taking back [last]: restores [round] immediately and shows the restored item until persisted. */
    fun takingBack(itemOf: (A) -> T): RoundSession<K, T, A> {
        val taking = last ?: return this
        return copy(
            round = taking.round,
            last = null,
            step = step + 1,
            onItsWay = InFlight(itemOf(taking.record), takenBack = true, record = taking.record),
        )
    }

    /** Marks the undo persistence as completed; stays in flight until [settledBy] sees the item back in the workload. */
    fun takenBack(): RoundSession<K, T, A> {
        val way = onItsWay ?: return this
        if (way.record == null) return this
        return copy(onItsWay = way.copy(record = null))
    }

    /** Clears the in-flight undo once the restored item is again the round's current item, or gone from the workload. */
    fun settledBy(
        remaining: List<T>,
        doneToday: List<T>,
        keyOf: (T) -> K,
        demandOf: (T) -> Demand = { Demand.Medium },
    ): RoundSession<K, T, A> {
        val way = onItsWay ?: return this
        if (!way.takenBack || way.record != null) return this
        val key = keyOf(way.item)
        val (rem, done) = view(remaining, doneToday, keyOf, demandOf)
        val back = round.current(rem, done, keyOf)?.let(keyOf) == key || (rem + done).none { keyOf(it) == key }
        return if (back) copy(onItsWay = null) else this
    }

    /** The [record] of the last answer and the [round] state before it, for 1-step undo. */
    data class LastStep<K : Serializable, A : Serializable>(val record: A, val round: RoundCore<K>) : Serializable

    /** An item currently being answered or undone, with [record] pending undo persistence until null. */
    data class InFlight<T : Serializable, A : Serializable>(val item: T, val takenBack: Boolean, val record: A? = null)
}

/** Convenience overload for [Subquestion] items. */
fun <K : Serializable, A : Serializable> RoundSession<K, Subquestion<K>, A>.shown(
    remaining: List<Subquestion<K>>,
    doneToday: List<Subquestion<K>>,
): Subquestion<K>? = shown(remaining, doneToday, Subquestion<K>::key, Subquestion<K>::demand)

/** Convenience overload for [Subquestion] items. */
fun <K : Serializable, A : Serializable> RoundSession<K, Subquestion<K>, A>.position(
    remaining: List<Subquestion<K>>,
    doneToday: List<Subquestion<K>>,
): Pair<Int, Int> = position(remaining, doneToday, Subquestion<K>::key, Subquestion<K>::demand)

/** Convenience overload for [Subquestion] items. */
fun <K : Serializable, A : Serializable> RoundSession<K, Subquestion<K>, A>.settledBy(
    remaining: List<Subquestion<K>>,
    doneToday: List<Subquestion<K>>,
): RoundSession<K, Subquestion<K>, A> = settledBy(remaining, doneToday, Subquestion<K>::key, Subquestion<K>::demand)
