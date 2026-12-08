package de.emilyshub.ui.navigation

import de.emilyshub.inbox.InboxEntry
import de.emilyshub.inbox.Sorting
import de.emilyshub.languages.AttachmentRef
import de.emilyshub.languages.CardImport
import de.emilyshub.languages.CardSelection
import de.emilyshub.notes.NoteDraft
import de.emilyshub.routines.RoutineDraft
import de.emilyshub.search.SearchArea
import de.emilyshub.stats.ReviewWeek
import de.emilyshub.todos.TodoDraft
import de.emilyshub.ui.inbox.SortInto
import de.emilyshub.ui.languages.CardEditorTarget
import de.emilyshub.ui.languages.LessonEditorTarget
import de.emilyshub.ui.languages.TeacherEditorTarget
import de.emilyshub.ui.learning.LearningCardEditorTarget
import de.emilyshub.ui.ledger.BookingEditorTarget
import de.emilyshub.ui.ledger.RecurringEditorTarget
import de.emilyshub.ui.ledger.SubscriptionEditorTarget
import de.emilyshub.ui.notes.NoteEditorTarget
import de.emilyshub.ui.places.PlaceEditorTarget
import de.emilyshub.ui.routines.RoutineEditorTarget
import de.emilyshub.ui.todos.TodoEditorTarget
import de.emilyshub.ui.warum.ReasonEditorTarget
import de.emilyshub.ui.wishes.WishEditorTarget
import java.io.Serializable
import java.time.Year
import java.time.YearMonth

/**
 * A screen over the tabs (SPEC.md §1), with what it shows ([BackStack]). Kept as Android keeps a screen's state, so
 * that it outlives the app's process; its [stateKey] tells under what it keeps what was typed and scrolled there
 * while covered.
 */
sealed interface Destination : Serializable {

    /**
     * Under what the screen keeps its state: its kind, by the name its data class gives it, which shrinking the app
     * leaves as it is, so that the same screen shows another month or query with it; per target for an [Editor].
     */
    val stateKey: String get() = toString().substringBefore('(')

    /** An editor, of what its [target] is: one of something else starts afresh. */
    sealed interface Editor : Destination {
        val target: Serializable

        override val stateKey get() = "${toString().substringBefore('(')} $target"
    }

    /** The settings (SPEC.md §1). */
    data object Settings : Destination

    /** "Funktioniert alles?" (SPEC.md §11). */
    data object Status : Destination

    /** The places (SPEC.md §4). */
    data object Places : Destination

    /** A place's editor (SPEC.md §4). */
    data class PlaceEditor(override val target: PlaceEditorTarget) : Editor

    /** The tags (SPEC.md §8). */
    data object Tags : Destination

    /** The backups (SPEC.md §10). */
    data object Backups : Destination

    /** A routine's editor (SPEC.md §2). */
    data class RoutineEditor(override val target: RoutineEditorTarget) : Editor

    /** The run through the checklist of an occurrence of the routine, step by step (SPEC.md §2, Ablauf-Modus). */
    data class Run(val occurrenceId: Long, val routineId: Long) : Destination

    /** The routines archived (SPEC.md §2). */
    data object RoutineArchive : Destination

    /** The statistics of all routines (SPEC.md §8). */
    data object Statistics : Destination

    /** The Wochenrückblick of [week] (SPEC.md §1, §8; #170). */
    data class WeekReview(val week: ReviewWeek) : Destination

    /** A routine's statistics (SPEC.md §8). */
    data class RoutineStatistics(val routineId: Long) : Destination

    /** The search, with what was typed, kept while an entry found is open (SPEC.md §7). */
    data class Search(val query: String = "") : Destination

    /** A to-do's editor (SPEC.md §5). */
    data class TodoEditor(override val target: TodoEditorTarget) : Editor

    /** The to-dos ticked off, in the archive (SPEC.md §5). */
    data object TodoArchive : Destination

    /** A goal's editor (SPEC.md §6). */
    data class WishEditor(override val target: WishEditorTarget) : Editor

    /** The goals come true, in the review (SPEC.md §6). */
    data object WishReview : Destination

    /** A note's editor (SPEC.md §7). */
    data class NoteEditor(override val target: NoteEditorTarget) : Editor

    /** The notes' tabs (SPEC.md §7). */
    data object NoteTabs : Destination

    /** The notes and folders archived (SPEC.md §7). */
    data object NoteArchive : Destination

    /** The household book, at a [month] (SPEC.md §13). */
    data class Ledger(val month: YearMonth) : Destination

    /** The household book's overview of a [year] (SPEC.md §13). */
    data class LedgerYear(val year: Year) : Destination

    /** The household book's categories (SPEC.md §13). */
    data object LedgerCategories : Destination

    /**
     * The budget calculator (SPEC.md §13): the monthly budgets against the standard total budget, with [month] null, or
     * the budgets of the open [month] against its own.
     */
    data class BudgetCalculator(val month: YearMonth?) : Destination

    /** The months closed, in the archive (SPEC.md §13). */
    data object LedgerArchive : Destination

    /** The fixed bookings (SPEC.md §13). */
    data object Recurring : Destination

    /** A fixed booking's editor (SPEC.md §13). */
    data class RecurringEditor(override val target: RecurringEditorTarget) : Editor

    /** A booking's editor (SPEC.md §13). */
    data class BookingEditor(override val target: BookingEditorTarget) : Editor

    /** The Abos (SPEC.md §13). */
    data object Subscriptions : Destination

    /** An Abo's editor (SPEC.md §13). */
    data class SubscriptionEditor(override val target: SubscriptionEditorTarget) : Editor

