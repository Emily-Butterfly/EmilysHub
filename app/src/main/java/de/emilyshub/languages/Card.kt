package de.emilyshub.languages

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.emilyshub.data.InputText
import de.emilyshub.learningcore.Subquestion
import de.emilyshub.learningcore.SubquestionPlan
import de.emilyshub.wishes.Wish
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

/**
 * A card of the Vokabeltrainer (SPEC.md §15): of the language [languageId], its [front] in the language, which no other
 * card of it reads the same as, its [back], the translation, and optionally a [transcription], a [note] and a [topicId]
 * of the language's topics, none once that topic is deleted. Asked [bothWays] (#141), it is also asked from its back to
 * its front. Optionally an [example], a sentence in its language with its front in it, which the practice shows (#155;
 * [ExampleSentence]). Made or changed by a Vokabeldatei (#165; [Reconciliation]), the key of its vocable there
 * ([vocabKey]), none for a card made by hand. Optionally its [root], the Wurzel of its word, several of a phrase split
 * by "/" (#172; [Roots]). What FSRS-6 planned for each of its Teilfragen lives in [CardPrompt] (#202). Its language
 * cannot be deleted while it is there.
 */
@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(entity = Language::class, parentColumns = ["id"], childColumns = ["language_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Topic::class, parentColumns = ["id"], childColumns = ["topic_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("language_id"), Index("topic_id")],
)
data class Card(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "language_id") val languageId: Long,
    val front: String,
    val back: String,
    val transcription: String = "",
    val note: String = "",
    @ColumnInfo(name = "topic_id") val topicId: Long? = null,
    @ColumnInfo(name = "both_ways", defaultValue = "0") val bothWays: Boolean = false,
    @ColumnInfo(defaultValue = "") val example: String = "",
    @ColumnInfo(name = "vocab_key") val vocabKey: String? = null,
    @ColumnInfo(defaultValue = "") val root: String = "",
) : Serializable {
    companion object {
        /** The longest a card's front may be, in characters. */
        const val FRONT_MAX = 200

        /** The longest a card's back may be, in characters. */
        const val BACK_MAX = 500

        /** The longest a card's transcription may be, in characters. */
        const val TRANSCRIPTION_MAX = 200

        /** The longest a card's note may be, in characters. */
        const val NOTE_MAX = 500

        /** The longest a card's Beispielsatz may be, in characters (#155). */
        const val EXAMPLE_MAX = 500

        /** The longest a card's Wurzel may be, in characters (#172). */
        const val ROOT_MAX = 100

        /** From how long an interval on a card is "sicher", in days, as Anki calls a card "mature". */
        const val SURE_DAYS = SubquestionPlan.SURE_DAYS

        /**
         * Whether the card `c` is "sicher" ([CardWithPrompts.sure]), as SQL tells it: every Teilfrage of `c` in
         * `card_prompts` has an interval of at least [SURE_DAYS] days, and `c` has at least one Teilfrage.
         */
        const val SURE_SQL =
            "(EXISTS (SELECT 1 FROM card_prompts p WHERE p.card_id = c.id) " +
                "AND NOT EXISTS (SELECT 1 FROM card_prompts p WHERE p.card_id = c.id AND (p.interval IS NULL OR p.interval < $SURE_DAYS)))"
    }
}

/**
 * One scheduled Teilfrage of a [Card] (CONTEXT.md; ADR 0005; #202): for vocab cards, its Hinrichtung ([FRONT],
 * position 0) and, when [Card.bothWays], its Rückrichtung ([BACK], position 1); for future grammar cards, any number of
 * Teilfragen with their own [promptKey] and [position]. Holds the FSRS-6 scheduling state ([SubquestionPlan]). Gone
 * with its card.
 */
