package de.emilyshub.learning

import de.emilyshub.data.InputText
import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.SequenceCard
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * A single validated card entry read from a JSON **Lerndatei** (CONTEXT.md; SPEC §9; #194, #200).
 * Identified stably across syncs by [id]; its subquestions carry stable keys (e.g. `"c1"`, `"c2"`).
 */
data class LearningFileCard(
    val entry: Int,
    val id: String,
    val kind: String = LearningCard.KIND_CLOZE,
    val text: String,
    val note: String = "",
    val source: String = "",
    val edition: String = "",
    val topic: String? = null,
    val keywords: List<String> = emptyList(),
    val reschedule: Boolean = false,
    val demand: Demand = Demand.Medium,
    val subquestionDemands: Map<String, Demand> = emptyMap(),
)

/** An entry in a **Lerndatei** skipped because its [id] appeared more than once. */
data class LearningDuplicate(val entry: Int, val id: String)

/** Result of reading and strictly validating a **Lerndatei** (SPEC §9; #200). */
sealed interface LearningFile {
    /**
     * Valid [cards], 1-based entry indices that failed validation ([unreadable]), and entries skipped because their
     * stable `id` appeared more than once ([duplicate]).
     */
    data class Read(
        val cards: List<LearningFileCard>,
        val unreadable: List<Int> = emptyList(),
        val duplicate: List<LearningDuplicate> = emptyList(),
    ) : LearningFile

    /** Exceeds [LearningFiles.MAX_BYTES] (5 MB). */
    data object TooLarge : LearningFile

    /** Exceeds [LearningFiles.MAX_CARDS] (5 000 cards). */
    data object TooMany : LearningFile

    /** Not valid UTF-8 JSON object with a `karten` array, or contains NUL bytes. */
    data object NotLearningFile : LearningFile
}

/**
 * Strict offline parser and validator for EmilysHub's JSON **Lerndatei** format (SPEC §9; #194, #200).
 *
 * Enforces hard limits without truncating any field: max 5 MB file size, max 5 000 cards, max 10 000 chars for
 * text/note, max 1 000 for `quelle`, max 200 for `id`/`stand`/`thema`, max 80 per `schlagwort`.
 * Unknown future card types are cleanly marked unreadable rather than crashing or corrupting data.
 */
object LearningFiles {
    /** Maximum file size accepted (5 MB). */
    const val MAX_BYTES = 5 * 1024 * 1024

    /** Maximum number of cards accepted per Lerndatei. */
    const val MAX_CARDS = 5_000

    /** Reads and validates [bytes] as a **Lerndatei**. */
    fun read(bytes: ByteArray): LearningFile {
        if (bytes.size > MAX_BYTES) return LearningFile.TooLarge
        val text = decodeUtf8(bytes)?.takeUnless { '\u0000' in it } ?: return LearningFile.NotLearningFile
        val root = try {
            val tokener = JSONTokener(text)
            val parsed = tokener.nextValue() as? JSONObject ?: return LearningFile.NotLearningFile
            if (tokener.nextClean() != '\u0000') return LearningFile.NotLearningFile
            parsed
        } catch (_: JSONException) {
            return LearningFile.NotLearningFile
        }
        val karten = root.opt("karten") as? JSONArray ?: return LearningFile.NotLearningFile
        if (karten.length() > MAX_CARDS) return LearningFile.TooMany

        val parsed = mutableListOf<LearningFileCard>()
        val unreadable = mutableListOf<Int>()
        for (i in 0 until karten.length()) {
            val entry = i + 1
            val obj = karten.opt(i) as? JSONObject
            val card = obj?.let { parseCard(entry, it) }
            if (card == null) unreadable += entry else parsed += card
        }

        val counts = parsed.groupingBy { InputText.comparable(it.id) }.eachCount()
        val (unique, duplicates) = parsed.partition { counts.getValue(InputText.comparable(it.id)) == 1 }
        return LearningFile.Read(
            cards = unique,
            unreadable = unreadable,
            duplicate = duplicates.map { LearningDuplicate(it.entry, it.id) },
        )
    }

    private fun parseCard(entry: Int, json: JSONObject): LearningFileCard? {
        val rawType = optStringStrict(json, "typ", "kind") ?: return null
        val typeTag = InputText.singleLine(rawType).lowercase()
        return when (typeTag) {
            "", "lueckentext", "lückentext", LearningCard.KIND_CLOZE -> parseClozeCard(entry, json)
            "reihenfolge", LearningCard.KIND_SEQUENCE -> parseSequenceCard(entry, json)
            else -> null
        }
    }

    private fun parseClozeCard(entry: Int, json: JSONObject): LearningFileCard? {
        val rawId = optStringStrict(json, "id") ?: return null
        val id = InputText.singleLine(rawId)
        if (!InputText.isVisible(id) || InputText.lengthOf(id) > LearningCard.KEY_MAX) return null

        val rawText = optStringStrict(json, "text", "lueckentext") ?: return null
        val text = InputText.multiLine(rawText).trim()
        if (!InputText.isVisible(text) || InputText.lengthOf(text) > LearningCard.TEXT_MAX) return null
        val parsedCloze = ClozeText.parse(text)
        if (parsedCloze.groups.isEmpty()) return null

        val rawNote = optStringStrict(json, "notiz", "note") ?: return null
        val note = InputText.multiLine(rawNote).trim()
        if (InputText.lengthOf(note) > LearningCard.NOTE_MAX) return null

        val rawSource = optStringStrict(json, "quelle", "source") ?: return null
        val source = InputText.singleLine(rawSource)
        if (InputText.lengthOf(source) > LearningCard.SOURCE_MAX) return null

        val rawEdition = optStringStrict(json, "stand", "edition") ?: return null
        val edition = InputText.singleLine(rawEdition)
        if (InputText.lengthOf(edition) > LearningCard.EDITION_MAX) return null

        val rawTopic = optStringStrict(json, "thema", "topic") ?: return null
        val topic = InputText.singleLine(rawTopic).takeIf(InputText::isVisible)
        if (topic != null && InputText.lengthOf(topic) > LearningTopic.NAME_MAX) return null

        val keywords = parseKeywords(json) ?: return null
        val reschedule = optBooleanStrict(json, "neu_einplanen", "reschedule") ?: return null
        val demand = parseDemand(optStringStrict(json, "anspruch", "demand") ?: return null) ?: return null
        val subquestionDemands = parseSubquestionDemands(json) ?: return null

        return LearningFileCard(
            entry = entry,
            id = id,
            kind = LearningCard.KIND_CLOZE,
            text = text,
            note = note,
            source = source,
            edition = edition,
            topic = topic,
            keywords = keywords,
            reschedule = reschedule,
            demand = demand,
            subquestionDemands = subquestionDemands,
        )
    }

    private fun parseSequenceCard(entry: Int, json: JSONObject): LearningFileCard? {
        val rawId = optStringStrict(json, "id") ?: return null
        val id = InputText.singleLine(rawId)
        if (!InputText.isVisible(id) || InputText.lengthOf(id) > LearningCard.KEY_MAX) return null

        val rawPrompt = optStringStrict(json, "text", "titel", "prompt") ?: return null
        val prompt = InputText.singleLine(rawPrompt)
        if (InputText.lengthOf(prompt) > LearningCard.TEXT_MAX) return null

        val steps = parseSteps(json) ?: return null
        val sequence = SequenceCard(prompt = prompt, steps = steps)
        if (!sequence.isValid) return null
        val serialized = sequence.serialize()
        if (InputText.lengthOf(serialized) > LearningCard.TEXT_MAX) return null

        val rawNote = optStringStrict(json, "notiz", "note") ?: return null
        val note = InputText.multiLine(rawNote).trim()
        if (InputText.lengthOf(note) > LearningCard.NOTE_MAX) return null

        val rawSource = optStringStrict(json, "quelle", "source") ?: return null
        val source = InputText.singleLine(rawSource)
        if (InputText.lengthOf(source) > LearningCard.SOURCE_MAX) return null

        val rawEdition = optStringStrict(json, "stand", "edition") ?: return null
        val edition = InputText.singleLine(rawEdition)
        if (InputText.lengthOf(edition) > LearningCard.EDITION_MAX) return null

        val rawTopic = optStringStrict(json, "thema", "topic") ?: return null
        val topic = InputText.singleLine(rawTopic).takeIf(InputText::isVisible)
        if (topic != null && InputText.lengthOf(topic) > LearningTopic.NAME_MAX) return null

        val keywords = parseKeywords(json) ?: return null
        val reschedule = optBooleanStrict(json, "neu_einplanen", "reschedule") ?: return null
        val demand = parseDemand(
            raw = optStringStrict(json, "anspruch", "demand") ?: return null,
            default = Demand.Easy,
        ) ?: return null
        val subquestionDemands = parseSubquestionDemands(json) ?: return null

        return LearningFileCard(
            entry = entry,
            id = id,
            kind = LearningCard.KIND_SEQUENCE,
            text = serialized,
            note = note,
            source = source,
            edition = edition,
            topic = topic,
            keywords = keywords,
            reschedule = reschedule,
            demand = demand,
            subquestionDemands = subquestionDemands,
        )
    }

    private fun parseSteps(json: JSONObject): List<String>? {
        val key = when {
            json.has("schritte") && !json.isNull("schritte") -> "schritte"
            json.has("steps") && !json.isNull("steps") -> "steps"
            else -> return null
        }
        val array = json.opt(key) as? JSONArray ?: return null
        if (array.length() !in SequenceCard.MIN_STEPS..SequenceCard.MAX_STEPS) return null
        val result = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val raw = array.opt(i) as? String ?: return null
            val cleaned = InputText.singleLine(raw)
            if (!InputText.isVisible(cleaned) || InputText.lengthOf(cleaned) > LearningCard.TEXT_MAX) return null
            result += cleaned
        }
        return result
    }

    /**
     * Reads the first present key in [names] as a strict String (returns `""` if none is present or all are JSON null,
     * and `null` if a present key has a non-String type).
     */
    private fun optStringStrict(json: JSONObject, vararg names: String): String? {
        for (name in names) {
            if (!json.has(name) || json.isNull(name)) continue
            val value = json.opt(name)
            return value as? String
        }
        return ""
    }

    private fun optBooleanStrict(json: JSONObject, vararg names: String): Boolean? {
        for (name in names) {
            if (!json.has(name) || json.isNull(name)) continue
            return json.opt(name) as? Boolean
        }
        return false
    }

    private fun parseDemand(raw: String, default: Demand = Demand.Medium): Demand? = when (InputText.singleLine(raw).lowercase()) {
        "" -> default
        "mittel", "medium" -> Demand.Medium
        "leicht", "easy", "low" -> Demand.Easy
        "schwer", "hard", "high" -> Demand.Hard
        else -> null
    }

    private fun parseKeywords(json: JSONObject): List<String>? {
        val key = when {
            json.has("schlagwoerter") && !json.isNull("schlagwoerter") -> "schlagwoerter"
            json.has("keywords") && !json.isNull("keywords") -> "keywords"
            else -> return emptyList()
        }
        val array = json.opt(key) as? JSONArray ?: return null
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val raw = array.opt(i) as? String ?: return null
            val cleaned = InputText.singleLine(raw)
            if (!InputText.isVisible(cleaned) || InputText.lengthOf(cleaned) > LearningKeyword.NAME_MAX) return null
            if (seen.add(InputText.comparable(cleaned))) {
                result += cleaned
            }
        }
        return result
    }

    private fun parseSubquestionDemands(json: JSONObject): Map<String, Demand>? {
        val key = when {
            json.has("teilfragen") && !json.isNull("teilfragen") -> "teilfragen"
            json.has("subquestions") && !json.isNull("subquestions") -> "subquestions"
            else -> return emptyMap()
        }
        val array = json.opt(key) as? JSONArray ?: return null
        val result = mutableMapOf<String, Demand>()
        for (i in 0 until array.length()) {
            val item = array.opt(i) as? JSONObject ?: return null
            val subKeyRaw = optStringStrict(item, "schluessel", "key") ?: return null
            val subKey = InputText.singleLine(subKeyRaw)
            if (!InputText.isVisible(subKey) || InputText.lengthOf(subKey) > 64) return null
            val demandRaw = optStringStrict(item, "anspruch", "demand") ?: return null
            val demand = parseDemand(demandRaw) ?: return null
            result[subKey] = demand
        }
        return result
    }

    private fun decodeUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }
}

