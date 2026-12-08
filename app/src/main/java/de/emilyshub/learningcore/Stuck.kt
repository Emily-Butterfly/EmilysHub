package de.emilyshub.learningcore

import java.time.Instant

/**
 * Minimal review log entry used by the shared learning core (ADR 0005; #196) to evaluate "hakt", missed items,
 * and round balances without depending on area-specific Room entities.
 */
data class ReviewLogEntry<K>(
    val id: Long,
    val cardId: Long,
    val key: K,
    val at: Instant,
    val grade: Int,
    val wasDue: Boolean = false,
    val inWorkload: Boolean = false,
)

/**
 * Teilfragen that "haken" (SPEC.md §15; #149; #196): of a Teilfrage's last [WINDOW] answers, its very first left out,
 * at least [AGAIN_LIMIT] were "Nochmal". Told from the log alone, a sliding window that nothing has to reset: known
 * again, its "Nochmal" slip out of it and the mark goes by itself.
 */
object Stuck {
    /** How many of a Teilfrage's last answers count. */
    const val WINDOW = 8

    /** How many "Nochmal" among them make it hakt. */
    const val AGAIN_LIMIT = 4

    /** Whether the Teilfrage these [answers] belong to hakt; in any order. */
    fun <K> isStuck(answers: List<ReviewLogEntry<K>>): Boolean = answers
        .sortedWith(compareBy(ReviewLogEntry<K>::at, ReviewLogEntry<K>::id))
        .drop(1)
        .takeLast(WINDOW)
        .count { it.grade == Rating.Again.grade } >= AGAIN_LIMIT

    /** Of [reviews], the keys of all Teilfragen that hakt. */
    fun <K> stuckKeys(reviews: List<ReviewLogEntry<K>>): Set<K> = reviews
        .groupBy { it.key }
        .filterValues(::isStuck)
        .keys

    /** Of [reviews], the card ids of all cards that have at least one Teilfrage that hakt. */
    fun <K> stuckCards(reviews: List<ReviewLogEntry<K>>): Set<Long> = reviews
        .groupBy { it.key }
        .filterValues(::isStuck)
        .values
        .mapTo(mutableSetOf()) { it.first().cardId }
}