@Entity(
    tableName = "card_prompts",
    foreignKeys = [
        ForeignKey(entity = Card::class, parentColumns = ["id"], childColumns = ["card_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["card_id", "prompt_key"], unique = true)],
)
data class CardPrompt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "card_id") val cardId: Long,
    @ColumnInfo(name = "prompt_key") val promptKey: String,
    @ColumnInfo(defaultValue = "0") val position: Int = 0,
    val stability: Double? = null,
    val difficulty: Double? = null,
    @ColumnInfo(name = "first_review") val firstReview: LocalDate? = null,
    @ColumnInfo(name = "last_review") val lastReview: LocalDate? = null,
    val due: LocalDate? = null,
    val interval: Int? = null,
) : Serializable {
    /** This Teilfrage's scheduling state in the shared learning core (#196). */
    val plan: SubquestionPlan
        get() = SubquestionPlan(stability, difficulty, firstReview, lastReview, due, interval)

    /** Whether this Teilfrage is a vocab card's Rückrichtung. */
    val isReverse: Boolean get() = promptKey == BACK

    /** Whether this Teilfrage is a vocab Hin- or Rückrichtung (as opposed to a grammar Teilfrage). */
    val isVocabDirection: Boolean get() = promptKey == FRONT || promptKey == BACK

    /** This Teilfrage with the updated [updated] scheduling plan applied. */
    fun withPlan(updated: SubquestionPlan): CardPrompt = copy(
        stability = updated.stability,
        difficulty = updated.difficulty,
        firstReview = updated.firstReview,
        lastReview = updated.lastReview,
        due = updated.due,
        interval = updated.interval,
    )

    companion object {
        /** Key of a vocab card's Hinrichtung (front → back). */
        const val FRONT = "front"

        /** Key of a vocab card's Rückrichtung (back → front). */
        const val BACK = "back"

        /** The [promptKey] for a vocab direction. */
        fun vocabKey(reverse: Boolean): String = if (reverse) BACK else FRONT

        /** The default [position] for a vocab direction. */
        fun vocabPosition(reverse: Boolean): Int = if (reverse) 1 else 0

        /** Whether [promptKey] names a vocab Hin- or Rückrichtung. */
        fun isVocabKey(promptKey: String): Boolean = promptKey == FRONT || promptKey == BACK

        /** Initial unscheduled Teilfragen for a vocab card with id [cardId]. */
        fun initialFor(cardId: Long, bothWays: Boolean): List<CardPrompt> = listOfNotNull(
            CardPrompt(cardId = cardId, promptKey = FRONT, position = 0),
            CardPrompt(cardId = cardId, promptKey = BACK, position = 1).takeIf { bothWays },
        )
    }
}

/**
 * A [card] together with its scheduled Teilfragen ([subquestions]), read atomically via Room `@Relation` (#202).
 */
data class CardWithPrompts(
    @Embedded val card: Card,
    @Relation(parentColumn = "id", entityColumn = "card_id")
    val subquestions: List<CardPrompt> = CardPrompt.initialFor(card.id, card.bothWays),
) : Serializable {
    val id: Long get() = card.id
    val languageId: Long get() = card.languageId

    /** Its active Teilfragen, in asking order (position, then id): what a day's workload and a topic take. */
    val prompts: List<Prompt>
        get() = subquestions
            .sortedWith(compareBy<CardPrompt>({ it.position }, { it.id }))
            .map { Prompt(card, it) }

    /** The day the next of its Teilfragen is due, none while all are new: what the tab Karten shows. */
    val nextDue: LocalDate? get() = subquestions.mapNotNull { it.due }.minOrNull()

    /** Whether it was never asked one of its Teilfragen: its back may come as a new card although its front is due later. */
    val newAnyWay: Boolean get() = subquestions.any { it.plan.isNew }

    /**
     * Whether it is "sicher" (SPEC.md §15): every Teilfrage's interval planned last is [Card.SURE_DAYS] or longer,
     * [Card.bothWays] in both directions (#141, #202).
     */
    val sure: Boolean get() = subquestions.isNotEmpty() && subquestions.all { it.plan.isSure }

    /** The Teilfrage for [promptKey], or none if absent. */
    fun prompt(promptKey: String): Prompt? =
        subquestions.find { it.promptKey == promptKey }?.let { Prompt(card, it) }

    /** Whether its Rückrichtung was asked already. */
    val reverseAsked: Boolean
        get() = subquestions.any { it.promptKey == CardPrompt.BACK && it.lastReview != null }
}

/** Which Teilfrage of a card is asked, by its [cardId] and [promptKey]. Saved by the practice. */
data class PromptKey(val cardId: Long, val promptKey: String) : Serializable {
    constructor(cardId: Long, reverse: Boolean) : this(cardId, CardPrompt.vocabKey(reverse))

    /** Whether this key identifies the card's Rückrichtung. */
    val reverse: Boolean get() = promptKey == CardPrompt.BACK
}

/**
 * The [card] asked as its Teilfrage [subquestion] (SPEC.md §15; #141, #202): for vocab cards from its front to its
 * back ([CardPrompt.FRONT]), or from its back to its front ([CardPrompt.BACK]), each with what was planned for it alone.
 */
data class Prompt(val card: Card, val subquestion: CardPrompt) : Serializable {
    constructor(card: Card, reverse: Boolean = false) : this(
        card,
        CardPrompt(cardId = card.id, promptKey = CardPrompt.vocabKey(reverse), position = CardPrompt.vocabPosition(reverse)),
    )

    val promptKey: String get() = subquestion.promptKey
    val reverse: Boolean get() = subquestion.isReverse
    val key: PromptKey get() = PromptKey(card.id, subquestion.promptKey)

    /** Its card's id. */
    val id: Long get() = card.id

    /** Its card's front, whichever way it is asked. */
    val front: String get() = card.front

    /** What is asked: the front, or reversed the back. */
    val question: String get() = if (reverse) card.back else card.front

    /** What it answers: the back, or reversed the front. */
    val answer: String get() = if (reverse) card.front else card.back

    val stability: Double? get() = subquestion.stability
    val difficulty: Double? get() = subquestion.difficulty
    val firstReview: LocalDate? get() = subquestion.firstReview
    val lastReview: LocalDate? get() = subquestion.lastReview
    val due: LocalDate? get() = subquestion.due
    val interval: Int? get() = subquestion.interval

    /** This Teilfrage's scheduling state in the shared learning core (#196). */
    val plan: SubquestionPlan get() = subquestion.plan

    /** What FSRS knows of it; none while it is new. */
    val memory: Memory? get() = plan.memory

    /** Whether it was never asked this way. */
    val new: Boolean get() = plan.isNew

    /** Whether it is "sicher" this way. */
    val sure: Boolean get() = plan.isSure

    /** Whether it is due on [today]: asked before and due then or earlier. */
    fun dueOn(today: LocalDate): Boolean = plan.dueOn(today)

    /** This Teilfrage represented in the shared learning core (#196); front and back reveal each other. */
    internal fun toSubquestion(): Subquestion<PromptKey> = Subquestion(
        key = key,
        cardId = id,
        plan = plan,
        conflictKey = VOCAB_CONFLICT,
    )

    /** Its [CardPrompt] with the updated [updated] scheduling plan applied (#196, #202). */
    fun planned(updated: SubquestionPlan): CardPrompt = subquestion.withPlan(updated)

    companion object {
        private const val VOCAB_CONFLICT = "vocab"

        /** The due ones in the order asked: the longest due first, then in the order made, front before back. */
        val BY_DUE: Comparator<Prompt> = compareBy<Prompt>({ it.due }, { it.id }, { it.subquestion.position }, { it.subquestion.id })

        /** The new ones in the order asked: in the order made, front before back. */
        val BY_MADE: Comparator<Prompt> = compareBy<Prompt>({ it.id }, { it.subquestion.position }, { it.subquestion.id })
    }
}

/**
 * One answer to a card's Teilfrage (SPEC.md §15; #202): the card [cardId], which Teilfrage ([promptKey]), when ([at])
 * and what ([grade], of [Rating]); kept so that the parameters can be fitted later and the cards reckoned anew. Shown
 * nowhere. Gone with its card.
 */
@Entity(
    tableName = "card_reviews",
    foreignKeys = [
        ForeignKey(entity = Card::class, parentColumns = ["id"], childColumns = ["card_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("card_id")],
)
data class CardReview(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "card_id") val cardId: Long,
    val at: Instant,
    val grade: Int,
    /** Which Teilfrage of the card was answered: [CardPrompt.FRONT], [CardPrompt.BACK], or a future grammar key (#202). */
    @ColumnInfo(name = "prompt_key", defaultValue = "'front'") val promptKey: String = CardPrompt.FRONT,
    /** Whether that Teilfrage was due when answered (#156), which keeps it in the day's backlog. */
    @ColumnInfo(name = "was_due", defaultValue = "0") val wasDue: Boolean = false,
    /** Whether the day's workload asked it (#156), not a topic or exam practised: which counts against a limit. */
    @ColumnInfo(name = "in_workload", defaultValue = "0") val inWorkload: Boolean = false,
) {
    @Ignore
    constructor(
        id: Long = 0,
        cardId: Long,
        at: Instant,
        grade: Int,
        reverse: Boolean,
        wasDue: Boolean = false,
        inWorkload: Boolean = false,
    ) : this(id, cardId, at, grade, CardPrompt.vocabKey(reverse), wasDue, inWorkload)

    /** Whether this answer was to the card asked from its back (#141). */
    val reverse: Boolean get() = promptKey == CardPrompt.BACK
}

/** What keeps a [CardDraft] from being saved, each shown at its field in the editor. */
enum class CardProblem {
    FrontMissing,
    FrontTooLong,

    /** Another card of the language reads the same: "Diese Karte gibt es schon". */
    FrontTaken,
    BackMissing,
    BackTooLong,
    TranscriptionTooLong,
    NoteTooLong,
    ExampleTooLong,
    RootTooLong,

    /** Its topic is not of its language, or gone: only when saving. */
    TopicNotOffered,
}

/**
 * A card as typed into its editor: [front], [back], [transcription], [note], [topicId], whether it is asked
 * [bothWays] (#141), its Beispielsatz, [example] (#155), and its Wurzel, [root] (#172). Serializable, so the editor
 * keeps it.
 */
data class CardDraft(
    val front: String = "",
    val back: String = "",
    val transcription: String = "",
    val note: String = "",
    val topicId: Long? = null,
    val bothWays: Boolean = false,
    val example: String = "",
    val root: String = "",
) : Serializable {
    /** As it is saved: the front, transcription, example and root on a single line, the back and note cleaned. */
    fun cleaned() = copy(
        front = InputText.singleLine(front),
        back = InputText.multiLine(back).trim(),
        transcription = InputText.singleLine(transcription),
        note = InputText.multiLine(note).trim(),
        example = InputText.singleLine(example),
        root = InputText.singleLine(root),
    )

    /**
     * [card] with what is typed here: its sides, transcription, note, topic, whether asked both ways, its
     * Beispielsatz and its Wurzel.
     */
    fun applyTo(card: Card): Card =
        card.copy(front = front, back = back, transcription = transcription, note = note, topicId = topicId, bothWays = bothWays, example = example, root = root)

    /** With front and back swapped, for a list written the other way round. */
    fun swapped() = copy(front = back, back = front)

    /** What keeps it from being saved, as far as it alone tells; none if it can be. */
    val problems: Set<CardProblem>
        get() = with(cleaned()) {
            buildSet {
                when {
                    !InputText.isVisible(front) -> add(CardProblem.FrontMissing)
                    InputText.lengthOf(front) > Card.FRONT_MAX -> add(CardProblem.FrontTooLong)
                }
                when {
                    !InputText.isVisible(back) -> add(CardProblem.BackMissing)
                    InputText.lengthOf(back) > Card.BACK_MAX -> add(CardProblem.BackTooLong)
                }
                if (InputText.lengthOf(transcription) > Card.TRANSCRIPTION_MAX) add(CardProblem.TranscriptionTooLong)
                if (InputText.lengthOf(note) > Card.NOTE_MAX) add(CardProblem.NoteTooLong)
                if (InputText.lengthOf(example) > Card.EXAMPLE_MAX) add(CardProblem.ExampleTooLong)
                if (InputText.lengthOf(root) > Card.ROOT_MAX) add(CardProblem.RootTooLong)
            }
        }

    companion object {
        /** [card] as its editor opens it. */
        fun of(card: Card) = CardDraft(card.front, card.back, card.transcription, card.note, card.topicId, card.bothWays, card.example, card.root)
    }
}

/**
 * A goal's Karten-Ziel (SPEC.md §6, §15; #106): [count] cards of the language [languageId] "sicher". One a goal at most;
 * gone with its goal, or with its language.
 */
@Entity(
    tableName = "card_goals",
    foreignKeys = [
        ForeignKey(entity = Wish::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Language::class, parentColumns = ["id"], childColumns = ["language_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("language_id")],
)
data class CardGoal(
    @PrimaryKey @ColumnInfo(name = "goal_id") val goalId: Long,
    @ColumnInfo(name = "language_id") val languageId: Long,
    val count: Int,
) {
    companion object {
        /** How many sure cards a Karten-Ziel may ask for. */
        val COUNTS = 1..100_000
    }
}
