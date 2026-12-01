package de.emilyshub.routines

/**
 * How much a routine or a to-do asks of the day ("Energie", SPEC.md §1, §2, §5; #183): light, medium or heavy, counting
 * [points] 1, 2 and 3. None, it counts nothing. Heute adds up what its entries ask ([dayEnergy][de.emilyshub.today.dayEnergy]);
 * it says nothing of how it went, only what the day asks.
 */
enum class Energy(val stored: String, val points: Int) {
    Light("light", 1),
    Medium("medium", 2),
    Heavy("heavy", 3),
    ;

    companion object {
        /** What can be set as the energy one day may ask ("Energie-Budget pro Tag", SPEC.md §1; #183), if any. */
        val BUDGETS = 1..30
    }
}

