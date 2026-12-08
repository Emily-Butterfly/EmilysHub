package de.emilyshub.learningcore

import java.io.Serializable

/**
 * One step or word in a [SequenceCard] round, carrying its original 0-based [id] so Compose keys and tap-to-order
 * state stay unique even when two steps/words have identical [text].
 */
data class SequenceItem(
    val id: Int,
    val text: String,
) : Serializable

/**
 * Ordered-steps card model shared between **Lernen** (physiology sequences, emergency algorithms) and **Sprachen**
 * (sentence word-order derived directly from a card's Beispielsatz without duplicating text) (#204).
 */
data class SequenceCard(
    val prompt: String = "",
    val steps: List<String>,
) : Serializable {
    /** Whether this sequence has enough non-blank steps to be saved and practised. */
    val isValid: Boolean
        get() = steps.size in MIN_STEPS..MAX_STEPS && steps.all { it.isNotBlank() }

    /** Human-readable summary used for `search_text`, list previews, and sync diffs. */
    val plainText: String
        get() {
            val joined = steps.joinToString(" → ")
            val trimmedPrompt = prompt.trim()
            return if (trimmedPrompt.isEmpty()) joined else "$trimmedPrompt\n$joined"
        }

    /** Lossless pure-JVM JSON serialization stored in `LearningCard.text` for `kind = "sequence"`. */
    fun serialize(): String = buildString {
        append("{\"prompt\":")
        appendJsonString(prompt)
        append(",\"steps\":[")
        steps.forEachIndexed { index, step ->
            if (index > 0) append(',')
            appendJsonString(step)
        }
        append("]}")
    }

    /**
     * Returns [steps] wrapped as [SequenceItem]s and deterministically shuffled via [random].
     * Guarantees a non-trivial order (differing from [steps]) whenever at least 2 distinct items exist.
     */
    fun shuffled(random: LearningRandom): List<SequenceItem> {
        val items = steps.mapIndexed { index, text -> SequenceItem(index, text) }
        val distinctCount = steps.distinct().size
        if (distinctCount < 2) return items

        repeat(SHUFFLE_ATTEMPTS) {
            val candidate = random.shuffled(items)
            if (candidate.map { it.text } != steps) return candidate
        }
        val fallback = items.toMutableList()
        val swapIndex = fallback.indexOfFirst { it.text != fallback[0].text }
        if (swapIndex > 0) {
            val tmp = fallback[0]
            fallback[0] = fallback[swapIndex]
            fallback[swapIndex] = tmp
        }
        return fallback
    }

    companion object {
        const val MIN_STEPS = 2
        const val MAX_STEPS = 50
        private const val SHUFFLE_ATTEMPTS = 8
        private val WHITESPACE = Regex("\\s+")

        /** Parses a serialized [SequenceCard] JSON payload; returns `null` if malformed or invalid. */
        fun parse(raw: String): SequenceCard? {
            val reader = JsonReader(raw)
            val parsed = reader.parseObject() ?: return null
            if (!reader.isAtEnd()) return null
            val prompt = parsed.prompt ?: ""
            val steps = parsed.steps ?: return null
            val card = SequenceCard(prompt = prompt, steps = steps)
            return card.takeIf { it.isValid }
        }

        /** Splits a sentence (e.g. a Sprachen `example`) into non-blank whitespace-delimited words. */
        fun wordsOf(sentence: String): List<String> {
            val trimmed = sentence.trim()
            if (trimmed.isEmpty()) return emptyList()
            return trimmed.split(WHITESPACE).filter { it.isNotBlank() }
        }

        /**
         * Derives a [SequenceCard] directly from [sentence] without storing duplicate text.
         * Returns `null` when [sentence] has fewer than [MIN_STEPS] words, more than [MAX_STEPS],
         * or fewer than 2 distinct words.
         */
        fun fromSentence(sentence: String, prompt: String = ""): SequenceCard? {
            val words = wordsOf(sentence)
            if (words.size !in MIN_STEPS..MAX_STEPS || words.distinct().size < 2) return null
            return SequenceCard(prompt = prompt.trim(), steps = words)
        }

        /** Whether [sentence] can be practised as a word-order exercise. */
        fun canBuildFromSentence(sentence: String): Boolean = fromSentence(sentence) != null
    }
}

/**
 * Result of checking a user's ordered steps against the expected sequence (#204).
 * [suggestedRating] highlights the recommended FSRS rating while manual rating stays in the user's hand.
 */
