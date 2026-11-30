package de.emilyshub.routines

/**
 * Which entry of Tracking a routine opens ("Öffnet in Tracking", SPEC.md §2, §17; #169): the day's morning or evening
 * entry, from its reminder and its menu on Heute; saved there, it ticks the occurrence it was opened from off. Only the
 * way there: Tracking learns nothing of the routine, and the routine nothing of Tracking but "saved".
 */
enum class OpensTracking(val stored: String) {
    Morning("morning"),
    Evening("evening"),
}
