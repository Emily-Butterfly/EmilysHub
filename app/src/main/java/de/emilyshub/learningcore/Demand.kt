package de.emilyshub.learningcore

import java.io.Serializable

/**
 * The cognitive load (**Anspruch**) of an exercise form (CONTEXT.md; #194; #196):
 * separate from Energy (routines/to-dos) and FSRS Difficulty (D).
 */
enum class Demand : Serializable {
    /** Leicht: e.g. listening, ordering, reveal-cloze, multiple choice. */
    Easy,

    /** Mittel: e.g. standard recall, typing, table rows. */
    Medium,

    /** Schwer: e.g. explain cards, case studies, multi-stage screening. */
    Hard,
}

/**
 * Filter by **Anspruch** applied before starting a round (CONTEXT.md; #194; #196).
 */
enum class DemandFilter : Serializable {
    /** All subquestions regardless of Anspruch. */
    All,

    /** "Nur leicht": only [Demand.Easy] subquestions. */
    EasyOnly,
    ;

    /** Whether a subquestion with [demand] passes this filter. */
    fun matches(demand: Demand): Boolean = this == All || demand == Demand.Easy
}
