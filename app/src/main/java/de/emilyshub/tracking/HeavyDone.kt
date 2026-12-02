package de.emilyshub.tracking

import java.time.LocalDate

/**
 * An entry of Heute, a routine's occurrence or a to-do, of energy "schwer" done on [date], called [name] (SPEC.md §17;
 * #185). Read for a suggestion while Tracking is open, never kept in it: only the exertion confirmed and the decision are.
 */
data class HeavyDone(val date: LocalDate, val name: String)

/**
 * Where Tracking reads the entries of Heute done heavy (SPEC.md §17; #185): those of each day from `from` to `to`, by
 * the day they count for, so one caught up on with "Gestern nachtragen" for the day before; in the order they were done.
 */
fun interface HeavyDoneSource {
    /** The entries done heavy from [from] to [to] (SPEC.md §17; #185), by the day they count for, in the order they were done. */
    suspend fun between(from: LocalDate, to: LocalDate): List<HeavyDone>

    companion object {
        /** None done heavy, ever. */
        val NONE = HeavyDoneSource { _, _ -> emptyList() }

        /** How many names a suggestion from Heute names; the rest it counts ("und 2 weitere"). */
        const val NAMES_SHOWN = 3
    }
}
