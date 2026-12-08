package de.emilyshub.languages

import androidx.room.withTransaction
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.InputText
import de.emilyshub.data.Saving
import de.emilyshub.learningcore.AskedToday as CoreAskedToday
import de.emilyshub.learningcore.MissedSubquestions
import de.emilyshub.learningcore.RoundBalance as CoreRoundBalance
import de.emilyshub.learningcore.RoundCore
import de.emilyshub.learningcore.Subquestion
import de.emilyshub.learningcore.SubquestionWorkload
import de.emilyshub.wishes.GoalWatch
import de.emilyshub.wishes.watchingGoals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.Serializable
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.CoroutineContext

/** What making many cards at once came to: how many were [created], and how many [skipped] as there already. */
data class CardsMade(val created: Int, val skipped: Int)

/** A card on the tab Karten, with its [topic], if it has one, whether it hakt ([stuck], #149), and its Teilfragen ([subquestions]). */
data class CardRow(
    val card: Card,
    val topic: Topic?,
    val stuck: Boolean = false,
    val subquestions: List<CardPrompt> = CardPrompt.initialFor(card.id, card),
) {
    /** The day the next of its Teilfragen is due, none while all are new. */
    val nextDue: LocalDate? get() = CardWithPrompts(card, subquestions).nextDue

    /** Whether any of its Teilfragen was never asked. */
    val newAnyWay: Boolean get() = CardWithPrompts(card, subquestions).newAnyWay

    /** Whether all of its Teilfragen are "sicher". */
    val sure: Boolean get() = CardWithPrompts(card, subquestions).sure

    /**
     * Whether [query] finds it (SPEC.md §15; #107): every word typed in its front, back, transcription, note or
     * Beispielsatz (#155), in whatever case, and Arabic with or without its vowel marks, as the search over all areas
     * compares; while its language shows [roots], also in its Wurzel, with or without separators (#172; [Roots.finds]).
     * Anything for nothing typed.
     */
    fun matches(query: String, roots: Boolean = false): Boolean {
        val words = InputText.searchable(InputText.singleLine(query)).split(' ').filter(String::isNotEmpty)
        val fields = listOf(card.front, card.displayFront, card.back, card.transcription, card.note, card.example) + listOfNotNull(card.root.takeIf { roots })
        val text = InputText.searchable(fields.joinToString(" "))
        return words.all { it in text || (roots && Roots.finds(it, card.root)) }
    }
}

/** How many [cards] a topic has, and how many of them are [sure] (SPEC.md §15; #107). */
data class TopicCards(val cards: Int, val sure: Int) {
    companion object {
        /** What the topics [topicIds] of [counts] come to together, as an exam's topics do. */
        fun sumOf(topicIds: Collection<Long>, counts: Map<Long, TopicCards>): TopicCards {
            val own = topicIds.mapNotNull(counts::get)
            return TopicCards(own.sumOf { it.cards }, own.sumOf { it.sure })
        }
    }
}

/**
 * A language's cards as its evaluation tells them (SPEC.md §15; #107): all of them ([total]), those [sure], those
 * [dueToday], those that hakt ([stuck], #149), how regularly they were [practised] and, unless the language is archived,
 * what is due in the days to come ([preview], #150).
 */
data class CardsSummary(
    val total: Int,
    val sure: Int,
    val dueToday: Int,
    val stuck: Int,
    val practised: Practised,
    val preview: DuePreview?,
)

/**
 * The tab Karten of a language (SPEC.md §15): its [cards] by front, the [topics] of the language to filter them by, by
 * name, how many new cards a day takes ([newPerDay]), how many ways a day's workload asks at most ([dailyLimit], #156)
 * and whether its cards show their Wurzel ([roots], #172).
 */
data class CardsTab(val cards: List<CardRow>, val topics: List<Topic>, val newPerDay: Int, val dailyLimit: Int? = null, val roots: Boolean = false)

/**
 * A language's workload on a day (SPEC.md §15): the cards [remaining], each the way it is asked ([Prompt]), those due
 * first, the longest due first, then the new ones it takes, in the order they were made, each from its front before its
 * back; those asked that day already ([doneToday]); and whether the language is practised for the first time, no card
 * of it asked before that day ([firstTime]). A card asked both ways comes one way a day at most (#141). Under a limit
 * (#156), the due ones beyond it [waiting].
 */
data class Workload(val remaining: List<Prompt>, val doneToday: List<Prompt>, val firstTime: Boolean = false, val waiting: Int = 0) {
    /** Whether nothing of it is open any more. */
    val done: Boolean get() = remaining.isEmpty()

    /** How many of [remaining] are new, a way of a card never asked ([Prompt.new]); each way of a card counts for itself (#143). */
    val newCount: Int get() = remaining.count { it.new }

    /** How many of [remaining] are due, all that are not new (#143). */
    val dueCount: Int get() = remaining.size - newCount

