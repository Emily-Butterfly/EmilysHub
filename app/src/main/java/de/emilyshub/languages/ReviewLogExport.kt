package de.emilyshub.languages

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The Protokoll of a language's answers as a file (SPEC.md §15; #178, #202): JSON that the optimizer of FSRS's
 * reference, `py-fsrs`, reads as it is, each answer as `ReviewLog.to_dict()` of `py-fsrs` 6.3.4 writes one: `card_id`,
 * `rating`, `review_datetime` in UTC and `review_duration`, which the app does not measure. Vocab Hin-/Rückrichtungen
 * keep their exact `cardId * 2 + 0/1` IDs; future non-vocab Teilfragen live in a separate positive ID space above
 * [NON_VOCAB_CARD_ID_OFFSET]. Besides, for reading it, the card and way of each answer and whether it was due and in
 * the day's workload. Nothing else: no text of a card, nothing of another language or another part of the app.
 */
object ReviewLogExport {
    /** What the file says it is. */
    const val FORMAT = "py-fsrs ReviewLog"

    /** Offset separating non-vocab Teilfragen `card_id`s from vocab `cardId * 2 + 0/1` IDs (#202). */
    const val NON_VOCAB_CARD_ID_OFFSET = 1_000_000_000_000L

    /** Offset for deterministic fallback IDs when a non-vocab Teilfrage has no [CardPrompt.id] in [promptIds]. */
    private const val NON_VOCAB_FALLBACK_OFFSET = 2_000_000_000_000L

    /** Mask keeping the fallback hash positive and comfortably below [Long.MAX_VALUE]. */
    private const val FALLBACK_HASH_MASK = 0x0000_FFFF_FFFF_FFFFL

    /** UTC as `py-fsrs` requires it, written "+00:00" rather than "Z", which older Python does not read. */
    private val UTC = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSxxx")

    /** The way of a vocab card that FSRS plans on its own (#141), as `py-fsrs` knows it: one number for each. */
    fun cardIdOf(cardId: Long, reverse: Boolean): Long = cardId * 2 + if (reverse) 1 else 0

    /**
     * The `py-fsrs` `card_id` of a Teilfrage (#202): vocab Hin-/Rückrichtungen keep `cardId * 2 + 0/1`; any other
     * [promptKey] uses [NON_VOCAB_CARD_ID_OFFSET] + [promptId] when known, or a deterministic separated fallback ID.
     */
    fun cardIdOf(cardId: Long, promptKey: String, promptId: Long? = null): Long = when (promptKey) {
        CardPrompt.FRONT -> cardIdOf(cardId, reverse = false)
        CardPrompt.BACK -> cardIdOf(cardId, reverse = true)
        else -> if (promptId != null) {
            NON_VOCAB_CARD_ID_OFFSET + promptId
        } else {
            val digest = MessageDigest.getInstance("SHA-256").digest("$cardId:$promptKey".toByteArray(Charsets.UTF_8))
            val hash = ByteBuffer.wrap(digest, 0, Long.SIZE_BYTES).long and FALLBACK_HASH_MASK
            NON_VOCAB_FALLBACK_OFFSET + hash
        }
    }

    /**
     * The file of the [reviews] of the language [language], exported at [at] on a phone in [zone]: in the order given,
     * oldest first. [promptIds] maps each `(cardId, promptKey)` to its [CardPrompt.id] for non-vocab Teilfragen.
     */
    fun of(
        language: String,
        reviews: List<CardReview>,
        at: Instant,
        zone: ZoneId,
        promptIds: Map<PromptKey, Long> = emptyMap(),
    ): String {
        val answers = JSONArray()
        reviews.sortedWith(compareBy({ it.at }, { it.id })).forEach { review ->
            val key = PromptKey(review.cardId, review.promptKey)
            val entry = JSONObject()
                .put("card_id", cardIdOf(review.cardId, review.promptKey, promptIds[key]))
                .put("rating", review.grade)
                .put("review_datetime", UTC.format(review.at.atOffset(ZoneOffset.UTC)))
                .put("review_duration", JSONObject.NULL)
                .put("karte", review.cardId)
                .put("rueckrichtung", review.reverse)
                .put("faellig", review.wasDue)
                .put("im_tagespensum", review.inWorkload)
            if (!CardPrompt.isVocabKey(review.promptKey)) {
                entry.put("teilfrage", review.promptKey)
            }
            answers.put(entry)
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