/** A field of a [LearningCard] that changed during a **Lerndatei** sync. */
enum class LearningField { Text, Note, Source, Edition, Topic, Keywords }

/** Field-level diff (`old → new`) shown in the **Lerndatei** sync preview. */
data class LearningFieldChange(val field: LearningField, val old: String, val new: String)

/**
 * Planned update to an existing [card] from [incoming]: field diffs, any subquestions dropped or added, and whether
 * „Neu einplanen“ is pre-selected by [defaultReschedule].
 */
data class LearningCardChange(
    val card: LearningCard,
    val incoming: LearningFileCard,
    val fields: List<LearningFieldChange>,
    val droppedSubquestions: List<String> = emptyList(),
    val addedSubquestions: List<String> = emptyList(),
    val defaultReschedule: Boolean = incoming.reschedule,
)

/**
 * Preview of reconciling a **Lerndatei** against a **Fach** (#200).
 * [missingInFile] lists active cards in the subject that have a `learnKey` not present in the file — never silently
 * deleted; the user may consciously keep, archive, or delete them.
 */
data class LearningSyncPlan(
    val added: List<LearningFileCard>,
    val changed: List<LearningCardChange>,
    val unchanged: Int,
    val missingInFile: List<LearningCard>,
    val newTopics: List<String>,
    val newKeywords: List<String>,
) {
    /** True when there are no cards to add, change, or consciously resolve as missing. */
    val upToDate: Boolean
        get() = added.isEmpty() && changed.isEmpty() && missingInFile.isEmpty()
}

/** Explicit user choice for a card that is no longer present in a new **Lerndatei** version. */
enum class MissingCardAction { Keep, Archive, Delete }

/** Summary returned after applying a **Lerndatei** sync. */
data class LearningSyncApplied(
    val created: Int,
    val changed: Int,
    val rescheduled: Int,
    val archived: Int,
    val deleted: Int,
)