    companion object {
        /**
         * Of [cards], all of one language that takes [newPerDay] new cards a day, the workload on [today]. Both [limit]
         * and [asked] are to be given: none and nothing for all that is due, as the evaluation counts it. With a
         * [limit] (#156), the ways it takes on the day, those it [asked] already counted, each once: the longest due
         * first up to it, and new ones only while nothing due waits beyond it, as far as it reaches.
         */
        fun of(cards: List<CardWithPrompts>, newPerDay: Int, today: LocalDate, limit: Int?, asked: AskedToday, restDay: Boolean = false): Workload {
            val prompts = cards.flatMap { it.prompts }
            val byKey = prompts.associateBy { it.key }
            val core = SubquestionWorkload.of(
                items = prompts.map(Prompt::toSubquestion),
                newPerDay = newPerDay,
                today = today,
                limit = limit,
                asked = CoreAskedToday(asked.inWorkload, asked.wasDue),
                restDay = restDay,
                dueOrder = compareBy<Subquestion<PromptKey>>(
                    { it.plan.due },
                    { it.cardId },
                    { byKey.getValue(it.key).subquestion.position },
                    { byKey.getValue(it.key).subquestion.id },
                ),
                newOrder = compareBy<Subquestion<PromptKey>>(
                    { it.cardId },
                    { byKey.getValue(it.key).subquestion.position },
                    { byKey.getValue(it.key).subquestion.id },
                ),
            )
            return Workload(
                remaining = core.remaining.map { byKey.getValue(it.key) },
                doneToday = core.doneToday.map { byKey.getValue(it.key) },
                firstTime = core.firstTime,
                waiting = core.waiting,
            )
        }

        /**
         * The ways not known today practised (#166): those of [missed] still open, each once, again only after "Nochmal";
         * the others, known since, or in the [round] already, done.
         */
        fun ofMissed(missed: Missed, round: Round): Workload {
            val byKey = missed.cards.associateBy { it.key }
            val core = SubquestionWorkload.ofMissed(
                MissedSubquestions(missed.cards.map(Prompt::toSubquestion), missed.open),
                round.asked,
            )
            return Workload(
                remaining = core.remaining.map { byKey.getValue(it.key) },
                doneToday = core.doneToday.map { byKey.getValue(it.key) },
            )
        }

        /**
         * A topic or an exam practised on [today] (SPEC.md §15; #107, #148): all its [cards] the ways they are asked,
         * in the order [Flashcards.practice] gives them, those asked today or in the [round] already done, so that each comes
         * once, again only after "Nochmal", and a round taken up again goes on where it was; of a card asked both ways,
         * one way a day (#141).
         */
        fun ofSelection(cards: List<Prompt>, round: Round, today: LocalDate): Workload {
            val byKey = cards.associateBy { it.key }
            val core = SubquestionWorkload.ofSelection(cards.map(Prompt::toSubquestion), round.asked, today)
            return Workload(
                remaining = core.remaining.map { byKey.getValue(it.key) },
                doneToday = core.doneToday.map { byKey.getValue(it.key) },
            )
        }
    }
}

/**
 * The ways of a language's cards not known today (SPEC.md §15; #166): [cards], all answered "Nochmal" at some time
 * today, in the order first answered so; of them those whose last answer today is "Nochmal" still, [open]. To practise
 * after the day's workload, once it was left with some of them not known yet.
 */
data class Missed(val cards: List<Prompt>, val open: Set<PromptKey>) {
    companion object {
        /** Of [cards] and the [reviews] given on [today] in [zone], the ways not known today, by language. */
        fun of(cards: List<CardWithPrompts>, reviews: List<CardReview>, today: LocalDate, zone: ZoneId): Map<Long, Missed> {
            val prompts = cards.flatMap { it.prompts }
            val byKey = prompts.associateBy { it.key }
            val core = MissedSubquestions.of(prompts.map(Prompt::toSubquestion), reviews.map(CardReview::toCoreEntry), today, zone)
            return core.items.map { byKey.getValue(it.key) }
                .groupBy { it.card.languageId }
                .mapValues { (_, ways) -> Missed(ways, core.open.filterTo(mutableSetOf()) { key -> ways.any { it.key == key } }) }
        }
    }
}

/**
 * How a round came out (SPEC.md §15; #147): of the ways asked that day, how many were [known] at their first answer of
 * that day, and how many not ([again], "Nochmal"); one known only when asked again in the round counts as "Nochmal".
 */
data class RoundBalance(val known: Int, val again: Int) {
    companion object {
        /** Of the ways [asked], by their first answer on [today] in the log ([reviews]), told in [zone]; one with none there is not counted. */
        fun of(asked: Collection<PromptKey>, reviews: List<CardReview>, today: LocalDate, zone: ZoneId): RoundBalance {
            val core = CoreRoundBalance.of(asked, reviews.map(CardReview::toCoreEntry), today, zone)
            return RoundBalance(known = core.known, again = core.again)
        }
    }
}

/**
 * A language with something still [open] today, by its [id] and [name]: practised next once one is done (SPEC.md §15;
 * #147), and offered by Heute (#158).
 */
data class OpenLanguage(val id: Long, val name: String, val open: Int)

/**
 * An answer given (SPEC.md §15; #145): to the card asked the way [before] has it, as it was planned before, its entry in
 * the log ([reviewId]), and whether it did the day's workload and told so ([didWorkload]); what taking it back needs,
 * kept by the practice as long as it is open.
 */
data class Answered(val before: Prompt, val reviewId: Long, val didWorkload: Boolean = false) : Serializable

/**
 * A round of practice (SPEC.md §15): the cards answered "Nochmal" in it, which come again at its end, in that order
 * ([again]), and all those it [asked], for a topic or an exam practised (SPEC.md §15; #107, #148). Kept by the screen, not saved: left,
 * the round is over, and such a card is due the next day.
 */
data class Round(val again: List<PromptKey> = emptyList(), val asked: List<PromptKey> = emptyList()) : Serializable {
    internal val core: RoundCore<PromptKey> get() = RoundCore(again, asked)

    /** The card to show of [workload], the way it is asked: the next of it, then those answered "Nochmal"; none once all are done. */
    fun current(workload: Workload): Prompt? = core.current(workload.remaining, workload.doneToday, Prompt::key)

    /**
     * Which card of how many the one shown is ("7 von 23"): counting those asked today already, so that a round taken
     * up again goes on where it was, and a card again in the round where it was first.
     */
    fun position(workload: Workload): Pair<Int, Int> = core.position(workload.remaining, workload.doneToday, Prompt::key)

    /** After [prompt] was answered [rating]: "Nochmal" puts it at the end, anything else takes it out. */
    fun answered(prompt: Prompt, rating: Rating): Round = core.answered(prompt.key, rating).let { Round(it.again, it.asked) }
}

/**
 * The Vokabeltrainer of Sprachen (SPEC.md §15): the cards of each language, no two of one reading the same on their
 * front, planned by [Fsrs] in days of the phone's calendar: [clock]'s, in its time zone. Each day a language's workload
 * is what is due and up to its number of new cards; an archived language's cards stay, but are neither asked nor
 * counted. Every answer is kept on its card at once and logged ([CardReview]); the Karten-Ziele of goals follow how
 * many cards are sure, and the answer that does a day's Tagespensum tells so through [workloads], for the routines it does.
 * Cards are made one by one, or many at once from a lesson's note or a text file read through [documents] and kept
 * nowhere (#105). [database] is only called on [io]; writes run to the end once started.
 */
