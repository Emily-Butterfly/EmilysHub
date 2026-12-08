package de.emilyshub.languages


/** The `status` of a vocable in a Vokabeldatei (SPEC.md §15, Abgleich; #173), as the tutor writes it: its [text]. */
enum class VocabStatus(val text: String) {
    /** Its card was never asked. */
    New("neu"),

    /** Its card was asked, but is not "sicher" yet. */
    Learning("in_arbeit"),

    /** Its card is "sicher", both ways if it is asked so. */
    Known("bekannt"),
}

/**
 * The Lernstand of a vocable as the app knows it from its card (SPEC.md §15, Abgleich; #173): its [status] and its
 * [mistakes], the `fehler_zaehler` of the file.
 */
data class VocabProgress(val status: VocabStatus, val mistakes: Int) {
    companion object {
        /**
         * The Lernstand of [card], with [reviews] its Protokoll: "bekannt" once it is "sicher" ([Card.sure]), both ways
         * if it is asked so; "in_arbeit" once it was asked any way it is asked; else "neu". Its mistakes are its
         * answers "Nochmal" but the very first of each way, given when it was not learnt yet, as the Auswertung has it.
         */
        fun of(card: CardWithPrompts, reviews: List<CardReview>): VocabProgress {
            val status = when {
                card.sure -> VocabStatus.Known
                card.prompts.any { !it.new } -> VocabStatus.Learning
                else -> VocabStatus.New
            }
            val mistakes = reviews.filter { it.cardId == card.id }
                .groupBy { it.promptKey }
                .values
                .sumOf { way -> way.sortedWith(compareBy({ it.at }, { it.id })).drop(1).count { it.grade == Rating.Again.grade } }
            return VocabProgress(status, mistakes)
        }
    }
}

/** What writing the Lernstand into a Vokabeldatei came to (#173). */
sealed interface ProgressFile {
    /** The new Fassung, [text], in which [vocabs] vocables with a card got their Lernstand. */
    data class Written(val text: String, val vocabs: Int) : ProgressFile

    /** No vocable of the file has a card of the language: there is nothing to write. */
    data object NoneWithCard : ProgressFile

    /** The file is a Vokabeldatei, but not one of its vocables reads as one: there is nothing to write. */
    data object Empty : ProgressFile

    /** The file is not read, as [file] says why: too large, too many vocables, or no Vokabeldatei. */
    data class Refused(val file: VocabFile) : ProgressFile
}

/**
 * Writes the Lernstand into a Vokabeldatei (SPEC.md §15, Abgleich; #173): a new Fassung of the file as it is written,
 * in which only `status` and `fehler_zaehler` of the vocables with a card are set anew, added at the end of a vocable
 * lacking them; all else, the vocables without a card, the order and the way it is written stay. In `meta`,
 * `gesamt_bekannt` and `gesamt_neu` are counted anew where it has them. The file is changed as text, not read and
 * written again, so that nothing the tutor wrote reads otherwise.
 */
