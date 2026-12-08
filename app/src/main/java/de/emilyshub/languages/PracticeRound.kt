package de.emilyshub.languages

import de.emilyshub.learningcore.Demand
import de.emilyshub.learningcore.RoundOptions
import de.emilyshub.learningcore.RoundSession
import java.io.Serializable
import java.time.LocalDate

/**
 * The Runde (CONTEXT.md; SPEC.md §15): one practice of a language's Tagespensum, or of all the cards of a topic or exam
 * ([selection]; #107, #148), from opening it to leaving it. Delegates its state transitions to [RoundSession] in the
 * shared learning core (#196).
 */
data class PracticeRound(
    val selection: CardSelection? = null,
    val round: Round = Round(),
    val last: LastAnswer? = null,
    val step: Int = 0,
    @Transient val onItsWay: OnItsWay? = null,
    val options: RoundOptions = RoundOptions.Default,
) : Serializable {

    private fun toSession(): RoundSession<PromptKey, Prompt, Answered> = RoundSession(
        round = round.core,
        options = options,
        last = last?.let { RoundSession.LastStep(it.answered, it.round.core) },
        step = step,
        onItsWay = onItsWay?.let { RoundSession.InFlight(it.prompt, it.takenBack, it.answered) },
    )

    private fun fromSession(session: RoundSession<PromptKey, Prompt, Answered>): PracticeRound = copy(
        round = Round(session.round.again, session.round.asked),
        last = session.last?.let { LastAnswer(it.record, Round(it.round.again, it.round.asked)) },
        step = session.step,
        onItsWay = session.onItsWay?.let { OnItsWay(it.item, it.takenBack, it.record) },
        options = session.options,
    )

    /** Whether nothing is on its way: a card can be answered, taken back or edited. */
    val idle: Boolean get() = toSession().idle

    /** Whether the last answer can be taken back now. */
    val canTakeBack: Boolean get() = toSession().canTakeBack

    /**
     * What the round asks as it stands on [today]: the language's Tagespensum ([workload]) as it is; or, of a selection,
     * its [selected] cards, each once, again only after "Nochmal" (#107); or the ways not known today ([missed]; #166).
     */
    fun cards(workload: Workload?, selected: List<Prompt>?, today: LocalDate, missed: Missed? = null): Workload? = when (selection) {
        null -> workload
        CardSelection.Missed -> missed?.let { Workload.ofMissed(it, round) }
        else -> selected?.let { Workload.ofSelection(it, round, today) }
    }

    /** The card shown of [cards], the way it is asked: one on its way, else the round's next; none once all are done. */
    fun shown(cards: Workload, demandOf: (Prompt) -> Demand = { Demand.Medium }): Prompt? =
        toSession().shown(cards.remaining, cards.doneToday, Prompt::key, demandOf)

    /** Which card of how many the one shown is ("7 von 23"). */
    fun position(cards: Workload, demandOf: (Prompt) -> Demand = { Demand.Medium }): Pair<Int, Int> =
        toSession().position(cards.remaining, cards.doneToday, Prompt::key, demandOf)

    /** [prompt] is being answered: shown until the answer is kept ([answered]). */
    fun answering(prompt: Prompt): PracticeRound = fromSession(toSession().answering(prompt))

    /**
     * [prompt] answered [rating], kept by [flashcards]: of a selection, its new cards do not count against those of the
     * day (#107). Then the next card is shown, and this answer is the one to take back.
     */
    suspend fun answered(flashcards: Flashcards, prompt: Prompt, rating: Rating): PracticeRound {
        val answered = flashcards.answer(prompt.id, rating, countsAsNew = selection == null, promptKey = prompt.promptKey)
        return fromSession(toSession().answered(prompt.key, rating, answered))
    }

    /**
     * The last answer being taken back: the round at once as it was before it, so that it stays so if the screen is turned
     * meanwhile, and its card shown again, covered, until [takenBack] and the cards have it again ([settledBy]).
     */
    fun takingBack(): PracticeRound = fromSession(toSession().takingBack { it.before })

    /** The answer taken back by [flashcards]: its card planned as before, its entry gone (#145). */
    suspend fun takenBack(flashcards: Flashcards): PracticeRound {
        val taking = onItsWay?.answered ?: return this
        flashcards.takeBack(taking)
        return fromSession(toSession().takenBack())
    }

    /**
     * The round as [cards] now stand: a card taken back is the round's own again once they have it again, or no more
     * once it is gone, edited away say.
     */
    fun settledBy(cards: Workload, demandOf: (Prompt) -> Demand = { Demand.Medium }): PracticeRound =
        fromSession(toSession().settledBy(cards.remaining, cards.doneToday, Prompt::key, demandOf))

    /** A card on its way: being answered, or taken back, with the answer still to take back while [answered] is not none. */
    data class OnItsWay(val prompt: Prompt, val takenBack: Boolean, val answered: Answered? = null)
}

/** The [answered] last in a Runde, and the [round] as it stood before it, to take back (#145). */
data class LastAnswer(val answered: Answered, val round: Round) : Serializable