class Flashcards(
    private val database: () -> HubDatabase,
    private val clock: Clock,
    private val documents: LessonDocuments,
    private val io: CoroutineContext = Dispatchers.IO,
    /** The Tagespensum of each language, which an answer or a change may make geschafft. */
    val workloads: Workloads = Workloads(database, clock, io),
    private val cardAudio: CardAudio? = null,
    private val vocabFolderAt: (String) -> VocabFolder = { VocabFolder.Empty },
) {
    private val dao get() = database().cards()
    private val languages get() = database().languages()

    /** Today, by the phone's calendar, the day an answer counts on. */
    private fun today(): LocalDate = clock.instant().atZone(clock.zone).toLocalDate()

    /** The name of the language [languageId], as it changes; empty once it is gone. */
    fun languageName(languageId: Long): Flow<String> = flow {
        emitAll(languages.observeLanguages().map { all -> all.find { it.id == languageId }?.name.orEmpty() })
    }.flowOn(io)

    /** The voice that reads the cards of the language [languageId] aloud (SPEC.md §15; #157), as it changes; none if none is chosen. */
    fun voice(languageId: Long): Flow<String?> = flow {
        emitAll(languages.observeLanguages().map { all -> all.find { it.id == languageId }?.voice })
    }.flowOn(io)

    /** Whether card [cardId] has an imported local audio file, updating as audio changes. */
    fun observeHasAudio(cardId: Long): Flow<Boolean> = cardAudio?.observeHas(cardId) ?: flowOf(false)

    /** Whether any card of the language [languageId] has an imported local audio file. */
    fun observeHasAnyAudio(languageId: Long): Flow<Boolean> {
        val audio = cardAudio ?: return flowOf(false)
        return flow { emitAll(audio.observeHasAny(dao.observeOf(languageId).map { cards -> cards.map { it.id } })) }.flowOn(io)
    }

    /** Plays the imported local audio of card [cardId] at [rate] times usual speed; whether the card had audio. */
    suspend fun playAudio(cardId: Long, rate: Float = 1f): Boolean = cardAudio?.play(cardId, rate) == true

    /** Stops any playing card audio. */
    fun stopAudio() {
        cardAudio?.stop()
    }

    /** Deletes all local card audio files, as after restoring a backup whose card ids may differ. */
    suspend fun clearCardAudio() {
        cardAudio?.clearAll()
    }

    /** Deletes any orphaned local card audio files whose cards no longer exist. */
    suspend fun clearUpCardAudio() = withContext(io + NonCancellable) {
        val audio = cardAudio ?: return@withContext
        audio.clearUp(dao.all().mapTo(mutableSetOf()) { it.id })
    }

    /**
     * The languages not archived that an inbox entry can become a card of (SPEC.md §16; #152), as they change: the one
     * the newest card of them was made for first, the others by name.
     */
    fun cardLanguages(): Flow<List<Language>> = flow {
        val offered = combine(languages.observeLanguages(), dao.observeAll()) { all, cards ->
            val open = all.filterNot { it.archived }
            val ids = open.map { it.id }.toSet()
            val last = cards.filter { it.languageId in ids }.maxByOrNull { it.id }?.languageId
            open.sortedWith(compareBy<Language> { it.id != last }.then(compareBy(InputText.byName) { it.name }))
        }
        emitAll(offered)
    }.flowOn(io)

    /**
     * How the language [languageId] asks its cards (SPEC.md §15; #153), as it changes: whether the answer is typed
     * rather than uncovered, the language a keyboard is asked for to type in it, when its side is asked without
     * its vowel marks (#154, #174), and whether it is listened to, with its voice and its rate "Langsamer" (#175);
     * uncovered, with the marks, read, once it is gone.
     */
    fun answering(languageId: Long): Flow<Answering> = flow {
        emitAll(
            languages.observeLanguages().map { all ->
                all.find { it.id == languageId }?.let {
                    Answering(
                        it.typedAnswers, Language.keyboardLocale(it.name), it.vowelMarksHidden,
                        listening = it.listening, voice = it.voice, slowerPercent = Listening.slower(it.slowerPercent),
                        listeningTarget = it.listeningTarget, listeningStrictMarks = it.listeningStrictMarks,
                    )
                } ?: Answering()
            }.distinctUntilChanged(),
        )
    }.flowOn(io)

    /** Whether the practice of the language [languageId] is the Hör-Abfrage (#175), or reads again. */
    suspend fun setListening(languageId: Long, listening: Boolean) = write { languages.setListening(languageId, listening) }

    /** The rate "Langsamer" reads the cards of the language [languageId] at in the Hör-Abfrage, in percent (#175), as [Listening.slower] has it. */
    suspend fun setSlowerPercent(languageId: Long, percent: Int) = write { languages.setSlowerPercent(languageId, Listening.slower(percent)) }

    /**
     * Whether the Hör-Abfrage of [languageId] asks for the heard target language typed ([target]) instead of the
     * German meaning, and whether vowel marks & Shadda count strictly ([strictMarks]) when doing so (#203).
     */
    suspend fun setListeningInput(languageId: Long, target: Boolean, strictMarks: Boolean = false) =
        write { languages.setListeningInput(languageId, target, if (target) strictMarks else false) }

    /** When the practice of the language [languageId] asks its side without its vowel marks (#154, #174). */
    suspend fun setVowelMarksHidden(languageId: Long, hidden: VowelMarksHidden) = write { languages.setVowelMarksHidden(languageId, hidden) }

    /** Whether the cards of the language [languageId] show their Wurzel (SPEC.md §15; #172), as it changes; not once it is gone. */
    fun rootsShown(languageId: Long): Flow<Boolean> = flow {
        emitAll(languages.observeLanguages().map { all -> all.find { it.id == languageId }?.rootsShown == true }.distinctUntilChanged())
    }.flowOn(io)

    /** Whether the cards of the language [languageId] show their Wurzel (#172), chosen in the menu of the tab Karten. */
    suspend fun setRootsShown(languageId: Long, shown: Boolean) = write { languages.setShowRoots(languageId, shown) }

    /**
     * The Wortfamilie of the Wurzel [root] in the language [languageId] (SPEC.md §15; #172), the card [except] aside, as
     * it changes: [Roots.family]; none while the language does not show roots.
     */
    fun family(languageId: Long, root: String, except: Long?): Flow<List<Card>> = flow {
        val family = combine(languages.observeLanguages(), dao.observeOf(languageId)) { all, cards ->
            if (all.find { it.id == languageId }?.rootsShown != true) emptyList() else Roots.family(root, languageId, except, cards)
        }
        emitAll(family.distinctUntilChanged())
    }.flowOn(io)

    /** Whether the practice of the language [languageId] asks for the answer typed rather than uncovered (#153). */
    suspend fun setTypedAnswers(languageId: Long, typed: Boolean) = write { languages.setTypedAnswers(languageId, typed) }

    /** The tab Karten of the language [languageId], as it changes; none once it is gone. */
    fun tab(languageId: Long): Flow<CardsTab?> = flow {
        val tab = combine(
            languages.observeLanguages(), dao.observeWithPromptsOf(languageId), languages.observeTopics(), dao.observeReviewsOf(languageId),
        ) { all, cards, topics, reviews ->
            val language = all.find { it.id == languageId } ?: return@combine null
            val own = topics.filter { it.languageId == languageId }
            val byId = own.associateBy { it.id }
            val stuck = Stuck.cards(reviews)
            CardsTab(
                cards = cards.sortedWith(compareBy(InputText.byName) { it.card.displayFront }).map {
                    CardRow(it.card, it.card.topicId?.let(byId::get), it.id in stuck, it.subquestions)
                },
                topics = own.sortedWith(compareBy(InputText.byName) { it.name }),
                newPerDay = language.newCardsPerDay,
                dailyLimit = language.dailyLimit,
                roots = language.rootsShown,
            )
        }
        emitAll(tab)
    }.flowOn(io)

    /**
     * How many cards of each topic of the language [languageId] there are, and how many are sure, by topic (SPEC.md
     * §15; #107).
     */
    fun topicCounts(languageId: Long): Flow<Map<Long, TopicCards>> = flow {
        emitAll(
            dao.observeWithPromptsOf(languageId).map { cards ->
                cards.filter { it.card.topicId != null }.groupBy { checkNotNull(it.card.topicId) }
                    .mapValues { (_, own) -> TopicCards(own.size, own.count { it.sure }) }
            },
        )
    }.flowOn(io)

    /**
     * All the cards of [selection] to practise on [today] (SPEC.md §15): of a topic (#107), or of all the topics of an
     * exam (#148), done or not, of an exam taken or not, each the ways it is asked (#141): those due first, the longest
     * due first, then the new ones in the order made, then the others, the soonest due first. None once the topic or
     * exam is gone or its language archived.
     */
    fun practice(selection: CardSelection, today: LocalDate): Flow<List<Prompt>?> = flow {
        val practice = combine(
            languages.observeTopics(),
            languages.observeExams(),
            languages.observeLanguages(),
            dao.observeAllWithPrompts(),
        ) { topics, exams, all, cards ->
            val (languageId, topicIds) = when (selection) {
                is CardSelection.OfTopic -> topics.find { it.id == selection.topicId }?.let { it.languageId to setOf(it.id) }
                is CardSelection.OfExam -> exams.find { it.id == selection.examId }
                    ?.let { exam -> exam.languageId to topics.filter { it.examId == exam.id }.map { it.id }.toSet() }
                // Practised from [missed], which knows the answers of the day.
                CardSelection.Missed -> null
            } ?: return@combine null
            all.find { it.id == languageId }?.takeIf { !it.archived } ?: return@combine null
            val own = cards.filter { it.card.topicId in topicIds }.flatMap { it.prompts }
            val (due, notDue) = own.partition { it.dueOn(today) }
            val (new, later) = notDue.partition { it.new }
            due.sortedWith(Prompt.BY_DUE) + new.sortedWith(Prompt.BY_MADE) + later.sortedWith(Prompt.BY_DUE)
        }
        emitAll(practice)
    }.flowOn(io)

    /**
     * The ways not known on [today] (SPEC.md §15; #166) of each language not archived that has any, as they change:
     * answered "Nochmal" today, and of them those not known since.
     */
    fun missed(today: LocalDate): Flow<Map<Long, Missed>> = flow {
        val since = today.atStartOfDay(clock.zone).toInstant()
        val missed = combine(languages.observeLanguages(), dao.observeAllWithPrompts(), dao.observeReviewsSince(since)) { all, cards, reviews ->
            val open = all.filterNot { it.archived }.map { it.id }.toSet()
            Missed.of(cards.filter { it.languageId in open }, reviews, today, clock.zone)
        }
        emitAll(missed.distinctUntilChanged())
    }.flowOn(io)

    /**
     * The cards of the language [languageId] as its evaluation counts them on [today] (SPEC.md §15; #107), with how
     * regularly they were practised and what is due in the days to come (#150), as they change.
     */
    fun summary(languageId: Long, today: LocalDate): Flow<CardsSummary> = flow {
        val summary = combine(languages.observeLanguages(), dao.observeWithPromptsOf(languageId), dao.observeReviewsOf(languageId)) { all, cards, reviews ->
            val language = all.find { it.id == languageId }
            val newPerDay = language?.newCardsPerDay ?: Language.NEW_CARDS_DEFAULT
            CardsSummary(
                total = cards.size,
                sure = cards.count { it.sure },
                // The evaluation counts all that is due, beyond any limit (SPEC.md §15).
                dueToday = Workload.of(cards, newPerDay, today, limit = null, asked = AskedToday()).remaining.size,
                stuck = Stuck.cards(reviews).size,
                practised = Practised.of(reviews, today, clock.zone),
                preview = DuePreview.of(cards, today).takeIf { language?.archived != true },
            )
        }
        emitAll(summary)
    }.flowOn(io)

    /** Whether the card [cardId] hakt (SPEC.md §15; #149), for its editor to say so. */
    suspend fun stuck(cardId: Long): Boolean = withContext(io) { Stuck.cards(dao.reviewsOf(cardId)).isNotEmpty() }

    /**
     * How the ways [asked] came out on [today], from the log (SPEC.md §15; #147): each by its first answer of the day,
     * the day the practice shows.
     */
    suspend fun balance(asked: Collection<PromptKey>, today: LocalDate): RoundBalance = withContext(io) {
        val reviews = asked.map { it.cardId }.distinct().flatMap { dao.reviewsOf(it) }
        RoundBalance.of(asked, reviews, today, clock.zone)
    }

    /** A new card of the language [languageId], as [draft] has it; refused, with nothing saved, for its problems. */
    suspend fun create(languageId: Long, draft: CardDraft): Saving<CardProblem> = write {
        database().withTransaction {
            val clean = draft.cleaned()
            val problems = problemsOf(languageId, clean, except = null)
            if (problems.isNotEmpty()) return@withTransaction Saving.Refused(problems)
            Saving.Saved(dao.insert(clean.applyTo(Card(languageId = languageId, front = "", back = "")), orderExample = clean.orderExample))
        }
    }

    /**
     * Changes the card [id] to what [draft] has, what was planned for it staying; refused as [create] is. No longer
     * asked both ways, what was planned and logged for its back is gone (#141); as that changes whether it is sure and
     * what the day's workload holds, the Karten-Ziele follow, and a workload done by it tells so: of any language, as
     * a backlog changed shares the overall limit out anew (#156).
     */
    suspend fun save(id: Long, draft: CardDraft): Saving<CardProblem> = changingWorkloads {
        val today = today()
        database().withTransaction {
            val saved = dao.card(id) ?: return@withTransaction Saving.Saved(id)
            val clean = draft.cleaned()
            val problems = problemsOf(saved.languageId, clean, except = id)
            if (problems.isNotEmpty()) return@withTransaction Saving.Refused(problems)
            val updated = clean.applyTo(saved)
            database().watchingGoals(today) { watch ->
                watchGoalsOf(saved.languageId, watch)
                dao.update(updated)
                syncPrompts(id, saved, updated, orderExample = clean.orderExample)
            }
            Saving.Saved(id)
        }
    }

    /** Reconciles `card_prompts` for card [cardId] from [oldCard] to [newCard], preserving FSRS plans on kept keys. */
    private suspend fun syncPrompts(cardId: Long, oldCard: Card, newCard: Card, orderExample: Boolean = false) {
        val desired = CardPrompt.initialFor(cardId, newCard, orderExample = orderExample)
        val desiredByKey = desired.associateBy { it.promptKey }
        val existing = dao.promptsOf(cardId)
        val existingByKey = existing.associateBy { it.promptKey }
        for (prompt in existing) {
            if (prompt.promptKey !in desiredByKey) {
                dao.deletePrompt(cardId, prompt.promptKey)
                if (prompt.promptKey == CardPrompt.BACK && oldCard.kind == CardKind.Vocab) {
                    dao.deleteReverseReviews(cardId)
                }
            }
        }
        for (target in desired) {
            val current = existingByKey[target.promptKey]
            if (current == null) {
                dao.insertPrompt(target)
            } else if (current.position != target.position) {
                dao.updatePrompt(current.copy(position = target.position))
            }
        }
    }

    /**
     * Of [drafts] to make as cards of the language [languageId], in their order, whether each is taken: its front reads
     * as that of a card of the language, or of one before it among them.
     */
    suspend fun taken(languageId: Long, drafts: List<CardDraft>): List<Boolean> = withContext(io) { takenNow(languageId, drafts) }

    /**
     * Whether another card of the language [languageId] than [except] has a front reading as [front] does, as saving
     * would refuse it ("Diese Karte gibt es schon"): what the editor tells while the front is typed. Nothing typed is
     * taken by none.
     */
    suspend fun frontTaken(languageId: Long, front: String, except: Long?): Boolean = withContext(io) {
        val clean = InputText.singleLine(front)
        InputText.isVisible(clean) && dao.of(languageId).any { it.id != except && InputText.readTheSame(it.front, clean) }
    }

    /** [taken], on the thread it is called on, as a transaction needs it. */
    private suspend fun takenNow(languageId: Long, drafts: List<CardDraft>): List<Boolean> {
        val fronts = dao.of(languageId).map { InputText.comparable(it.front) }.toMutableSet()
        return drafts.map { !fronts.add(InputText.comparable(it.cleaned().front)) }
    }

    /**
     * Makes [drafts] cards of the language [languageId], new ones, all with the topic [topicId] if it is of the
     * language, else with none, and all asked [bothWays] or not (#141); those [taken] are skipped and counted. All at
     * once or, should one of them not be fit to save, none.
     */
    suspend fun createAll(languageId: Long, drafts: List<CardDraft>, topicId: Long?, bothWays: Boolean = false): CardsMade = write {
        val clean = drafts.map { it.cleaned().copy(bothWays = bothWays) }
        if (clean.any { it.problems.isNotEmpty() }) return@write CardsMade(created = 0, skipped = 0)
        database().withTransaction {
            val topic = topicId?.takeIf { languages.topic(it)?.languageId == languageId }
            val taken = takenNow(languageId, clean)
            val made = clean.filterIndexed { i, _ -> !taken[i] }
            made.forEach { dao.insert(it.copy(topicId = topic).applyTo(Card(languageId = languageId, front = "", back = ""))) }
            CardsMade(created = made.size, skipped = clean.size - made.size)
        }
    }

    /** The cards of the text file at [address], picked in Android's file dialog: read, never kept. */
    suspend fun readFile(address: String): CardFile = withContext(io) {
        val picked = documents.read(address, CardImport.FILE_MAX_BYTES + 1) ?: return@withContext CardFile.NotText
        CardImport.fromFile(picked.bytes)
    }

    /** Whether the language [languageId] has answers in its Protokoll, so that there is something to export (#178). */
    suspend fun hasReviews(languageId: Long): Boolean = withContext(io) { dao.reviewsOfLanguage(languageId).isNotEmpty() }

    /**
     * Writes the Protokoll of the language [languageId] to the file at [address], picked in Android's save dialog
     * (SPEC.md §15; #178), as [ReviewLogExport] has it: only the answers to its cards. Nothing is kept; with nothing to
     * write, or failing, that file is deleted again.
     */
    suspend fun exportReviews(languageId: Long, address: String): ReviewLogSaving = withContext(io + NonCancellable) {
        val reviews = dao.reviewsOfLanguage(languageId)
        if (reviews.isEmpty()) {
            documents.discard(address)
            return@withContext ReviewLogSaving.Empty
        }
        val name = languages.language(languageId)?.name.orEmpty()
        val promptIds = dao.promptsOfLanguage(languageId).associate { PromptKey(it.cardId, it.promptKey) to it.id }
        val file = ReviewLogExport.of(name, reviews, clock.instant(), clock.zone, promptIds)
        if (documents.write(address, file.toByteArray())) {
            ReviewLogSaving.Saved(reviews.size)
        } else {
            documents.discard(address)
            ReviewLogSaving.Failed
        }
    }

    /**
     * The Vokabeldatei at [address], picked in Android's file dialog, as a new Fassung with the Lernstand of the cards
     * of the language [languageId] written into it (SPEC.md §15, Abgleich; #173), as [VocabProgressFiles] has it. The
     * file picked is only read.
     */
    suspend fun vocabProgress(languageId: Long, address: String): ProgressFile = withContext(io) {
        val picked = documents.read(address, VocabFiles.MAX_BYTES + 1) ?: return@withContext ProgressFile.Refused(VocabFile.NotVocabFile)
        VocabProgressFiles.write(picked.bytes, dao.withPromptsOf(languageId), dao.reviewsOfLanguage(languageId))
    }

    /**
     * Writes [written], a Vokabeldatei with the Lernstand, to the file at [address], picked in Android's save dialog
     * (#173); whether it worked. Failing, that file is deleted again.
     */
    suspend fun saveVocabProgress(address: String, written: ProgressFile.Written): Boolean = withContext(io + NonCancellable) {
        documents.write(address, written.text.toByteArray()).also { saved -> if (!saved) documents.discard(address) }
    }

    /** The Vokabeldatei at [address], picked in Android's file dialog (#165): read, never kept. */
    suspend fun readVocabFile(address: String): VocabFile = withContext(io) {
        val picked = documents.read(address, VocabFiles.MAX_BYTES + 1) ?: return@withContext VocabFile.NotVocabFile
        VocabFiles.read(picked.bytes)
    }

    /**
     * Reads `vokabeln.json` from the workspace folder at [folderAddress], picked in Android's folder dialog: the
     * VocabFile read, or [VocabFile.MissingInFolder] if no `vokabeln.json` lies in the folder.
     */
    suspend fun readVocabFolder(folderAddress: String): VocabFile = withContext(io) {
        val bytes = vocabFolderAt(folderAddress).read(VocabFiles.FILE_NAME, VocabFiles.MAX_BYTES + 1)
            ?: return@withContext VocabFile.MissingInFolder
        VocabFiles.read(bytes)
    }

    /**
     * What [vocabs] would do to the cards of the language [languageId] as they are now (#165). With a [folderAddress],
     * also checks the audio files named in `vokabeln.json` against the folder and each card's stored local audio.
     */
    suspend fun reconciliation(languageId: Long, vocabs: List<Vocab>, folderAddress: String? = null): Reconciliation = withContext(io) {
        val cards = dao.of(languageId)
        val topics = languages.topicsOf(languageId)
        val audio = if (folderAddress != null && cardAudio != null) {
            evaluateAudio(cards, vocabs, vocabFolderAt(folderAddress), cardAudio)
        } else {
            emptyMap()
        }
        Reconciliation.of(cards, topics, vocabs, audio)
    }

    /**
     * Takes [vocabs] over into the cards of the language [languageId] (SPEC.md §15, Abgleich; #165), as
     * [Reconciliation] tells it on the cards as they are then: the topics they name that it lacks are made, the
     * vocables added become new cards, asked [bothWays] or not, but those of the entries [leftOut], and the cards
     * changed take their vocable's front, back, note, topic, Wurzel and key, all else on them staying. With a
     * [folderAddress], playable audio files named in `vokabeln.json` are imported locally (encrypted) onto their cards,
     * updated where changed, and removed where `audio` is null; a single-file Abgleich leaves stored audio untouched.
     * No card goes. All at once. A file with roots has the language show them, unless "Wurzeln" was chosen for it by hand (#172).
     */
    suspend fun takeOver(
        languageId: Long,
        vocabs: List<Vocab>,
        leftOut: Set<Int>,
        bothWays: Boolean,
        folderAddress: String? = null,
    ): VocabsTaken = write {
        val folder = folderAddress?.takeIf { cardAudio != null }?.let(vocabFolderAt)
        val audio = if (folder != null && cardAudio != null) {
            evaluateAudio(dao.of(languageId), vocabs, folder, cardAudio)
        } else {
            emptyMap()
        }
        val addedPairs = mutableListOf<Pair<Long, Vocab>>()
        val changedPairs = mutableListOf<Pair<Long, VocabChange>>()
        database().withTransaction {
            val plan = Reconciliation.of(dao.of(languageId), languages.topicsOf(languageId), vocabs, audio)
            // A topic named is made once a card takes it, so that one left out makes none.
            val topicIds = languages.topicsOf(languageId).associate { InputText.comparable(it.name) to it.id }.toMutableMap()
            suspend fun topicOf(name: String?): Long? = name?.let {
                topicIds.getOrPut(InputText.comparable(it)) { languages.insertTopic(Topic(languageId = languageId, name = it)) }
            }
            val added = plan.added.filter { it.entry !in leftOut }
            added.forEach { vocab ->
                val draft = CardDraft(
                    front = vocab.front,
                    back = vocab.back,
                    note = vocab.note,
                    topicId = topicOf(vocab.topic),
                    bothWays = if (vocab.kind == CardKind.Cloze) false else bothWays,
                    root = vocab.root,
                    kind = vocab.kind,
                    strictMarks = vocab.strictMarks,
                    answerChips = vocab.answerChips,
                )
                val id = dao.insert(draft.applyTo(Card(languageId = languageId, front = "", back = "")).copy(vocabKey = vocab.key))
                addedPairs += id to vocab
            }
            plan.changed.forEach { change ->
                val vocab = change.vocab
                val card = change.card
                fun changed(field: VocabField, old: String) = change.fields.find { it.field == field }?.new ?: old
                val updated = card.copy(
                    front = vocab.front,
                    back = vocab.back,
                    note = changed(VocabField.Note, card.note),
                    topicId = topicOf(vocab.topic) ?: card.topicId,
                    vocabKey = vocab.key,
                    root = changed(VocabField.Root, card.root),
                    kind = vocab.kind,
                    bothWays = if (vocab.kind == CardKind.Cloze) false else card.bothWays,
                    strictMarks = if (vocab.kind == CardKind.Cloze) vocab.strictMarks else card.strictMarks,
                    answerChips = if (vocab.kind == CardKind.Cloze) vocab.answerChips else card.answerChips,
                )
                dao.update(updated)
                if (card.kind != updated.kind || updated.kind == CardKind.Cloze) {
                    val hadOrder = dao.promptsOf(card.id).any { it.promptKey == CardPrompt.ORDER }
                    syncPrompts(card.id, card, updated, orderExample = hadOrder)
                }
                changedPairs += card.id to change
            }
            // A file with roots has them shown (#172), also once "Wurzeln" was turned off by hand.
            if (vocabs.any { it.root.isNotEmpty() }) languages.setShowRoots(languageId, true)
        }
        var audioImported = 0
        if (folder != null && cardAudio != null) {
            for ((cardId, vocab) in addedPairs) {
                val sync = audio[vocab.entry]
                if (sync is AudioSync.Add) {
                    val bytes = folder.read(sync.path, CardAudio.MAX_BYTES + 1)
                    if (bytes != null && cardAudio.isPlayable(bytes)) {
                        cardAudio.save(cardId, bytes)
                        audioImported++
                    }
                }
            }
            for ((cardId, change) in changedPairs) {
                when (val sync = audio[change.vocab.entry]) {
                    is AudioSync.Add, is AudioSync.Replace -> {
                        val path = if (sync is AudioSync.Add) sync.path else (sync as AudioSync.Replace).path
                        val bytes = folder.read(path, CardAudio.MAX_BYTES + 1)
                        if (bytes != null && cardAudio.isPlayable(bytes)) {
                            cardAudio.save(cardId, bytes)
                            audioImported++
                        }
                    }
                    AudioSync.Remove -> cardAudio.delete(cardId)
                    else -> Unit
                }
            }
        }
        VocabsTaken(created = addedPairs.size, changed = changedPairs.size, audioImported = audioImported)
    }

    /** Evaluates each non-refused vocable's audio path against [folder] and [audio], reading one file at a time. */
    private suspend fun evaluateAudio(
        cards: List<Card>,
        vocabs: List<Vocab>,
        folder: VocabFolder,
        audio: CardAudio,
    ): Map<Int, AudioSync> {
        val match = VocabCardMatch(cards, vocabs)
        val fronts = cards.associate { InputText.comparable(it.front) to it.id }.toMutableMap()
        val result = mutableMapOf<Int, AudioSync>()
        for (vocab in vocabs) {
            val card = match.cardOf(vocab)
            val owner = card?.id ?: -vocab.entry.toLong()
            val front = InputText.comparable(vocab.front)
            if (fronts[front]?.let { it != owner } == true) continue
            fronts[front] = owner
            if (card != null) match.claim(card)
            val path = vocab.audio
            if (path == null) {
                result[vocab.entry] = if (card != null && audio.has(card.id)) AudioSync.Remove else AudioSync.Unchanged
                continue
            }
            val bytes = folder.read(path, CardAudio.MAX_BYTES + 1)
            if (bytes == null) {
                result[vocab.entry] = AudioSync.Missing
                continue
            }
            if (bytes.size > CardAudio.MAX_BYTES) {
                result[vocab.entry] = AudioSync.Unplayable
                continue
            }
            val existing = card?.let { audio.read(it.id) }
            if (existing != null && existing.contentEquals(bytes)) {
                result[vocab.entry] = AudioSync.Unchanged
                continue
            }
            if (!audio.isPlayable(bytes)) {
                result[vocab.entry] = AudioSync.Unplayable
                continue
            }
            result[vocab.entry] = if (existing != null) AudioSync.Replace(path) else AudioSync.Add(path)
        }
        return result
    }

    /** The card [id] as it is saved; none once it is gone. */
    suspend fun card(id: Long): Card? = withContext(io) { dao.card(id) }

    /** Card [id] together with its scheduled Teilfragen (#204). */
    suspend fun cardWithPrompts(id: Long): CardWithPrompts? = withContext(io) { dao.cardWithPrompts(id) }

    /** Whether the card [cardId] was asked from its back already (#141, #202). */
    suspend fun reverseAsked(cardId: Long): Boolean = withContext(io) { dao.cardWithPrompts(cardId)?.reverseAsked == true }

    /**
     * Deletes the card [id], and the answers to it, as well as any local audio file imported for it. The screen asks
     * first. A workload done by it tells so, of any language, as its backlog shares the overall limit out (#156).
     */
    suspend fun delete(id: Long) = changingWorkloads {
        database().withTransaction {
            val card = dao.card(id) ?: return@withTransaction
            database().watchingGoals(today()) { watch ->
                watchGoalsOf(card.languageId, watch)
                dao.delete(id)
            }
        }
        cardAudio?.delete(id)
    }

    /**
     * How many ways of the cards of the language [languageId] a day's workload asks at most (#156), kept within
     * [DailyLimits.PER_LANGUAGE]; none for no limit. A workload done by it tells so, as by an answer.
     */
    suspend fun setDailyLimit(languageId: Long, limit: Int?) = changingWorkloads {
        languages.setDailyLimit(languageId, limit?.coerceIn(DailyLimits.PER_LANGUAGE))
    }

    /** The overall limit (#156), as it changes; none for no limit. */
    fun overallLimit(): Flow<Int?> = flow { emitAll(dao.observeSettings().map { it?.dailyLimit }) }.flowOn(io)

    /**
     * How many ways of the cards of all languages together the day's workloads ask at most (#156), kept within
     * [DailyLimits.OVERALL]; none for no limit. Workloads done by it tell so.
     */
    suspend fun setOverallLimit(limit: Int?) = changingWorkloads {
        dao.setSettings(CardSettings(dailyLimit = limit?.coerceIn(DailyLimits.OVERALL)))
    }

    /** Does [change], to the end once started, as the Tagespensen see it: one it makes geschafft is told so. */
    private suspend fun <T> changingWorkloads(change: suspend () -> T): T = write { workloads.changing(today(), change) }

    /** How many new cards a day the language [languageId] takes, kept within [Language.NEW_CARDS]. */
    suspend fun setNewPerDay(languageId: Long, count: Int) = write {
        languages.setNewCardsPerDay(languageId, count.coerceIn(Language.NEW_CARDS))
    }

    /**
     * The card [cardId] answered [rating] now: planned anew by [Fsrs], from the days since it was last asked; "Nochmal"
     * makes it due the next day, as it comes again in the round only. Kept at once, and logged. A new one asked in a
     * topic practised (not [countsAsNew]) leaves the new cards of the day as they were. [reverse] / [promptKey] selects
     * which Teilfrage is answered (#141, #202); nothing if absent. What it was before, to take it back ([takeBack]);
     * none if nothing was answered. The answer that does the day's Tagespensum tells so ([Workloads.doneBy]); the
     * routines take it once a day, also after an answer taken back and given again (#145).
     */
    suspend fun answer(
        cardId: Long,
        rating: Rating,
        countsAsNew: Boolean = true,
        reverse: Boolean = false,
        promptKey: String = CardPrompt.vocabKey(reverse),
    ): Answered? = write {
        val today = today()
        val key = PromptKey(cardId, promptKey)
        val languageOf = dao.card(cardId)?.languageId ?: return@write null
        val ofWorkload = workloads.asks(languageOf, key, today)
        val answered = database().withTransaction {
            val prompt = dao.cardWithPrompts(cardId)?.prompt(promptKey) ?: return@withTransaction null
            val card = prompt.card
            val updatedPlan = prompt.plan.answered(rating, today, countsAsNew = countsAsNew)
            database().watchingGoals(today) { watch ->
                // How sure its cards are may reach a Karten-Ziel, or fall below it again (#106).
                watchGoalsOf(card.languageId, watch)
                dao.updatePrompt(prompt.planned(updatedPlan))
            }
            val review = CardReview(
                cardId = cardId,
                at = clock.instant(),
                grade = rating.grade,
                promptKey = promptKey,
                // Kept in the day's backlog, and counted against a limit only as the day's workload asked it (#156).
                wasDue = prompt.dueOn(today),
                inWorkload = countsAsNew && ofWorkload,
            )
            Answered(prompt, dao.insert(review))
        } ?: return@write null
        answered.copy(didWorkload = workloads.doneBy(answered.before.card.languageId, ofWorkload, today))
    }

    /**
     * Takes back the [answer] given (SPEC.md §15; #145): its Teilfrage planned as it was before, all other Teilfragen
     * and fields as they are, and its entry in the log deleted; Karten-Ziele follow. A routine the answer did stays done.
     * Nothing once the card is gone; its Teilfrage gone, only the entry goes.
     */
    suspend fun takeBack(answer: Answered) = write {
        database().withTransaction {
            val card = dao.cardWithPrompts(answer.before.id) ?: return@withTransaction
            val existing = card.subquestions.find { it.promptKey == answer.before.promptKey }
            if (existing != null) {
                database().watchingGoals(today()) { watch ->
                    watchGoalsOf(card.languageId, watch)
                    dao.updatePrompt(existing.withPlan(answer.before.plan))
                }
            }
            dao.deleteReview(answer.reviewId)
        }
    }

    /** Names the Karten-Ziele on the cards of the language [languageId] to [watch], as how sure they are may change. */
    private suspend fun watchGoalsOf(languageId: Long, watch: GoalWatch) =
        dao.goalsOf(languageId).forEach { watch.cardGoal(it.goalId) }

    /**
     * The interval in days each answer to [prompt] would give now, as each button shows it and [answer] then plans it.
     */
    fun intervals(prompt: Prompt): Map<Rating, Int> = prompt.plan.intervals(today())

    /** What keeps [draft] from being saved as a card of the language [languageId], the card [except] aside. */
    private suspend fun problemsOf(languageId: Long, draft: CardDraft, except: Long?): Set<CardProblem> = buildSet {
        addAll(draft.problems)
        if (dao.of(languageId).any { it.id != except && InputText.readTheSame(it.front, draft.front) }) add(CardProblem.FrontTaken)
        val topicId = draft.topicId
        if (topicId != null && languages.topic(topicId)?.languageId != languageId) add(CardProblem.TopicNotOffered)
    }

    /** Writes on [io], to the end once started. */
    private suspend fun <T> write(block: suspend () -> T): T = withContext(io + NonCancellable) { block() }
}

/**
 * How a language asks its cards: [typed], the answer is typed rather than uncovered, with a keyboard in [locale] where
 * known (#153); [vowelMarksHidden], when its side is asked without its vowel marks (#154, #174); [listening], the
 * Hör-Abfrage chosen, with the language's [voice] (#157) and its rate "Langsamer" in percent ([slowerPercent], #175),
 * optionally typing the heard target language ([listeningTarget]) with strict vowel marks & Shadda ([listeningStrictMarks], #203).
 */
data class Answering(
    val typed: Boolean = false,
    val locale: Locale? = null,
    val vowelMarksHidden: VowelMarksHidden = VowelMarksHidden.Never,
    val listening: Boolean = false,
    val voice: String? = null,
    val slowerPercent: Int = Listening.SLOWER_DEFAULT,
    val listeningTarget: Boolean = false,
    val listeningStrictMarks: Boolean = false,
)

