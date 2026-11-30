package de.emilyshub.languages

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The Protokoll of a language's answers as a file (SPEC.md §15; #178): JSON that the optimizer of FSRS's reference,
 * `py-fsrs`, reads as it is, each answer as `ReviewLog.to_dict()` of `py-fsrs` 6.3.4 writes one: `card_id`, `rating`,
 * `review_datetime` in UTC and `review_duration`, which the app does not measure. Besides, for reading it, the card and
 * way of each answer and whether it was due and in the day's workload. Nothing else: no text of a card, nothing of
 * another language or another part of the app.
 */
object ReviewLogExport {
    /** What the file says it is. */
    const val FORMAT = "py-fsrs ReviewLog"

    /** UTC as `py-fsrs` requires it, written "+00:00" rather than "Z", which older Python does not read. */
    private val UTC = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSxxx")

    /** The way of a card that FSRS plans on its own (#141), as `py-fsrs` knows it: one number for each. */
    fun cardIdOf(cardId: Long, reverse: Boolean): Long = cardId * 2 + if (reverse) 1 else 0

    /**
     * The file of the [reviews] of the language [language], exported at [at] on a phone in [zone]: in the order given,
     * oldest first.
     */
    fun of(language: String, reviews: List<CardReview>, at: Instant, zone: ZoneId): String {
        val answers = JSONArray()
        reviews.sortedWith(compareBy({ it.at }, { it.id })).forEach { review ->
            answers.put(
                JSONObject()
                    .put("card_id", cardIdOf(review.cardId, review.reverse))
                    .put("rating", review.grade)
                    .put("review_datetime", UTC.format(review.at.atOffset(ZoneOffset.UTC)))
                    .put("review_duration", JSONObject.NULL)
                    .put("karte", review.cardId)
                    .put("rueckrichtung", review.reverse)
                    .put("faellig", review.wasDue)
                    .put("im_tagespensum", review.inWorkload),
            )
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("sprache", language)
            .put("exportiert", UTC.format(at.atOffset(ZoneOffset.UTC)))
            .put("zeitzone", zone.id)
            .put("abfragen", answers)
            .toString(2)
    }
}

/** What saving a language's Protokoll came to (#178). */
sealed interface ReviewLogSaving {
    /** Saved, with its [answers]. */
    data class Saved(val answers: Int) : ReviewLogSaving

    /** The language has no answer yet; nothing was written. */
    data object Empty : ReviewLogSaving

    /** It could not be written. */
    data object Failed : ReviewLogSaving
}
