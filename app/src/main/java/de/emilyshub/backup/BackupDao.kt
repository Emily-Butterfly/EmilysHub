package de.emilyshub.backup

import androidx.room.Dao
import androidx.room.Query
import de.emilyshub.inbox.InboxEntry
import de.emilyshub.languages.Card
import de.emilyshub.languages.CardGoal
import de.emilyshub.languages.CardPrompt
import de.emilyshub.languages.CardReview
import de.emilyshub.languages.CardSettings
import de.emilyshub.languages.Exam
import de.emilyshub.languages.Language
import de.emilyshub.languages.Lesson
import de.emilyshub.languages.LessonAttachment
import de.emilyshub.languages.LessonTopic
import de.emilyshub.languages.Teacher
import de.emilyshub.languages.TeacherLanguage
import de.emilyshub.languages.Topic
import de.emilyshub.ledger.Booking
import de.emilyshub.ledger.ClosedBudget
import de.emilyshub.ledger.ClosedMonth
import de.emilyshub.ledger.LedgerCategory
import de.emilyshub.ledger.MonthBudget
import de.emilyshub.ledger.MonthTotalBudget
import de.emilyshub.ledger.OpeningBalance
import de.emilyshub.ledger.RecurringBooking
import de.emilyshub.ledger.SkippedEntry
import de.emilyshub.ledger.StandardTotalBudget
import de.emilyshub.ledger.Subscription
import de.emilyshub.notes.GeneralTab
import de.emilyshub.notes.Note
import de.emilyshub.notes.NoteFolder
import de.emilyshub.notes.NoteGoal
import de.emilyshub.notes.NoteRoutine
import de.emilyshub.notes.NoteTab
import de.emilyshub.notes.NoteTag
import de.emilyshub.notes.NoteTodo
import de.emilyshub.places.Place
import de.emilyshub.places.PlaceWifi
import de.emilyshub.routines.ChecklistItem
import de.emilyshub.routines.ChecklistTick
import de.emilyshub.routines.Occurrence
import de.emilyshub.routines.RestDay
import de.emilyshub.routines.Routine
import de.emilyshub.routines.RoutinePlace
import de.emilyshub.routines.RoutineTag
import de.emilyshub.routines.RunRow
import de.emilyshub.tags.Tag
import de.emilyshub.todos.Todo
import de.emilyshub.todos.TodoChecklistItem
import de.emilyshub.todos.TodoPlace
import de.emilyshub.todos.TodoTag
import de.emilyshub.warum.PlanEntry
import de.emilyshub.warum.PlanSectionSetting
import de.emilyshub.warum.Reason
import de.emilyshub.wishes.Wish
import de.emilyshub.wishes.WishTag

/**
 * Every row of every data table, read as the app reads them, through its type converters: whatever a backup brings
 * that the app could not read fails here, before the backup counts as fit to restore. Blocking, to run within the
 * transaction that puts the backup in place.
 */
@Dao
interface BackupDao {
    @Query("SELECT * FROM routines")
    fun routines(): List<Routine>

    @Query("SELECT * FROM occurrences")
    fun occurrences(): List<Occurrence>

    @Query("SELECT * FROM rest_days")
    fun restDays(): List<RestDay>

    @Query("SELECT * FROM checklist_items")
    fun checklistItems(): List<ChecklistItem>

    @Query("SELECT * FROM checklist_ticks")
    fun checklistTicks(): List<ChecklistTick>

    @Query("SELECT * FROM tags")
    fun tags(): List<Tag>

    @Query("SELECT * FROM routine_tags")
    fun routineTags(): List<RoutineTag>

    @Query("SELECT * FROM places")
    fun places(): List<Place>

    @Query("SELECT * FROM place_wifis")
    fun placeWifis(): List<PlaceWifi>

    @Query("SELECT * FROM routine_places")
    fun routinePlaces(): List<RoutinePlace>

    @Query("SELECT * FROM todos")
    fun todos(): List<Todo>

    @Query("SELECT * FROM todo_checklist_items")
    fun todoChecklistItems(): List<TodoChecklistItem>

    @Query("SELECT * FROM todo_tags")
    fun todoTags(): List<TodoTag>

    @Query("SELECT * FROM todo_places")
    fun todoPlaces(): List<TodoPlace>

    @Query("SELECT * FROM wishes")
    fun wishes(): List<Wish>

    @Query("SELECT * FROM wish_tags")
    fun wishTags(): List<WishTag>

    @Query("SELECT * FROM note_tabs")
    fun noteTabs(): List<NoteTab>

    @Query("SELECT * FROM notes")
    fun notes(): List<Note>

    @Query("SELECT * FROM note_folders")
    fun noteFolders(): List<NoteFolder>

    @Query("SELECT * FROM note_general_tab")
    fun noteGeneralTab(): List<GeneralTab>