object VocabProgressFiles {
    /**
     * The new Fassung of the Vokabeldatei of [bytes] with the Lernstand of [cards], [reviews] their Protokoll. A
     * vocable finds its card as in the Abgleich ([VocabCardMatch]): by its key or, with an `id` no card knows yet, its
     * unvocalised writing, else by its writing without vowel marks (a card made by hand, or for a vocable without an
     * `id` a card whose key no vocable of the file names). Each card is a vocable's once at most.
     */
    fun write(bytes: ByteArray, cards: List<CardWithPrompts>, reviews: List<CardReview>): ProgressFile {
        val read = VocabFiles.read(bytes)
        if (read !is VocabFile.Read) return ProgressFile.Refused(read)
        if (read.vocabs.isEmpty()) return ProgressFile.Empty
        val text = utf8Text(bytes) ?: return ProgressFile.Refused(VocabFile.NotVocabFile)
        val root = JsonScan(text).document() as? JsonScan.Obj ?: return ProgressFile.Refused(VocabFile.NotVocabFile)
        val entries = root.last("vokabeln") as? JsonScan.Arr ?: return ProgressFile.Refused(VocabFile.NotVocabFile)
        // What org.json reads leniently and this scan does not would number the entries otherwise.
        if (read.vocabs.any { entries.items.getOrNull(it.entry - 1) !is JsonScan.Obj }) return ProgressFile.Refused(VocabFile.NotVocabFile)

        val byId = cards.associateBy { it.id }
        val match = VocabCardMatch(cards.map { it.card }, read.vocabs)
        val reviewsOf = reviews.groupBy { it.cardId }
        val edits = mutableListOf<Edit>()
        val statuses = mutableMapOf<Int, String>()
        for (vocab in read.vocabs) {
            val card = match.cardOf(vocab) ?: continue
            match.claim(card)
            val progress = VocabProgress.of(byId.getValue(card.id), reviewsOf[card.id].orEmpty())
            val entry = entries.items[vocab.entry - 1] as JsonScan.Obj
            edits += set(text, entry, listOf("status" to quoted(progress.status.text), "fehler_zaehler" to progress.mistakes.toString()))
            statuses[vocab.entry - 1] = progress.status.text
        }
        if (match.claimed.isEmpty()) return ProgressFile.NoneWithCard

        (root.last("meta") as? JsonScan.Obj)?.let { meta ->
            val all = entries.items.indices.map { index ->
                statuses[index] ?: ((entries.items[index] as? JsonScan.Obj)?.last("status") as? JsonScan.Text)?.value
            }
            val counts = listOf("gesamt_bekannt" to VocabStatus.Known, "gesamt_neu" to VocabStatus.New)
                .filter { (name, _) -> meta.members.any { it.name == name } }
                .map { (name, status) -> name to all.count { it == status.text }.toString() }
            edits += set(text, meta, counts)
        }

        val written = StringBuilder(text)
        edits.sortedByDescending { it.start }.forEach { written.replace(it.start, it.end, it.text) }
        val bom = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) BOM.toString() else ""
        return ProgressFile.Written(bom + written, vocabs = match.claimed.size)
    }

    /** The byte-order mark a file may begin with, which the new Fassung keeps. */
    private val BOM = Char(0xFEFF)

    /** The text from [start] to [end] becomes [text]; an insertion where both are the same. */
    private data class Edit(val start: Int, val end: Int, val text: String)

    /**
     * The edits of [text] that set the [fields] of [obj] to their JSON: each member of that name takes it; those it
     * lacks are added after its last member, spaced as that one is from what stands before it.
     */
    private fun set(text: String, obj: JsonScan.Obj, fields: List<Pair<String, String>>): List<Edit> {
        val edits = mutableListOf<Edit>()
        val missing = StringBuilder()
        val last = obj.members.lastOrNull()
        for ((name, json) in fields) {
            val members = obj.members.filter { it.name == name }
            members.forEach { edits += Edit(it.value.start, it.value.end, json) }
            if (members.isEmpty()) {
                if (last == null) {
                    missing.append(if (missing.isEmpty()) "" else ", ").append(quoted(name)).append(": ").append(json)
                } else {
                    missing.append(',').append(text, last.leadStart, last.keyStart).append(quoted(name))
                        .append(text, last.keyEnd, last.value.start).append(json)
                }
            }
        }
        if (missing.isNotEmpty()) edits += Edit(last?.value?.end ?: (obj.start + 1), last?.value?.end ?: (obj.start + 1), missing.toString())
        return edits
    }

    /** [value] as a JSON string. */
    private fun quoted(value: String): String = buildString {
        append('"')
        value.forEach { char ->
            when {
                char == '"' || char == '\\' -> append('\\').append(char)
                char < ' ' -> append("\\u%04x".format(char.code))
                else -> append(char)
            }
        }
        append('"')
    }
}

/**
 * A strict scan of a JSON [text] that tells where each value stands in it, so that a value can be changed without
 * writing the rest anew. None for a text that is not JSON, or nests deeper than [MAX_DEPTH].
 */
private class JsonScan(private val text: String) {
    /** A value, from [start] to [end] (exclusive). */
    sealed interface Value {
        val start: Int
        val end: Int
    }

