package de.emilyshub.languages

import de.emilyshub.data.InputText
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * A vocable of a Vokabeldatei (SPEC.md §15, Abgleich; #165), as entry [entry] of it reads: its [key], by which it finds
 * its card again, its `id` if it has one, else its unvocalised writing ([plain]); and the card it makes: its [front],
 * [back], [note], its `wortart`, the name of its [topic], none for no `kategorie`, its Wurzel, [root] (#172), and
 * optionally the relative path of its audio file in the workspace folder, [audio] (e.g. `audio/v0039.mp3`). An empty
 * [note] or [root] leaves a card's as it is.
 */
data class Vocab(
    val entry: Int,
    val key: String,
    val plain: String,
    val front: String,
    val back: String,
    val note: String = "",
    val topic: String? = null,
    val root: String = "",
    val audio: String? = null,
) {
    /** Whether it has an `id`, so that [plain] is a second way to find its card by. */
    val hasId: Boolean get() = key != plain

    /**
     * The note a card had of it before its root had a field of its own (#165): its `wortart` and "Wurzel" with its root,
     * which the first Abgleich since takes out of the note (#172).
     */
    val formerNote: String get() = listOfNotNull(note.ifEmpty { null }, root.ifEmpty { null }?.let { "Wurzel $it" }).joinToString(" · ")
}

/** What reading a Vokabeldatei came to (SPEC.md §15, Abgleich). */
sealed interface VocabFile {
    /**
     * Its [vocabs], the numbers of the entries that do not read as one ([unreadable]), and of those left out as their
     * key stands more than once in it ([duplicate]).
     */
    data class Read(val vocabs: List<Vocab>, val unreadable: List<Int> = emptyList(), val duplicate: List<Int> = emptyList()) : VocabFile

    /** Over [VocabFiles.MAX_BYTES]. */
    data object TooLarge : VocabFile

    /** Over [VocabFiles.MAX_VOCABS] entries. */
    data object TooMany : VocabFile

    /** It is no JSON object with a list `vokabeln`, or cannot be read. */
    data object NotVocabFile : VocabFile

    /** A folder chosen for Abgleich has no `vokabeln.json`. */
    data object MissingInFolder : VocabFile
}

/**
 * Vokabeldateien (SPEC.md §15, Abgleich; #165): a JSON object with a list `vokabeln`, each entry with its
 * `ar_unvokalisiert` and `bedeutung`, optionally an `id`, its `ar_vokalisiert`, `wortart` (the note), `wurzel` (the
 * Wurzel, #172), `kategorie` and `audio` (relative path to an audio file in the folder); all else in it is passed over.
 * Nothing read is cut short: a field too long leaves its entry unread.
 */
object VocabFiles {
    /** The largest file read, in bytes. */
    const val MAX_BYTES = 3 * 1024 * 1024

    /** The most vocables a file may have. */
    const val MAX_VOCABS = 5_000

    /** The name of the file expected in a workspace folder. */
    const val FILE_NAME = "vokabeln.json"

    /** The longest relative audio path accepted. */
    const val AUDIO_PATH_MAX = 200

    /** What a `wurzel` holds for none. */
    private val NO_ROOT = setOf("—", "–", "-")

    /** The vocables of a file of [bytes], or why it is refused. */
    fun read(bytes: ByteArray): VocabFile {
        if (bytes.size > MAX_BYTES) return VocabFile.TooLarge
        val text = utf8Text(bytes)?.takeUnless { '\u0000' in it } ?: return VocabFile.NotVocabFile
        val entries = try {
            (JSONTokener(text).nextValue() as? JSONObject)?.optJSONArray("vokabeln")
        } catch (_: JSONException) {
            null
        } ?: return VocabFile.NotVocabFile
        if (entries.length() > MAX_VOCABS) return VocabFile.TooMany
        val read = mutableListOf<Vocab>()
        val unreadable = mutableListOf<Int>()
        for (index in 0 until entries.length()) {
            val vocab = entries.optJSONObject(index)?.let { vocabOf(index + 1, it) }
            if (vocab == null) unreadable += index + 1 else read += vocab
        }
        val counts = read.groupingBy { InputText.comparable(it.key) }.eachCount()
        val (vocabs, duplicate) = read.partition { counts.getValue(InputText.comparable(it.key)) == 1 }
        return VocabFile.Read(vocabs, unreadable, duplicate.map { it.entry })
    }

    /**
     * Normalises a relative [raw] audio path from `vokabeln.json` (e.g. `audio/v0039.mp3`); none if empty, absolute,
     * too long, or containing traversal (`..`, `.`) or control characters.
     */
    internal fun audioPath(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > AUDIO_PATH_MAX) return null
        if (trimmed.any { it < ' ' || it == '\u007F' }) return null
        val normalized = trimmed.replace('\\', '/')
        if (normalized.startsWith('/') || normalized.endsWith('/')) return null
        val segments = normalized.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." || ':' in it }) return null
        return segments.joinToString("/")
    }

    /** Entry [entry] of a file, [json], as a vocable; none if it lacks what it needs or has a field too long. */
    private fun vocabOf(entry: Int, json: JSONObject): Vocab? {
        val plain = InputText.singleLine(text(json, "ar_unvokalisiert"))
        val id = InputText.singleLine(text(json, "id"))
        val front = InputText.singleLine(text(json, "ar_vokalisiert")).takeIf(InputText::isVisible) ?: plain
        val back = InputText.multiLine(text(json, "bedeutung")).trim()
        val kind = InputText.singleLine(text(json, "wortart"))
        val root = InputText.singleLine(text(json, "wurzel")).takeUnless { it in NO_ROOT }.orEmpty()
        val note = kind.takeIf(InputText::isVisible).orEmpty()
        val topic = InputText.singleLine(text(json, "kategorie")).takeIf(InputText::isVisible)
        val audio = (json.opt("audio") as? String)?.let(::audioPath)
        if (!InputText.isVisible(plain) || InputText.lengthOf(plain) > Card.FRONT_MAX) return null
        if (InputText.lengthOf(id) > Card.FRONT_MAX) return null
        if (topic != null && InputText.lengthOf(topic) > Topic.NAME_MAX) return null
        val ownRoot = root.takeIf(InputText::isVisible).orEmpty()
        if (CardDraft(front, back, note = note, root = ownRoot).problems.isNotEmpty()) return null
        return Vocab(
            entry, key = id.takeIf(InputText::isVisible) ?: plain, plain = plain, front = front, back = back, note = note, topic = topic,
            root = ownRoot, audio = audio,
        )
    }

    /** The field [name] of [json] as text: a text as it is, a number as written; empty for none or anything else. */
    private fun text(json: JSONObject, name: String): String = when (val value = json.opt(name)) {
        is String -> value
        is Number -> value.toString()
        else -> ""
    }
}

/** A field of a card a vocable sets. */
enum class VocabField { Front, Back, Note, Topic, Root, Audio }

/** What a folder Abgleich found for one vocable's audio file. */
sealed interface AudioSync {
    /** No change to audio (or single-file Abgleich without a folder). */
    data object Unchanged : AudioSync

    /** A playable audio file at [path] to import onto a card that has none yet. */
    data class Add(val path: String) : AudioSync

    /** A playable audio file at [path] whose bytes differ from the card's stored audio. */
    data class Replace(val path: String) : AudioSync

    /** The card had audio, and the folder's `vokabeln.json` now sets `audio` to null. */
    data object Remove : AudioSync

    /** The audio path named in `vokabeln.json` was not found in the chosen folder. */
    data object Missing : AudioSync

    /** The audio file found in the folder is too large or not playable audio. */
    data object Unplayable : AudioSync
}

/** That [field] of a card goes from [old] to [new]; a topic by its name, empty for none. */
data class FieldChange(val field: VocabField, val old: String, val new: String)

/**
 * The [card] of the vocable [vocab] as it changes: its [fields], and whether it was made by hand ([handMade]) and is
 * only now linked to its vocable. With no field changing, only the key it knows its vocable by does.
 */
data class VocabChange(val card: Card, val vocab: Vocab, val fields: List<FieldChange>, val handMade: Boolean)

/**
 * What a Vokabeldatei's [vocabs] do to the cards of a language (SPEC.md §15, Abgleich; #165): those with no card of
 * theirs are [added], those whose card differs are [changed], [unchanged] counts the others; those whose front another
 * card has already are [refused]. The topics named that the language does not have yet are [newTopics]. In a folder
 * Abgleich, [addedAudio] counts how many added vocables also bring an audio file, while [missingAudio] and
 * [unplayableAudio] list those whose named audio file could not be taken. No card goes, and nothing planned changes.
 */
data class Reconciliation(
    val added: List<Vocab>,
    val changed: List<VocabChange>,
    val unchanged: Int,
    val refused: List<Vocab>,
    val newTopics: List<String>,
    val addedAudio: Int = 0,
    val missingAudio: List<Vocab> = emptyList(),
    val unplayableAudio: List<Vocab> = emptyList(),
) {
    /** Whether there is nothing to take over. */
    val upToDate: Boolean get() = added.isEmpty() && changed.isEmpty()

    companion object {
        /** Placeholder label for a card's previous audio file in a [FieldChange]. */
        internal const val EXISTING_AUDIO = "Audiodatei"

        /**
         * What [vocabs] do to [cards], of a language with [topics]. A vocable finds its card as [VocabCardMatch] does,
         * a card made by hand too; one refused claims none. A vocable with a root takes it out of a card's note where an Abgleich
         * before put it there ([Vocab.formerNote], #172). A front the vocable would bring that another card has, or one the
         * file has given another vocable already, refuses it. [audio] carries per-entry audio diffs from a folder Abgleich.
         */
        fun of(cards: List<Card>, topics: List<Topic>, vocabs: List<Vocab>, audio: Map<Int, AudioSync> = emptyMap()): Reconciliation {
            val match = VocabCardMatch(cards, vocabs)
            // The fronts taken, each by whom: a card by its id, a vocable added by its entry as a negative number.
            val fronts = cards.associate { InputText.comparable(it.front) to it.id }.toMutableMap()
            val topicNames = topics.associateBy({ InputText.comparable(it.name) }, { it.name })
            val topicById = topics.associateBy { it.id }
            val added = mutableListOf<Vocab>()
            val changed = mutableListOf<VocabChange>()
            val refused = mutableListOf<Vocab>()
            val missingAudio = mutableListOf<Vocab>()
            val unplayableAudio = mutableListOf<Vocab>()
            var addedAudio = 0
            var unchanged = 0
            for (vocab in vocabs) {
                val card = match.cardOf(vocab)
                val owner = card?.id ?: -vocab.entry.toLong()
                val front = InputText.comparable(vocab.front)
                if (fronts[front]?.let { it != owner } == true) {
                    refused += vocab
                    continue
                }
                fronts[front] = owner
                val audioSync = audio[vocab.entry] ?: AudioSync.Unchanged
                if (audioSync == AudioSync.Missing) missingAudio += vocab
                if (audioSync == AudioSync.Unplayable) unplayableAudio += vocab
                if (card == null) {
                    added += vocab
                    if (audioSync is AudioSync.Add) addedAudio++
                    continue
                }
                match.claim(card)
                // The root out of the note a vocable put it in before it had a field of its own (#172).
                val note = when {
                    vocab.note.isNotEmpty() -> vocab.note
                    vocab.root.isNotEmpty() && card.note == vocab.formerNote -> ""
                    else -> card.note
                }
                val oldTopic = card.topicId?.let { topicById[it]?.name }.orEmpty()
                val audioChange = when (audioSync) {
                    is AudioSync.Add -> FieldChange(VocabField.Audio, "", audioSync.path)
                    is AudioSync.Replace -> FieldChange(VocabField.Audio, EXISTING_AUDIO, audioSync.path)
                    AudioSync.Remove -> FieldChange(VocabField.Audio, EXISTING_AUDIO, "")
                    AudioSync.Unchanged, AudioSync.Missing, AudioSync.Unplayable -> null
                }
                val fields = listOfNotNull(
                    FieldChange(VocabField.Front, card.front, vocab.front).takeIf { card.front != vocab.front },
                    FieldChange(VocabField.Back, card.back, vocab.back).takeIf { card.back != vocab.back },
                    FieldChange(VocabField.Note, card.note, note).takeIf { card.note != note },
                    vocab.topic?.let { topicNames[InputText.comparable(it)] ?: it }
                        ?.takeIf { !InputText.readTheSame(it, oldTopic) }
                        ?.let { FieldChange(VocabField.Topic, oldTopic, it) },
                    FieldChange(VocabField.Root, card.root, vocab.root).takeIf { vocab.root.isNotEmpty() && card.root != vocab.root },
                    audioChange,
                )
                val handMadeCard = card.vocabKey == null
                if (fields.isEmpty() && card.vocabKey == vocab.key) unchanged++ else changed += VocabChange(card, vocab, fields, handMadeCard)
            }
            val newTopics = (added.mapNotNull { it.topic } + changed.mapNotNull { change -> change.fields.find { it.field == VocabField.Topic }?.new })
                .filter { InputText.comparable(it) !in topicNames }
                .distinctBy(InputText::comparable)
            return Reconciliation(added, changed, unchanged, refused, newTopics, addedAudio, missingAudio, unplayableAudio)
        }
    }
}

/**
 * Which of [cards] is a vocable's (SPEC.md §15; #165, #173), the one way the Abgleich ([Reconciliation]) and the
 * Lernstand written to the Vokabeldatei ([VocabProgressFiles]) find it: by its key; with an `id` no card knows yet, also
 * by its unvocalised writing, as it was keyed before it had one; else a card made by hand, keyed by nothing, whose
 * front reads without its vowel marks as the vocable's writing either way does; and for a vocable without an `id`, also
 * a keyed card whose key no vocable of [vocabs] names, as when a file no longer carries `id`s or rewrote its
 * unvocalised key. Each card is a vocable's once at most: one [claim]ed is found no more.
 */
class VocabCardMatch(cards: List<Card>, vocabs: List<Vocab> = emptyList()) {
    private val byKey = cards.filter { it.vocabKey != null }.associateBy { InputText.comparable(it.vocabKey!!) }
    private val handMade = cards.filter { it.vocabKey == null }
    private val reservedKeys = buildSet {
        vocabs.forEach { vocab ->
            val key = InputText.comparable(vocab.key)
            add(key)
            if (vocab.hasId && key !in byKey) add(InputText.comparable(vocab.plain))
        }
    }
    private val unreferencedKeyed = cards.filter { card ->
        card.vocabKey != null && InputText.comparable(card.vocabKey) !in reservedKeys
    }
    private val claimedIds = mutableSetOf<Long>()

    /** The ids of the cards [claim]ed so far. */
    val claimed: Set<Long> get() = claimedIds

    /** The card of [vocab] not claimed yet; none without one. */
    fun cardOf(vocab: Vocab): Card? = listOfNotNull(
        byKey[InputText.comparable(vocab.key)],
        byKey[InputText.comparable(vocab.plain)]?.takeIf { vocab.hasId && byKey[InputText.comparable(vocab.key)] == null },
    ).firstOrNull { it.id !in claimedIds }
        ?: handMade.firstOrNull { it.id !in claimedIds && it.isMadeFor(vocab) }
        ?: unreferencedKeyed.takeIf { !vocab.hasId }?.firstOrNull { it.id !in claimedIds && it.isMadeFor(vocab) }

    /** Takes [card] as a vocable's, so that no other finds it. */
    fun claim(card: Card) {
        claimedIds += card.id
    }

    /** Whether this card's front without its vowel marks reads as the writing of [vocab] either way does. */
    private fun Card.isMadeFor(vocab: Vocab): Boolean {
        val front = InputText.searchable(front)
        return front == InputText.searchable(vocab.plain) || front == InputText.searchable(vocab.front)
    }
}

/** What taking over a Vokabeldatei came to: how many cards were [created], how many [changed], and how many audio files were [audioImported]. */
data class VocabsTaken(val created: Int, val changed: Int, val audioImported: Int = 0)
