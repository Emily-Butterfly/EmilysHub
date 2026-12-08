package de.emilyshub.learning

import de.emilyshub.data.InputText

/** A single cloze blank inside a card's raw text. */
data class ClozeBlank(
    val key: String,
    val answer: String,
    val hint: String?,
    val range: IntRange,
)

/** A logical **Teilfrage** grouped by cloze [key] (e.g. `"c1"`), which may cover one or more blanks. */
data class ClozeGroup(
    val key: String,
    val answers: List<String>,
    val hints: List<String?>,
)

/** Parsed representation of a Lückentext card's raw markup. */
data class ParsedCloze(
    val blanks: List<ClozeBlank>,
    val groups: List<ClozeGroup>,
    val plainText: String,
)

/** A rendered segment of a revealed Lückentext card. */
sealed interface ClozeSegment {
    data class Plain(val text: String) : ClozeSegment
    data class Answer(val text: String) : ClozeSegment
}

/**
 * Parses and renders Lückentext (cloze) markup for **Lernen** (#197):
 * supports both Anki-style numbered clozes (`{{c1::Antwort}}`, `{{c1::Antwort::Hinweis}}`)
 * and shorthand unnumbered clozes (`{{Antwort}}`, `{{Antwort::Hinweis}}`).
 */
object ClozeText {
    private val CLOZE_REGEX = Regex("""\{\{(?:[cC]([1-9]\d*)::)?([^{}]+?)\}\}""")

    /** Parses [raw] into its blanks, grouped Teilfragen (in order of first appearance), and stripped [ParsedCloze.plainText]. */
    fun parse(raw: String): ParsedCloze {
        val matches = CLOZE_REGEX.findAll(raw).toList()
        val explicitNumbers = matches.mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        var nextAuto = 1
        fun allocateAutoKey(): String {
            while (nextAuto in explicitNumbers) nextAuto++
            return "c${nextAuto++}"
        }

        val blanks = mutableListOf<ClozeBlank>()
        val plain = StringBuilder(raw.length)
        var cursor = 0

        for (match in matches) {
            val body = match.groupValues[2]
            val sep = body.indexOf("::")
            val answer = (if (sep >= 0) body.substring(0, sep) else body).trim()
            val hint = if (sep >= 0) body.substring(sep + 2).trim().ifEmpty { null } else null
            if (!InputText.isVisible(answer)) continue

            val explicitNum = match.groupValues[1].toIntOrNull()
            val key = if (explicitNum != null) "c$explicitNum" else allocateAutoKey()
            blanks += ClozeBlank(key = key, answer = answer, hint = hint, range = match.range)
            plain.append(raw, cursor, match.range.first)
            plain.append(answer)
            cursor = match.range.last + 1
        }
        plain.append(raw, cursor, raw.length)

        val groups = blanks
            .groupBy { it.key }
            .map { (key, list) ->
                ClozeGroup(
                    key = key,
                    answers = list.map { it.answer },
                    hints = list.map { it.hint },
                )
            }

        return ParsedCloze(
            blanks = blanks,
            groups = groups,
            plainText = plain.toString(),
        )
    }

    /** Renders [raw] as a question prompt for [activeKey]: active blanks become `[...]` or `[Hinweis]`, others show plaintext. */
    fun prompt(raw: String, activeKey: String): String {
        val parsed = parse(raw)
        if (parsed.blanks.isEmpty()) return raw
        val out = StringBuilder(raw.length)
        var cursor = 0
        for (blank in parsed.blanks) {
            out.append(raw, cursor, blank.range.first)
            if (blank.key == activeKey) {
                out.append(blank.hint?.let { "[$it]" } ?: "[...]")
            } else {
                out.append(blank.answer)
            }
            cursor = blank.range.last + 1
        }
        out.append(raw, cursor, raw.length)
        return out.toString()
    }

    /** Renders [raw] as revealed segments for [activeKey], highlighting active answers and showing other clozes as plain text. */
    fun revealed(raw: String, activeKey: String): List<ClozeSegment> {
        val parsed = parse(raw)
        if (parsed.blanks.isEmpty()) return listOf(ClozeSegment.Plain(raw))
        val segments = mutableListOf<ClozeSegment>()
        val plainBuffer = StringBuilder()
        fun flushPlain() {
            if (plainBuffer.isNotEmpty()) {
                segments += ClozeSegment.Plain(plainBuffer.toString())
                plainBuffer.setLength(0)
            }
        }
        var cursor = 0
        for (blank in parsed.blanks) {
            plainBuffer.append(raw, cursor, blank.range.first)
            if (blank.key == activeKey) {
                flushPlain()
                segments += ClozeSegment.Answer(blank.answer)
            } else {
                plainBuffer.append(blank.answer)
            }
            cursor = blank.range.last + 1
        }
        plainBuffer.append(raw, cursor, raw.length)
        flushPlain()
        return segments
    }

    /** Returns the expected answer(s) for [activeKey] in [raw]. */
    fun answersFor(raw: String, activeKey: String): List<String> =
        parse(raw).groups.firstOrNull { it.key == activeKey }?.answers.orEmpty()

    /** Builds the plaintext search column from cloze [text], [note], [source], and [edition]. */
    fun searchText(text: String, note: String = "", source: String = "", edition: String = ""): String =
        listOf(parse(text).plainText, note, source, edition)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /** Returns the next unused cloze number (`1`, `2`, ...) to assist manual entry in the card editor. */
    fun nextClozeNumber(raw: String): Int {
        val used = parse(raw).groups.mapNotNull { it.key.removePrefix("c").toIntOrNull() }.toSet()
        var n = 1
        while (n in used) n++
        return n
    }

    /**
     * Checks a typed answer against the expected [answers] of a Teilfrage (suggestion only; rating stays with the user).
     * Case-, edge-space-, and ß/ss-insensitive.
     */
    fun checkTyped(typed: String, answers: List<String>): Boolean {
        val given = normalize(typed)
        if (given.isEmpty() || answers.isEmpty()) return false
        val unique = answers.map(::normalize).filter { it.isNotEmpty() }
        if (unique.isEmpty()) return false
        if (unique.size == 1 || unique.distinct().size == 1) {
            return given == unique.first()
        }
        return given == unique.joinToString(" ") || given == unique.joinToString(", ")
    }

    private fun normalize(text: String): String =
        InputText.searchable(InputText.singleLine(text))
}