    /** An object, with its [members] in the order written. */
    class Obj(override val start: Int, override val end: Int, val members: List<Member>) : Value {
        /** The value of its last member named [name], which org.json takes too; none if it has none. */
        fun last(name: String): Value? = members.lastOrNull { it.name == name }?.value
    }

    /** An array, with its [items] in the order written. */
    class Arr(override val start: Int, override val end: Int, val items: List<Value>) : Value

    /** A string, read as [value]. */
    class Text(override val start: Int, override val end: Int, val value: String) : Value

    /** A number, `true`, `false` or `null`. */
    class Literal(override val start: Int, override val end: Int) : Value

    /**
     * A member [name]: what stands before its key since the brace or comma before it begins at [leadStart], its key
     * from [keyStart] to [keyEnd], then its [value].
     */
    class Member(val name: String, val leadStart: Int, val keyStart: Int, val keyEnd: Int, val value: Value)

    private var pos = 0

    /** The value the whole text is; none if it is not JSON. */
    fun document(): Value? = try {
        space()
        val value = value(0)
        space()
        value.takeIf { pos == text.length }
    } catch (_: NotJson) {
        null
    }

    private class NotJson : Exception()

    private fun value(depth: Int): Value {
        if (depth > MAX_DEPTH || pos >= text.length) throw NotJson()
        return when (text[pos]) {
            '{' -> obj(depth)
            '[' -> arr(depth)
            '"' -> string()
            else -> literal()
        }
    }

    private fun obj(depth: Int): Obj {
        val start = pos++
        val members = mutableListOf<Member>()
        var lead = pos
        space()
        if (peek() == '}') return Obj(start, ++pos, members)
        while (true) {
            if (peek() != '"') throw NotJson()
            val key = string()
            space()
            if (peek() != ':') throw NotJson()
            pos++
            space()
            members += Member(key.value, lead, key.start, key.end, value(depth + 1))
            space()
            when (peek()) {
                ',' -> {
                    lead = ++pos
                    space()
                }
                '}' -> return Obj(start, ++pos, members)
                else -> throw NotJson()
            }
        }
    }

    private fun arr(depth: Int): Arr {
        val start = pos++
        val items = mutableListOf<Value>()
        space()
        if (peek() == ']') return Arr(start, ++pos, items)
        while (true) {
            items += value(depth + 1)
            space()
            when (peek()) {
                ',' -> {
                    pos++
                    space()
                }
                ']' -> return Arr(start, ++pos, items)
                else -> throw NotJson()
            }
        }
    }

    private fun string(): Text {
        val start = pos++
        val value = StringBuilder()
        while (true) {
            val char = peek() ?: throw NotJson()
            pos++
            when {
                char == '"' -> return Text(start, pos, value.toString())
                char < ' ' -> throw NotJson()
                char != '\\' -> value.append(char)
                else -> when (val escaped = peek() ?: throw NotJson()) {
                    'u' -> {
                        val hex = text.substring(pos + 1, minOf(pos + 5, text.length))
                        value.append(hex.takeIf { it.length == 4 }?.toIntOrNull(16)?.toChar() ?: throw NotJson())
                        pos += 5
                    }
                    else -> {
                        value.append(ESCAPED[escaped] ?: throw NotJson())
                        pos++
                    }
                }
            }
        }
    }

    private fun literal(): Literal {
        val start = pos
        while (pos < text.length && (text[pos].isLetterOrDigit() || text[pos] in "+-.")) pos++
        val word = text.substring(start, pos)
        if (word != "true" && word != "false" && word != "null" && !NUMBER.matches(word)) throw NotJson()
        return Literal(start, pos)
    }

    private fun peek(): Char? = text.getOrNull(pos)

    private fun space() {
        while (pos < text.length && text[pos] in " \t\r\n") pos++
    }

    companion object {
        /** How deep values may nest. */
        const val MAX_DEPTH = 64

        private val NUMBER = Regex("""-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?""")

        private val ESCAPED = mapOf('"' to '"', '\\' to '\\', '/' to '/', 'b' to '\b', 'f' to '\u000c', 'n' to '\n', 'r' to '\r', 't' to '\t')
    }
}
