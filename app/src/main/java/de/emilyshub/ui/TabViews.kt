package de.emilyshub.ui

import de.emilyshub.todos.TodoOrder
import de.emilyshub.ui.doku.DokuPages
import de.emilyshub.ui.notes.NotesView
import de.emilyshub.ui.tracking.TrackingPages
import java.io.Serializable

/**
 * How each tab shows what it lists, kept while an entry is open over it and while another tab shows: the tag the
 * routines, to-dos and goals are filtered by, if any, the to-dos' order, and the notes' tab and folder. Not
 * navigation: the screens over the tabs are the back stack's. And what is open in "Sonstiges" ([more]), none while its
 * list shows, and the pages of the Doku and Tracking open there ([doku], [tracking]), only by their ids and days; whether
 * Mein Warum is being edited ([warumEditing]), which it is not as it opens. Serializable, so that it outlives rotation
 * and the lock.
 */
data class TabViews(
    val routineTagFilter: Long? = null,
    val todoOrder: TodoOrder = TodoOrder.ByDue,
    val todoTagFilter: Long? = null,
    val wishTagFilter: Long? = null,
    val notes: NotesView = NotesView(),
    val more: MoreEntry? = null,
    val doku: DokuPages = DokuPages(),
    val tracking: TrackingPages = TrackingPages(),
    val warumEditing: Boolean = false,
    /** The entry of Tracking opened from a routine, while it is open (#169). */
    val errand: TrackingErrand? = null,
) : Serializable {
    /**
     * With Sonstiges' list showing again, the pages of the Doku and Tracking closed, and Mein Warum no longer edited; an
     * entry opened from a routine left without being saved (#169).
     */
    fun closeMore(): TabViews = copy(more = null, doku = DokuPages(), tracking = TrackingPages(), warumEditing = false, errand = null)

    /** Tracking open at the entry of [errand] (#169), over its start page, which a lock of Tracking goes back to ([trackingStart]). */
    fun track(errand: TrackingErrand): TabViews =
        copy(more = MoreEntry.Tracking, tracking = TrackingPages().open(errand.page), warumEditing = false, errand = errand)

    /** The pages Tracking starts on once unlocked: the entry opened from a routine, while it is (#169), else its start page. */
    val trackingStart: TrackingPages get() = errand?.let { TrackingPages().open(it.page) } ?: TrackingPages()

    /**
     * Back within Sonstiges: within the Doku or Tracking to the page it was opened from first, from editing Mein Warum to
     * looking at it, else to the list ([closeMore]); from an entry opened from a routine, out of Tracking (#169).
     */
    fun backInMore(): TabViews = when {
        // Back from the entry opened from a routine leaves it unsaved, to where it was opened from (#169).
        more == MoreEntry.Tracking && errand != null && tracking.top == errand.page -> closeMore()
        more == MoreEntry.Doku && doku.canGoBack -> copy(doku = doku.back())
        more == MoreEntry.Warum && warumEditing -> copy(warumEditing = false)
        more == MoreEntry.Tracking && tracking.canGoBack -> copy(tracking = tracking.back())
        else -> closeMore()
    }
}