data class SequenceEvaluation(
    val correctPositions: List<Boolean>,
    val errorCount: Int,
    val isSingleSwap: Boolean,
    val suggestedRating: Rating,
) : Serializable {
    val isAllCorrect: Boolean get() = errorCount == 0
}

/** Evaluates a user's step order into per-position feedback and a suggested FSRS [Rating] (#204). */
object SequenceEvaluator {
    /**
     * Compares [actual] against [expected]:
     * - all positions right → [Rating.Good]
     * - exactly one swap (two positions swapped, adjacent or non-adjacent) → [Rating.Hard]
     * - more errors or incomplete answer → [Rating.Again]
     */
    fun evaluate(expected: List<String>, actual: List<String>): SequenceEvaluation {
        val correctPositions = expected.indices.map { i -> i < actual.size && actual[i] == expected[i] }
        if (actual == expected) {
            return SequenceEvaluation(
                correctPositions = correctPositions,
                errorCount = 0,
                isSingleSwap = false,
                suggestedRating = Rating.Good,
            )
        }
        if (actual.size == expected.size && isRecoverableBySingleSwap(expected, actual)) {
            return SequenceEvaluation(
                correctPositions = correctPositions,
                errorCount = 1,
                isSingleSwap = true,
                suggestedRating = Rating.Hard,
            )
        }
        val mismatches = maxOf(2, correctPositions.count { !it } + kotlin.math.abs(actual.size - expected.size))
        return SequenceEvaluation(
            correctPositions = correctPositions,
            errorCount = mismatches,
            isSingleSwap = false,
            suggestedRating = Rating.Again,
        )
    }

    /** Convenience overload for [SequenceItem] lists. */
    @JvmName("evaluateItems")
    fun evaluate(expected: List<String>, actual: List<SequenceItem>): SequenceEvaluation =
        evaluate(expected, actual.map { it.text })

    private fun isRecoverableBySingleSwap(expected: List<String>, actual: List<String>): Boolean {
        val mismatchedIndices = expected.indices.filter { expected[it] != actual[it] }
        if (mismatchedIndices.size != 2) return false
        val (i, j) = mismatchedIndices
        return actual[i] == expected[j] && actual[j] == expected[i]
    }
}

private fun StringBuilder.appendJsonString(value: String) {
    append('"')
    for (ch in value) {
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) {
                append("\\u")
                append(ch.code.toString(16).padStart(4, '0'))
            } else {
                append(ch)
            }
        }
    }
    append('"')
}

private data class ParsedSequenceJson(val prompt: String?, val steps: List<String>?)

private class JsonReader(private val input: String) {
    private var pos = 0

    fun isAtEnd(): Boolean {
        skipWhitespace()
        return pos >= input.length
    }

    fun parseObject(): ParsedSequenceJson? {
        skipWhitespace()
        if (!consume('{')) return null
        var prompt: String? = null
        var steps: List<String>? = null
        skipWhitespace()
        if (peek() == '}') {
            pos++
            return ParsedSequenceJson(prompt, steps)
        }
        while (true) {
            skipWhitespace()
            val key = parseString() ?: return null
            skipWhitespace()
            if (!consume(':')) return null
            skipWhitespace()
            when (key) {
                "prompt" -> prompt = parseString() ?: return null
                "steps" -> steps = parseStringArray() ?: return null
                else -> return null
            }
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return ParsedSequenceJson(prompt, steps)
                }
                else -> return null
            }
        }
    }

    private fun parseStringArray(): List<String>? {
        if (!consume('[')) return null
        val items = mutableListOf<String>()
        skipWhitespace()
        if (peek() == ']') {
            pos++
            return items
        }
        while (true) {
            skipWhitespace()
            val item = parseString() ?: return null
            items += item
            skipWhitespace()
            when (peek()) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return items
                }
                else -> return null
            }
        }
    }

    private fun parseString(): String? {
        if (!consume('"')) return null
        val out = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return out.toString()
                '\\' -> {
                    if (pos >= input.length) return null
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> out.append(esc)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (pos + 4 > input.length) return null
                            val hex = input.substring(pos, pos + 4)
                            val code = hex.toIntOrNull(16) ?: return null
                            out.append(code.toChar())
                            pos += 4
                        }
                        else -> return null
                    }
                }
                else -> out.append(ch)
            }
        }
        return null
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) pos++
    }

    private fun peek(): Char? = if (pos < input.length) input[pos] else null

    private fun consume(expected: Char): Boolean {
        if (peek() != expected) return false
        pos++
        return true
    }
}
