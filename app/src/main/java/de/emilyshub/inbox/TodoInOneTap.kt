package de.emilyshub.inbox

import de.emilyshub.todos.TodoDraft
import java.time.LocalDate

/**
 * An Eingang entry made a to-do in one tap, without the editor (SPEC.md §16; #186): what was [found] in its first line,
 * as sorting it in as a to-do finds it (#171), and the [draft] the editor would start out with, which is saved as it is.
 */
data class TodoInOneTap(val found: FoundDue, val draft: TodoDraft) {
    companion object {
        /**
         * The to-do [text] makes in one tap, seen on [today]: its first line without what was found as the title, the
         * rest as the description, due as found, all else as for a new to-do. None if nothing is found, or nothing
         * clear, or if no title is left without it.
         */
        fun of(text: String, today: LocalDate): TodoInOneTap? {
            val sorting = Sorting.of(0, text, TodoDraft.TITLE_MAX)
            val found = DueInText.find(sorting.title, today) ?: return null
            // With nothing else left, the found keeps the whole line as the title: that is no title.
            if (found.title == sorting.title.trim()) return null
            val draft = TodoDraft(title = found.title, description = sorting.rest, due = found.due, overWeekend = found.overWeekend)
            return TodoInOneTap(found, draft).takeIf { draft.problems.isEmpty() }
        }
    }
}

/** The to-do [todoId] the entry [entry] became in one tap (#186), to undo: the to-do goes, the entry comes back. */
data class SortedAsTodo(val todoId: Long, val entry: InboxEntry)