    @Query("SELECT * FROM note_goals")
    fun noteGoals(): List<NoteGoal>

    @Query("SELECT * FROM note_todos")
    fun noteTodos(): List<NoteTodo>

    @Query("SELECT * FROM note_routines")
    fun noteRoutines(): List<NoteRoutine>

    @Query("SELECT * FROM note_tags")
    fun noteTags(): List<NoteTag>

    @Query("SELECT * FROM ledger_categories")
    fun ledgerCategories(): List<LedgerCategory>

    @Query("SELECT * FROM bookings")
    fun bookings(): List<Booking>

    @Query("SELECT * FROM recurring_bookings")
    fun recurringBookings(): List<RecurringBooking>

    @Query("SELECT * FROM ledger_closed_months")
    fun closedMonths(): List<ClosedMonth>

    @Query("SELECT * FROM ledger_skipped")
    fun skipped(): List<SkippedEntry>

    @Query("SELECT * FROM ledger_closed_budgets")
    fun closedBudgets(): List<ClosedBudget>

    @Query("SELECT * FROM ledger_opening_balances")
    fun openingBalances(): List<OpeningBalance>

    @Query("SELECT * FROM ledger_month_budgets")
    fun monthBudgets(): List<MonthBudget>

    @Query("SELECT * FROM ledger_total_budget")
    fun standardTotalBudget(): List<StandardTotalBudget>

    @Query("SELECT * FROM ledger_month_total_budgets")
    fun monthTotalBudgets(): List<MonthTotalBudget>

    @Query("SELECT * FROM subscriptions")
    fun subscriptions(): List<Subscription>

    @Query("SELECT * FROM languages")
    fun languages(): List<Language>

    @Query("SELECT * FROM teachers")
    fun teachers(): List<Teacher>

    @Query("SELECT * FROM teacher_languages")
    fun teacherLanguages(): List<TeacherLanguage>

    @Query("SELECT * FROM lessons")
    fun lessons(): List<Lesson>

    @Query("SELECT * FROM exams")
    fun exams(): List<Exam>

    @Query("SELECT * FROM topics")
    fun topics(): List<Topic>

    @Query("SELECT * FROM lesson_topics")
    fun lessonTopics(): List<LessonTopic>

    @Query("SELECT * FROM lesson_attachments")
    fun lessonAttachments(): List<LessonAttachment>

    @Query("SELECT * FROM inbox")
    fun inbox(): List<InboxEntry>

    @Query("SELECT * FROM reasons")
    fun reasons(): List<Reason>

    @Query("SELECT * FROM plan_sections")
    fun planSections(): List<PlanSectionSetting>

    @Query("SELECT * FROM plan_entries")
    fun planEntries(): List<PlanEntry>

    @Query("SELECT * FROM runs")
    fun runs(): List<RunRow>

    @Query("SELECT * FROM cards")
    fun cards(): List<Card>

    @Query("SELECT * FROM card_prompts")
    fun cardPrompts(): List<CardPrompt>

    @Query("SELECT * FROM card_reviews")
    fun cardReviews(): List<CardReview>

    @Query("SELECT * FROM card_goals")
    fun cardGoals(): List<CardGoal>

    @Query("SELECT * FROM card_settings")
    fun cardSettings(): List<CardSettings>

    @Query("SELECT * FROM lern_faecher")
    fun learningSubjects(): List<de.emilyshub.learning.Subject>

    @Query("SELECT * FROM lern_themen")
    fun learningTopics(): List<de.emilyshub.learning.LearningTopic>

    @Query("SELECT * FROM lern_karten")
    fun learningCards(): List<de.emilyshub.learning.LearningCard>

    @Query("SELECT * FROM lern_teilfragen")
    fun learningSubquestions(): List<de.emilyshub.learning.LearningSubquestion>

    @Query("SELECT * FROM lern_protokoll")
    fun learningReviews(): List<de.emilyshub.learning.LearningReview>

    @Query("SELECT * FROM lern_pruefungen")
    fun learningExams(): List<de.emilyshub.learning.LearningExam>

    @Query("SELECT * FROM lern_schlagwoerter")
    fun learningKeywords(): List<de.emilyshub.learning.LearningKeyword>

    @Query("SELECT * FROM lern_thema_schlagwoerter")
    fun learningTopicKeywords(): List<de.emilyshub.learning.LearningTopicKeyword>

    @Query("SELECT * FROM lern_karte_schlagwoerter")
    fun learningCardKeywords(): List<de.emilyshub.learning.LearningCardKeyword>

    @Query("SELECT * FROM lern_bilder")
    fun learningImages(): List<de.emilyshub.learning.LearningImage>

    @Query("SELECT * FROM lern_settings")
    fun learningSettings(): List<de.emilyshub.learning.LearningSettings>

    @Query("SELECT * FROM lern_ordner")
    fun learningFolders(): List<de.emilyshub.learning.SubjectFolder>
}