    /**
     * A language's page, with its lessons, topics, cards and their evaluation (SPEC.md §15); opened on the topics of the
     * exam [examId], if given, or on its cards, if [cards].
     */
    data class LanguagePage(val languageId: Long, val examId: Long? = null, val cards: Boolean = false) : Destination

    /** A card's editor (SPEC.md §15, Vokabeltrainer). */
    data class CardEditor(override val target: CardEditorTarget) : Editor

    /**
     * Practising the cards of a language due today, or all of a topic or an exam ([selection]; SPEC.md §15,
     * Vokabeltrainer; #107, #148); one of another language, topic or exam put in its place starts afresh, its round and
     * its last answer its own (#147).
     */
    data class Practice(val languageId: Long, val selection: CardSelection? = null) : Destination {
        override val stateKey get() = toString()
    }

    /** A lesson's editor (SPEC.md §15). */
    data class LessonEditor(override val target: LessonEditorTarget) : Editor

    /** A lesson's photo or PDF in full (SPEC.md §15). */
    data class AttachmentViewer(val attachment: AttachmentRef) : Destination

    /** The languages, to manage (SPEC.md §15). */
    data object LanguageList : Destination

    /** The teachers, to manage (SPEC.md §15). */
    data object TeacherList : Destination

    /** A teacher's editor (SPEC.md §15). */
    data class TeacherEditor(override val target: TeacherEditorTarget) : Editor

    /** All subjects (**Fächer**) of Lernen, active and archived, to manage (#197). */
    data object LearningSubjectList : Destination

    /** All **Schlagwörter** of Lernen (strictly separate from everyday tags), to manage and practise (#198). */
    data object LearningKeywordList : Destination

    /** A subject's page in Lernen with its Themen, Karten, and Auswertung tabs (#197, #198). */
    data class LearningSubjectPage(val subjectId: Long, val cards: Boolean = false) : Destination

    /** Editor for a Lückentext card in Lernen (#197). */
    data class LearningCardEditor(override val target: LearningCardEditorTarget) : Editor

    /** Generator catalog & FSRS activation for a subject in Lernen (#208). */
    data class LearningGenerators(val subjectId: Long) : Destination

    /** Practising a subject's Tagespensum, topic, exam, cross-subject Schlagwort, generator, or missed Teilfragen in Lernen (#197, #198, #208). */
    data class LearningPractice(
        val subjectId: Long?,
        val selection: de.emilyshub.learning.LearningSelection? = null,
        val options: de.emilyshub.learningcore.RoundOptions = de.emilyshub.learningcore.RoundOptions.Default,
    ) : Destination {
        override val stateKey get() = toString()
    }

    /** The Eingang, the thoughts captured to be sorted in (SPEC.md §16). */
    data object Inbox : Destination

    /** The line for a new thought, from the shortcut on the app's icon, over what was open (SPEC.md §16). */
    data object Capture : Destination

    /** A Grund's editor in Mein Warum (SPEC.md §18). */
    data class ReasonEditor(override val target: ReasonEditorTarget) : Editor

    /** The licences of the fonts Mein Warum brings along (SPEC.md §18). */
    data object FontLicenses : Destination

    /** The Gründe of Mein Warum opened large, from the one tapped (SPEC.md §18). */
    data class ReasonViewer(val reasonId: Long) : Destination

    /** The Gründe of Mein Warum as a calm slideshow (SPEC.md §18). */
    data object Slideshow : Destination

    /** Mein Plan, the plan for hard moments of Mein Warum (SPEC.md §18). */
    data object SafetyPlan : Destination

    /** Why Tracking reads Health Connect, as Health Connect asks the app to show (SPEC.md §17). */
    data object HealthRationale : Destination

    companion object {
        /** The editor of an entry the search found (SPEC.md §7), in [area], by its [id]. */
        fun found(area: SearchArea, id: Long): Destination = when (area) {
            SearchArea.Routines -> RoutineEditor(RoutineEditorTarget.Edit(id))
            SearchArea.Todos -> TodoEditor(TodoEditorTarget.Edit(id))
            SearchArea.Wishes -> WishEditor(WishEditorTarget.Edit(id))
            SearchArea.Notes -> NoteEditor(NoteEditorTarget.Edit(id))
            SearchArea.Bookings -> BookingEditor(BookingEditorTarget.Edit(id))
            SearchArea.Subscriptions -> SubscriptionEditor(SubscriptionEditorTarget.Edit(id))
            SearchArea.Lessons -> LessonEditor(LessonEditorTarget.Edit(id))
            SearchArea.Cards -> CardEditor(CardEditorTarget.Edit(id))
            SearchArea.Learning -> LearningCardEditor(LearningCardEditorTarget.Edit(id))
            SearchArea.LearningExams -> LearningSubjectPage(id)
            // The inbox as a whole, where it is sorted in.
            SearchArea.Inbox -> Inbox
        }

        /**
         * The editor of a new entry that the inbox's [entry] is sorted [into] (SPEC.md §16): its first line as the title or
         * name, as long as that may be, and the rest below; as a card, its first line as its sides or front (#152).
         */
        fun sorting(into: SortInto, entry: InboxEntry): Destination = when (into) {
            SortInto.Todo -> TodoEditor(TodoEditorTarget.FromInbox(Sorting.of(entry.id, entry.text, TodoDraft.TITLE_MAX)))
            SortInto.Note -> NoteEditor(NoteEditorTarget.FromInbox(Sorting.of(entry.id, entry.text, NoteDraft.TITLE_MAX)))
            SortInto.Routine -> RoutineEditor(RoutineEditorTarget.FromInbox(Sorting.of(entry.id, entry.text, RoutineDraft.NAME_MAX)))
            is SortInto.Card -> CardEditor(CardEditorTarget.FromInbox(into.languageId, entry.id, CardImport.fromInbox(entry.text)))
        }
    }
}
