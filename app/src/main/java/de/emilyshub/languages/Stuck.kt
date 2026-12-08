package de.emilyshub.languages

import de.emilyshub.learningcore.ReviewLogEntry
import de.emilyshub.learningcore.Stuck as CoreStuck

/**
 * Cards that "haken" (SPEC.md §15; #149): delegated to the shared learning core ([CoreStuck], #196).
 */
object Stuck {
    /** How many of a way's last answers count. */
    const val WINDOW = CoreStuck.WINDOW

    /** How many "Nochmal" among them make it hakt. */
    const val AGAIN_LIMIT = CoreStuck.AGAIN_LIMIT

    /** Whether the way these [answers] are to hakt; all of one card asked one way, in any order. */
    fun way(answers: List<CardReview>): Boolean = CoreStuck.isStuck(answers.map(CardReview::toCoreEntry))

    /** Of the cards whose answers [reviews] has, the ids of those that hakt one way or the other. */
    fun cards(reviews: List<CardReview>): Set<Long> = CoreStuck.stuckCards(reviews.map(CardReview::toCoreEntry))
}

internal fun CardReview.toCoreEntry(): ReviewLogEntry<PromptKey> = ReviewLogEntry(
    id = id,
    cardId = cardId,
    key = PromptKey(cardId, promptKey),
    at = at,
    grade = grade,
    wasDue = wasDue,
    inWorkload = inWorkload,
)
