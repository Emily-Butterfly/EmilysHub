package de.emilyshub.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.emilyshub.inbox.InboxEntry
import de.emilyshub.languages.AttachmentKind
import de.emilyshub.languages.Card
import de.emilyshub.languages.CardGoal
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
import de.emilyshub.languages.VowelMarksHidden
import de.emilyshub.ledger.BookingDraft
import de.emilyshub.ledger.BookingEditing
import de.emilyshub.ledger.BookingInterval
import de.emilyshub.ledger.BookingKind
import de.emilyshub.ledger.ClosedBudget
import de.emilyshub.ledger.ClosedMonth
import de.emilyshub.ledger.Ledger
import de.emilyshub.ledger.MonthBudget
import de.emilyshub.ledger.MonthTotalBudget
import de.emilyshub.ledger.OpeningBalance
import de.emilyshub.ledger.RecurringDraft
import de.emilyshub.ledger.SkippedEntry
import de.emilyshub.ledger.StandardTotalBudget
import de.emilyshub.ledger.Subscription
import de.emilyshub.ledger.TotalBudget
import de.emilyshub.notes.GeneralTab
import de.emilyshub.notes.Note
import de.emilyshub.notes.NoteFolder
import de.emilyshub.notes.NoteSort
import de.emilyshub.notes.NoteTab
import de.emilyshub.places.Area
import de.emilyshub.places.Coordinates
import de.emilyshub.places.Place
import de.emilyshub.places.PlaceWifi
import de.emilyshub.places.PlaceWithWifis
import de.emilyshub.reminders.Tone
import de.emilyshub.routines.ChecklistItem
import de.emilyshub.routines.ChecklistTick
import de.emilyshub.routines.Energy
import de.emilyshub.routines.FollowUps
import de.emilyshub.routines.Occurrence
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.routines.OpensTracking
import de.emilyshub.routines.Priority
import de.emilyshub.routines.Repetition
import de.emilyshub.routines.RestDay
import de.emilyshub.routines.Routine
import de.emilyshub.routines.RoutineStatus
import de.emilyshub.routines.RoutineTag
import de.emilyshub.routines.RoutineTarget
import de.emilyshub.routines.RunRow
import de.emilyshub.routines.RunWithStart
import de.emilyshub.routines.TimeWindow
import de.emilyshub.tags.Tag
import de.emilyshub.todos.Recurrence
import de.emilyshub.todos.RecurrenceEnd
import de.emilyshub.todos.Reminding
import de.emilyshub.todos.Todo
import de.emilyshub.todos.TodoChecklistItem
import de.emilyshub.todos.TodoWithDetails
import de.emilyshub.todos.WakeTime
import de.emilyshub.warum.PlanSection
import de.emilyshub.warum.Reason
import de.emilyshub.warum.ReasonColor
import de.emilyshub.warum.ReasonFont
import de.emilyshub.warum.ReasonLook
import de.emilyshub.warum.ReasonSize
import de.emilyshub.warum.SafetyPlan
import de.emilyshub.wishes.Wish
import de.emilyshub.wishes.WishWithTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase as SQLCipherDatabase
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

/**
 * Each migration on an encrypted database. Opening it runs the migrations, and Room then checks every
 * table, column, key and index against the app's entities, failing if anything differs.
 *
 * Room's MigrationTestHelper would do the same, but room-testing needs a newer kotlinx-serialization
 * than the app ships, and the test APK has to use the app's.
 */
@RunWith(AndroidJUnit4::class)
class HubDatabaseMigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-${UUID.randomUUID()}.db"
    private val key = ByteArray(32).also(SecureRandom()::nextBytes)

    @After
    fun deleteDatabase() {
        context.deleteDatabase(name)
    }

    @Test
    fun `version 1 moves to the current version keeping its settings and gaining routines`() {
        createAtVersion(1) { it.execSQL("INSERT INTO settings (name, value) VALUES ('design', 'dark')") }

        withMigratedDatabase { database ->
            assertEquals("dark", database.settings().get("design"))

            val day = LocalDate.parse("2026-10-23")
            val routine = Routine(
                name = "Lesen",
                description = "",
                times = listOf(LocalTime.of(21, 0)),
                repetition = Repetition.Daily,
                plannedFrom = day.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            )
            val id = database.routines().insert(routine)
            val occurrence = Occurrence(routineId = id, date = day, time = LocalTime.of(21, 0), status = OccurrenceStatus.Open)
            database.routines().insertOccurrences(listOf(occurrence))
            val occurrences = database.routines().observeOccurrencesWithChecklists(day, day).first()
            assertEquals(listOf("Lesen"), occurrences.map { it.routine.name })
        }
    }

    @Test
    fun `version 2 moves to version 3 keeping each routine daily at its time and its occurrences`() {
        createAtVersion(2) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, time, start_date) " +
                    "VALUES (7, 'Lesen', 'Vor dem Schlafen', '21:00', '2026-10-23')",
            )
            it.execSQL(
                "INSERT INTO routines (id, name, description, time, start_date) VALUES (8, 'Joggen', '', '07:00', '2026-10-24')",
            )
            it.execSQL("INSERT INTO occurrences (routine_id, date, time, status) VALUES (7, '2026-10-23', '21:00', 'done')")
        }

        withMigratedDatabase { database ->
            val routine = database.routines().get(7)
            assertEquals(
                Routine(
                    id = 7,
                    name = "Lesen",
                    description = "Vor dem Schlafen",
                    times = listOf(LocalTime.of(21, 0)),
                    repetition = Repetition.Daily,
                    plannedFrom = startOf("2026-10-23"),
                ),
                routine,
            )
            assertEquals(startOf("2026-10-24"), database.routines().get(8)?.plannedFrom)
            val day = LocalDate.parse("2026-10-23")
            val occurrences = database.routines().observeOccurrencesWithChecklists(day, day).first()
            assertEquals(listOf("Lesen" to OccurrenceStatus.Done), occurrences.map { it.routine.name to it.occurrence.status })

            // The occurrences belong to the new table: deleting the routine still takes them along.
            database.routines().delete(7)
            assertEquals(emptyList<Any>(), database.routines().observeOccurrencesWithChecklists(day, day).first())
        }
    }

    @Test
    fun `version 3 moves to version 4 keeping the occurrences with none put off`() {
        createAtVersion(3) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (3, 'Tabletten', '', '08:00,20:00', 'daily', '2026-10-23T06:00:00Z')",
            )
            it.execSQL("INSERT INTO occurrences (routine_id, date, time, status) VALUES (3, '2026-10-23', '08:00', 'done')")
        }

        withMigratedDatabase { database ->
            val occurrences = database.routines().occurrencesOn(3, LocalDate.parse("2026-10-23"))
            assertEquals(listOf(OccurrenceStatus.Done to null), occurrences.map { it.status to it.remindAt })
        }
    }

    @Test
    fun `version 4 moves to version 5 giving each routine three follow-ups 30 minutes apart`() {
        createAtVersion(4) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (3, 'Tabletten', '', '08:00,20:00', 'daily', '2026-10-23T06:00:00Z')",
            )
            it.execSQL(
                "INSERT INTO occurrences (routine_id, date, time, status, remind_at) " +
                    "VALUES (3, '2026-10-23', '08:00', 'open', '2026-10-23T06:10:00Z')",
            )
        }

        withMigratedDatabase { database ->
            assertEquals(FollowUps(count = 3, everyMinutes = 30), database.routines().get(3)?.followUps)
            val occurrences = database.routines().occurrencesOn(3, LocalDate.parse("2026-10-23"))
            assertEquals(listOf(Instant.parse("2026-10-23T06:10:00Z")), occurrences.map { it.remindAt })
        }
    }

    @Test
    fun `version 5 moves to version 6 keeping how each routine reminds again and with no full-screen alarm`() {
        createAtVersion(5) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, follow_up_count, " +
                    "follow_up_minutes) VALUES (3, 'Tabletten', '', '08:00', 'daily', '2026-10-23T06:00:00Z', 5, 10)",
            )
        }

        withMigratedDatabase { database ->
            val routine = database.routines().get(3)
            assertEquals(FollowUps(count = 5, everyMinutes = 10) to false, routine?.let { it.followUps to it.style.fullScreen })
        }
    }

    @Test
    fun `version 6 moves to version 7 giving each routine four hours to catch up on`() {
        createAtVersion(6) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, " +
                    "follow_up_count, follow_up_minutes, full_screen) " +
                    "VALUES (3, 'Tabletten', '', '08:00', 'daily', '2026-10-23T06:00:00Z', 5, 10, 1)",
            )
        }

        withMigratedDatabase { database ->
            val routine = database.routines().get(3)
            assertEquals(TimeWindow(hours = 4) to true, routine?.let { it.window to it.style.fullScreen })
        }
    }

    @Test
    fun `version 7 moves to version 8 keeping each routine active at normal priority and without a checklist`() {
        createAtVersion(7) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, follow_up_count, " +
                    "follow_up_minutes, full_screen, window_hours, window_until_midnight) " +
                    "VALUES (3, 'Tabletten', '', '08:00', 'daily', '2026-10-23T06:00:00Z', 5, 10, 1, 6, 0)",
            )
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (9, 3, '2026-10-23', '08:00', 'done')")
        }

        withMigratedDatabase { database ->
            val routine = database.routines().get(3)
            assertEquals(
                listOf(Priority.Normal, RoutineStatus.Active, TimeWindow(hours = 6)),
                routine?.let { listOf(it.priority, it.status, it.window) },
            )
            assertEquals(emptyList<ChecklistItem>(), database.routines().checklist(3))

            // The checklist belongs to the routine and its ticks to the occurrence: deleting the routine takes them along.
            database.routines().insertChecklistItems(listOf(ChecklistItem(routineId = 3, position = 0, text = "Mit Wasser")))
            val item = database.routines().checklist(3).single()
            database.routines().insertTicks(listOf(ChecklistTick(occurrenceId = 9, itemId = item.id)))
            assertEquals(listOf(item.id), database.routines().ticks(9))
            database.routines().delete(3)
            assertEquals(emptyList<Long>(), database.routines().ticks(9))
        }
    }

    @Test
    fun `version 8 moves to version 9 keeping each routine and giving it no tags yet`() {
        createAtVersion(8) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, follow_up_count, " +
                    "follow_up_minutes, full_screen, window_hours, window_until_midnight, priority, status) " +
                    "VALUES (3, 'Tabletten', '', '08:00', 'daily', '2026-10-23T06:00:00Z', 5, 10, 1, 6, 0, 'high', 'paused')",
            )
        }

        withMigratedDatabase { database ->
            val routine = database.routines().get(3)
            assertEquals(listOf(Priority.High, RoutineStatus.Paused), routine?.let { listOf(it.priority, it.status) })
            assertEquals(emptyList<Long>(), database.routines().tagIdsOf(3))

            // A tag deleted is taken off the routine, and a routine deleted takes its tags along.
            val work = database.tags().insert(Tag(name = "Arbeit"))
            val health = database.tags().insert(Tag(name = "Gesundheit"))
            database.routines().tag(3, listOf(work, health))
            database.tags().delete(work)
            assertEquals(listOf(health), database.routines().tagIdsOf(3))
            database.routines().delete(3)
            assertEquals(emptyList<RoutineTag>(), database.routines().observeRoutineTags().first())
        }
    }

    @Test
    fun `version 9 moves to version 10 keeping each routine and its tags and with no places yet`() {
        createAtVersion(9) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, follow_up_count, " +
                    "follow_up_minutes, full_screen, window_hours, window_until_midnight, priority, status) " +
                    "VALUES (3, 'Tabletten', '', '08:00', 'daily', '2026-10-23T06:00:00Z', 5, 10, 1, 6, 0, 'high', 'active')",
            )
            it.execSQL("INSERT INTO tags (id, name) VALUES (4, 'Gesundheit')")
            it.execSQL("INSERT INTO routine_tags (routine_id, tag_id) VALUES (3, 4)")
        }

        withMigratedDatabase { database ->
            assertEquals(listOf(4L), database.routines().tagIdsOf(3))
            assertEquals(emptyList<PlaceWithWifis>(), database.places().all())

            // A place deleted takes its WLANs along.
            val home = database.places().insert(Place(name = "Zuhause"))
            database.places().insertWifis(listOf(PlaceWifi(home, "FritzBox")))
            assertEquals(listOf("FritzBox"), database.places().all().single().ssids)
            database.places().delete(home)
            assertEquals(emptyList<PlaceWithWifis>(), database.places().all())
        }
    }

    @Test
    fun `version 10 moves to version 11 keeping each place and letting a WLAN be at several`() {
        createAtVersion(10) {
            it.execSQL("INSERT INTO places (id, name) VALUES (1, 'Uni')")
            it.execSQL("INSERT INTO places (id, name) VALUES (2, 'Arbeit')")
            it.execSQL("INSERT INTO place_wifis (place_id, ssid) VALUES (1, 'eduroam')")
        }

        withMigratedDatabase { database ->
            database.places().insertWifis(listOf(PlaceWifi(2, "eduroam")))
            assertEquals(
                listOf("Uni" to listOf("eduroam"), "Arbeit" to listOf("eduroam")),
                database.places().all().map { it.name to it.ssids },
            )
        }
    }

    @Test
    fun `version 11 moves to version 12 with no routine bound to a place and nothing waiting`() {
        createAtVersion(11) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, follow_up_count, " +
                    "follow_up_minutes, full_screen, window_hours, window_until_midnight, priority, status) " +
                    "VALUES (3, 'Tabletten', '', '08:00', 'daily', '2026-10-23T06:00:00Z', 3, 30, 0, 4, 0, 'normal', 'active')",
            )
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (9, 3, '2026-10-23', '08:00', 'open')")
            it.execSQL("INSERT INTO places (id, name) VALUES (1, 'Zuhause')")
        }

        withMigratedDatabase { database ->
            assertEquals(listOf(false), database.routines().occurrencesOn(3, LocalDate.parse("2026-10-23")).map { it.waiting })
            assertEquals(emptyList<Long>(), database.routines().placeIdsOf(3))

            // A place deleted is taken off the routines bound to it.
            database.routines().bind(3, listOf(1L))
            assertEquals(listOf(1L), database.routines().placeIdsOf(3))
            database.places().delete(1)
            assertEquals(emptyList<Long>(), database.routines().placeIdsOf(3))
        }
    }

    @Test
    fun `version 12 moves to version 13 keeping each place with its WLANs and no GPS area`() {
        createAtVersion(12) {
            it.execSQL("INSERT INTO places (id, name) VALUES (1, 'Zuhause')")
            it.execSQL("INSERT INTO place_wifis (place_id, ssid) VALUES (1, 'FritzBox')")
        }

        withMigratedDatabase { database ->
            val places = database.places().all()
            assertEquals(listOf(Triple("Zuhause", listOf("FritzBox"), null)), places.map { Triple(it.name, it.ssids, it.area) })

            val gym = Area(Coordinates(52.520008, 13.404954), radius = 150)
            database.places().insert(Place(name = "Gym", area = gym))
            assertEquals(listOf(null, gym), database.places().all().map { it.area })
        }
    }

    @Test
    fun `version 13 moves to version 14 with no to-dos that can then be saved with checklist and tags`() {
        createAtVersion(13) {
            it.execSQL("INSERT INTO tags (id, name) VALUES (1, 'Erledigungen')")
        }

        withMigratedDatabase { database ->
            assertEquals(emptyList<TodoWithDetails>(), database.allTodos())

            val id = database.todos().insert(Todo(title = "Steuer", description = "", dueDate = LocalDate.parse("2026-10-30")))
            database.todos().insertChecklistItems(listOf(TodoChecklistItem(todoId = id, position = 0, text = "Belege")))
            database.todos().tag(id, listOf(1L))
            val saved = database.allTodos().single()
            assertEquals(listOf("Belege"), saved.checklistItems.map { it.text })
            assertEquals(setOf(1L), saved.tagIds)

            // A tag deleted is taken off the to-dos.
            database.tags().delete(1)
            assertEquals(emptySet<Long>(), database.allTodos().single().tagIds)
        }
    }

    @Test
    fun `version 14 moves to version 15 where open to-dos with a time ahead remind at it and to-dos can be bound to places`() {
        createAtVersion(14) {
            it.execSQL("INSERT INTO places (id, name) VALUES (1, 'Zuhause')")
            val columns = "INSERT INTO todos (id, title, description, due_date, due_time, priority, done_at) VALUES"
            it.execSQL("$columns (1, 'Arzt', '', '2099-10-30', '09:00', 'normal', NULL)")
            it.execSQL("$columns (2, 'Müll', '', '2099-10-30', NULL, 'normal', NULL)")
            it.execSQL("$columns (3, 'Steuer', '', '2099-10-20', '09:00', 'normal', '2026-10-20T08:00:00Z')")
            it.execSQL("$columns (4, 'Vorbei', '', '2020-10-20', '09:00', 'normal', NULL)")
        }

        withMigratedDatabase { database ->
            val todos = database.allTodos().associateBy { it.todo.title }
            assertEquals(Reminding(remindsAtDueTime = true), todos.getValue("Arzt").todo.reminding)
            assertEquals(Reminding(), todos.getValue("Müll").todo.reminding)
            assertEquals(Reminding(), todos.getValue("Steuer").todo.reminding)
            assertEquals(Reminding(), todos.getValue("Vorbei").todo.reminding)

            database.todos().bind(1, listOf(1L))
            assertEquals(setOf(1L), database.allTodos().single { it.todo.id == 1L }.placeIds)

            // A place deleted is taken off the to-dos.
            database.places().delete(1)
            assertEquals(emptySet<Long>(), database.allTodos().single { it.todo.id == 1L }.placeIds)
        }
    }

    @Test
    fun `version 15 moves to version 16 where to-dos waiting for a place were not seen away yet`() {
        createAtVersion(15) {
            it.execSQL("INSERT INTO places (id, name) VALUES (1, 'Zuhause')")
            it.execSQL(
                "INSERT INTO todos (id, title, description, priority, reminds_at_due_time, waiting) " +
                    "VALUES (1, 'Post', '', 'normal', 0, 1)",
            )
            it.execSQL("INSERT INTO todo_places (todo_id, place_id) VALUES (1, 1)")
        }

        withMigratedDatabase { database ->
            val post = database.allTodos().single()
            assertEquals(Reminding(waiting = true), post.todo.reminding)
            assertEquals(setOf(1L), post.placeIds)
        }
    }

    @Test
    fun `version 16 moves to version 17 with no wishes that can then be saved with tags`() {
        createAtVersion(16) { it.execSQL("INSERT INTO tags (id, name) VALUES (1, 'Reisen')") }

        withMigratedDatabase { database ->
            assertEquals(emptyList<WishWithTags>(), database.wishes().observeAll().first())

            val id = database.wishes().insert(Wish(title = "Nordlichter sehen", description = "", period = "Winter 2027"))
            database.wishes().tag(id, listOf(1L))
            assertEquals(setOf(1L), database.wishes().observeAll().first().single().tagIds)

            // A tag deleted is taken off the wishes.
            database.tags().delete(1)
            assertEquals(emptySet<Long>(), database.wishes().observeAll().first().single().tagIds)
        }
    }

    @Test
    fun `version 17 moves to version 18 where wishes and to-dos hang under no goal yet and then can`() {
        createAtVersion(17) {
            it.execSQL("INSERT INTO wishes (id, title, description, period, status) VALUES (1, 'Arabisch A2', '', '', 'open')")
            it.execSQL(
                "INSERT INTO todos (id, title, description, priority, reminds_at_due_time, waiting, away) " +
                    "VALUES (1, 'Lehrbuch', '', 'normal', 0, 0, 0)",
            )
        }

        withMigratedDatabase { database ->
            assertEquals(null, database.wishes().get(1)?.parentId)
            assertEquals(null, database.todos().get(1)?.goalId)

            val a1 = database.wishes().insert(Wish(title = "A1 abschließen", description = "", period = "", parentId = 1))
            database.todos().update(checkNotNull(database.todos().get(1)).copy(goalId = a1))

            // A goal deleted takes its subgoals with it, and its to-dos hang under none.
            database.wishes().delete(1)
            assertEquals(null, database.wishes().get(a1))
            assertEquals(null, database.todos().get(1)?.goalId)
        }
    }

    @Test
    fun `version 18 moves to version 19 where no to-do comes again yet and then one can`() {
        createAtVersion(18) {
            it.execSQL(
                "INSERT INTO todos (id, title, description, due_date, priority, reminds_at_due_time, waiting, away) " +
                    "VALUES (1, 'Miete überweisen', '', '2026-11-01', 'normal', 0, 0, 0)",
            )
        }

        withMigratedDatabase { database ->
            val rent = checkNotNull(database.todos().get(1))
            assertEquals(null to null, rent.recurrence to rent.nextId)

            val next = database.todos().insert(rent.copy(id = 0, dueDate = LocalDate.parse("2026-12-01")))
            database.todos().update(rent.copy(recurrence = Recurrence.Monthly(1), nextId = next))
            assertEquals(Recurrence.Monthly(1) to next, database.todos().get(1)?.let { it.recurrence to it.nextId })

            // The next deleted, the one before came next for none.
            database.todos().delete(next)
            assertEquals(null, database.todos().get(1)?.nextId)
        }
    }

    @Test
    fun `version 19 moves to version 20 where routines hang under no goal yet and then can aim at something under one`() {
        createAtVersion(19) {
            it.execSQL("INSERT INTO wishes (id, title, description, period, status) VALUES (1, 'Wortschatz', '', '', 'open')")
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Vokabeln', '', '20:00', 'daily', '2026-10-01T00:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val routine = checkNotNull(database.routines().get(1))
            assertEquals(null to null, routine.goalId to routine.target)

            database.routines().update(routine.copy(goalId = 1, target = RoutineTarget.Streak(30)))
            assertEquals(listOf(1L), database.routines().withGoal(1).map { it.routine.id })
            assertEquals(RoutineTarget.Streak(30), database.routines().get(1)?.target)

            // A goal deleted leaves its routines at none.
            database.wishes().delete(1)
            assertEquals(null, database.routines().get(1)?.goalId)
        }
    }

    @Test
    fun `version 20 moves to version 21 where there are no notes yet and then notes in tabs`() {
        createAtVersion(20) {}

        withMigratedDatabase { database ->
            val notes = database.notes()
            assertEquals(emptyList<Any>(), notes.tabs())

            val arabic = notes.insertTab(NoteTab(name = "Arabisch", position = 0))
            val verbs = notes.insert(Note(title = "Verben", text = "**kataba**", tabId = arabic, changedAt = Instant.EPOCH))
            assertEquals(arabic, notes.get(verbs)?.tabId)

            // A tab deleted on its own leaves its notes in none, in "Allgemein".
            notes.deleteTab(arabic)
            assertEquals(null, notes.get(verbs)?.tabId)
        }
    }

    @Test
    fun `version 21 moves to version 22 where notes lie at the top of their tab and then can lie in folders`() {
        createAtVersion(21) {
            it.execSQL("INSERT INTO note_tabs (id, name, position) VALUES (1, 'Arabisch', 0)")
            it.execSQL("INSERT INTO notes (id, title, text, tab_id, changed_at) VALUES (1, 'Verben', '', 1, '2026-10-23T05:00:00Z')")
        }

        withMigratedDatabase { database ->
            val notes = database.notes()
            assertEquals(null to 0, notes.get(1)?.let { it.folderId to it.position })
            assertEquals(NoteSort.Changed, notes.tabs().single().sort)

            val grammar = notes.insertFolder(
                NoteFolder(name = "Grammatik", tabId = 1, parentId = null, position = 0, changedAt = Instant.EPOCH),
            )
            notes.moveNote(1, tabId = 1, folderId = grammar, position = 0)
            notes.sortFolder(grammar, NoteSort.Manual)
            assertEquals(grammar, notes.get(1)?.folderId)
            assertEquals(NoteSort.Manual, notes.folders().single().sort)
            notes.putGeneralTab(GeneralTab(sort = NoteSort.Name))
            assertEquals(NoteSort.Name, notes.generalTab()?.sort)

            // A tab deleted leaves its folders in none, in "Allgemein".
            notes.deleteTab(1)
            assertEquals(null, notes.folders().single().tabId)
        }
    }

    @Test
    fun `version 22 moves to version 23 where nothing is pinned nor linked yet and then a note can be`() {
        createAtVersion(22) {
            it.execSQL("INSERT INTO wishes (id, title, description, period, status) VALUES (1, 'Wortschatz', '', '', 'open')")
            it.execSQL("INSERT INTO notes (id, title, text, changed_at, position) VALUES (1, 'Verben', '', '2026-10-23T05:00:00Z', 0)")
        }

        withMigratedDatabase { database ->
            val notes = database.notes()
            assertEquals(false to false, notes.get(1)?.let { it.pinned to it.onToday })

            notes.pinNote(1, pinned = true)
            notes.pinOnToday(1, pinned = true)
            notes.linkGoals(1, listOf(1L))
            assertEquals(listOf("Verben"), notes.observeOnToday().first().map { it.title })
            assertEquals(listOf(1L), notes.goalIdsOf(1))

            // A goal deleted takes its links along.
            database.wishes().delete(1)
            assertEquals(emptyList<Long>(), notes.goalIdsOf(1))
        }
    }

    @Test
    fun `version 23 moves to version 24 where notes have no tags yet and then can have them`() {
        createAtVersion(23) {
            it.execSQL("INSERT INTO tags (id, name) VALUES (1, 'Sprachen')")
            it.execSQL("INSERT INTO notes (id, title, text, changed_at, position) VALUES (1, 'Verben', '', '2026-10-23T05:00:00Z', 0)")
        }

        withMigratedDatabase { database ->
            val notes = database.notes()
            assertEquals(emptyList<Long>(), notes.tagIdsOf(1))

            notes.tag(1, listOf(1L))
            assertEquals(listOf(1L), notes.tagIdsOf(1))

            // A tag deleted is taken off.
            database.tags().delete(1)
            assertEquals(emptyList<Long>(), notes.tagIdsOf(1))
        }
    }

    @Test
    fun `version 24 moves to version 25 where what was saved is without the characters that print nothing`() {
        createAtVersion(24) {
            it.execSQL(
                "INSERT INTO notes (id, title, text, changed_at, position) " +
                    "VALUES (1, 'Ein' || char(8203) || 'kauf', 'Ha' || char(173) || 'fer', '2026-10-23T05:00:00Z', 0)",
            )
        }

        withMigratedDatabase { database ->
            assertEquals("Einkauf" to "Hafer", database.notes().get(1)?.let { it.title to it.text })
        }
    }

    @Test
    fun `version 25 moves to version 26 where no series ends yet and a lone to-do is the first of its own`() {
        createAtVersion(25) {
            it.execSQL(
                "INSERT INTO todos (id, title, description, due_date, priority, reminds_at_due_time, waiting, away, recurrence) " +
                    "VALUES (1, 'Putzen', '', '2026-10-24', 'normal', 0, 0, 0, 'weekdays:6')",
            )
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Kur', '', '08:00', 'daily', '2026-10-01T00:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val cleaning = checkNotNull(database.todos().get(1))
            assertEquals(Triple(null, null, 1), Triple(cleaning.endsAfter, cleaning.endsOn, cleaning.seriesNumber))
            assertEquals(null, database.routines().get(1)?.endsOn)

            database.todos().update(cleaning.copy(endsAfter = 4))
            assertEquals(4, database.todos().get(1)?.endsAfter)
        }
    }

    @Test
    fun `version 26 moves to version 27 where each to-do shows on its day only and then one can show before`() {
        createAtVersion(26) {
            it.execSQL(
                "INSERT INTO todos (id, title, description, due_date, priority, reminds_at_due_time, waiting, away, series_number) " +
                    "VALUES (1, 'Geschenk', '', '2026-10-27', 'normal', 0, 0, 0, 1)",
            )
        }

        withMigratedDatabase { database ->
            val gift = checkNotNull(database.todos().get(1))
            assertEquals(null, gift.showsDaysBefore)

            database.todos().update(gift.copy(showsDaysBefore = 3))
            assertEquals(3, database.todos().get(1)?.showsDaysBefore)
        }
    }

    @Test
    fun `version 27 moves to version 28 where the household book is empty and then takes bookings`() {
        createAtVersion(27) {}

        withMigratedDatabase { database ->
            val ledger = Ledger({ database }, java.time.Clock.systemDefaultZone())
            val food = ledger.categories().first().first { it.name == "Lebensmittel" }
            val saved = ledger.save(BookingEditing.New, BookingDraft(BookingKind.Expense, "12,50", LocalDate.parse("2026-10-23"), food.id))
            val id = (saved as Saving.Saved).id
            assertEquals(1_250L, ledger.get(id)?.amountCents)
        }
    }

    @Test
    fun `version 28 moves to version 29 where bookings came from no fixed one and then one can be entered`() {
        createAtVersion(28) {
            it.execSQL("INSERT INTO ledger_categories (id, kind, name, is_other) VALUES (1, 'expense', 'Wohnen', 0)")
            it.execSQL(
                "INSERT INTO bookings (id, amount_cents, date, category_id, description) VALUES (1, 85000, '2026-10-01', 1, 'Miete')",
            )
        }

        withMigratedDatabase { database ->
            assertEquals(null, database.ledger().get(1)?.recurringId)
            val ledger = Ledger({ database }, java.time.Clock.systemDefaultZone())
            val first = java.time.YearMonth.of(2026, 10)
            val draft = RecurringDraft(BookingKind.Expense, "850", 1, "Miete", BookingInterval.Monthly, 1, first)
            val id = ledger.createTemplate(draft)
            assertEquals(id, database.ledger().templates().single().id)
        }
    }

    @Test
    fun `version 29 moves to version 30 where every month is open and then one can be closed`() {
        createAtVersion(29) {}

        withMigratedDatabase { database ->
            val september = java.time.YearMonth.of(2026, 9)
            database.ledger().close(ClosedMonth(september))
            assertEquals(listOf(ClosedMonth(september)), database.ledger().closed())
        }
    }

    @Test
    fun `version 30 moves to version 31 where nothing was skipped and then a skipped one is kept`() {
        createAtVersion(30) {
            it.execSQL("INSERT INTO ledger_categories (id, kind, name, is_other) VALUES (1, 'expense', 'Wohnen', 0)")
            it.execSQL(
                "INSERT INTO recurring_bookings (id, amount_cents, category_id, description, interval, day, first_month) " +
                    "VALUES (1, 85000, 1, 'Miete', 'monthly', 1, '2026-09')",
            )
        }

        withMigratedDatabase { database ->
            val skipped = SkippedEntry(1, LocalDate.parse("2026-09-01"))
            database.ledger().insertSkipped(listOf(skipped))
            assertEquals(listOf(skipped), database.ledger().skippedBetween(LocalDate.parse("2026-09-01"), LocalDate.parse("2026-09-30")))
        }
    }

    @Test
    fun `version 31 moves to version 32 where no category has a budget and then one closed keeps its budget`() {
        createAtVersion(31) {
            it.execSQL("INSERT INTO ledger_categories (id, kind, name, is_other) VALUES (1, 'expense', 'Lebensmittel', 0)")
        }

        withMigratedDatabase { database ->
            assertEquals(null, database.ledger().category(1)?.budgetCents)
            database.ledger().setBudget(1, 30_000)
            val september = java.time.YearMonth.of(2026, 9)
            database.ledger().close(ClosedMonth(september))
            database.ledger().keepBudgets(september)
            assertEquals(listOf(ClosedBudget(september, 1, 30_000)), database.ledger().observeClosedBudgets(september).first())
        }
    }

    @Test
    fun `version 32 moves to version 33 where no to-do has a full-screen alarm and then one can`() {
        createAtVersion(32) {
            it.execSQL(
                "INSERT INTO todos (id, title, description, priority, reminds_at_due_time, waiting, away, series_number) " +
                    "VALUES (1, 'Arzt anrufen', '', 'normal', 0, 0, 0, 1)",
            )
        }

        withMigratedDatabase { database ->
            val call = checkNotNull(database.todos().get(1))
            assertEquals(false, call.style.fullScreen)

            database.todos().update(call.copy(style = call.style.copy(fullScreen = true)))
            assertEquals(true, database.todos().get(1)?.style?.fullScreen)
        }
    }

    @Test
    fun `version 33 moves to version 34 where no to-do wakes and then one can`() {
        createAtVersion(33) {
            it.execSQL(
                "INSERT INTO todos (id, title, description, due_date, priority, reminds_at_due_time, waiting, away, series_number, " +
                    "full_screen) VALUES (1, 'Müll', '', '2026-10-30', 'normal', 0, 0, 0, 1, 0)",
            )
        }

        withMigratedDatabase { database ->
            val bins = checkNotNull(database.todos().get(1))
            assertEquals(null, bins.wake)
            assertEquals(false, bins.reminding.remindsAtWakeTime)

            database.todos().update(bins.withWake(WakeTime.Before(1, LocalTime.of(18, 0))))
            assertEquals(WakeTime.Before(1, LocalTime.of(18, 0)), database.todos().get(1)?.wake)
        }
    }

    @Test
    fun `version 34 moves to version 35 where no routine or to-do shows its name on the lock screen and then one can`() {
        createAtVersion(34) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Vitamine', '', '07:30', 'daily', '2026-10-23T06:00:00Z')",
            )
            it.execSQL(
                "INSERT INTO todos (id, title, description, priority, reminds_at_due_time, waiting, away, series_number, " +
                    "full_screen, reminds_at_wake_time) VALUES (1, 'Arzt anrufen', '', 'normal', 0, 0, 0, 1, 0, 0)",
            )
        }

        withMigratedDatabase { database ->
            val vitamins = checkNotNull(database.routines().get(1))
            val call = checkNotNull(database.todos().get(1))
            assertEquals(false, vitamins.style.nameOnLockScreen)
            assertEquals(false, call.style.nameOnLockScreen)

            database.routines().update(vitamins.copy(style = vitamins.style.copy(nameOnLockScreen = true)))
            database.todos().update(call.copy(style = call.style.copy(nameOnLockScreen = true)))
            assertEquals(true, database.routines().get(1)?.style?.nameOnLockScreen)
            assertEquals(true, database.todos().get(1)?.style?.nameOnLockScreen)
        }
    }

    @Test
    fun `version 35 moves to version 36 where every routine and to-do has the default tone and then one can have its own`() {
        createAtVersion(35) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Vitamine', '', '07:30', 'daily', '2026-10-23T06:00:00Z')",
            )
            it.execSQL(
                "INSERT INTO todos (id, title, description, priority, reminds_at_due_time, waiting, away, series_number, " +
                    "full_screen, reminds_at_wake_time, name_on_lock_screen) VALUES (1, 'Arzt anrufen', '', 'normal', 0, 0, 0, 1, 0, 0, 0)",
            )
        }

        withMigratedDatabase { database ->
            val vitamins = checkNotNull(database.routines().get(1))
            val call = checkNotNull(database.todos().get(1))
            assertEquals(Tone.Standard, vitamins.style.tone)
            assertEquals(Tone.Standard, call.style.tone)

            val morning = Tone.Of("content://media/internal/audio/media/12")
            database.routines().update(vitamins.copy(style = vitamins.style.copy(tone = morning)))
            database.todos().update(call.copy(style = call.style.copy(tone = Tone.Silent)))
            assertEquals(morning, database.routines().get(1)?.style?.tone)
            assertEquals(Tone.Silent, database.todos().get(1)?.style?.tone)
        }
    }

    @Test
    fun `version 36 moves to version 37 where no routine is coupled and then two can be`() {
        createAtVersion(36) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Tabletten zu Hause', '', '08:00', 'daily', '2026-10-23T06:00:00Z')",
            )
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (2, 'Tabletten auf der Arbeit', '', '09:00', 'daily', '2026-10-23T06:00:00Z')",
            )
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (1, 2, '2026-10-23', '09:00', 'skipped')")
        }

        withMigratedDatabase { database ->
            assertEquals(null, database.routines().get(1)?.coupling)
            assertEquals(null, database.routines().occurrence(1)?.coveredBy)

            database.routines().setCoupling(listOf(1L, 2L), 1)
            assertEquals(listOf(1L, 2L), database.routines().inCoupling(1).sorted())
        }
    }

    @Test
    fun `version 37 moves to version 38 where no month has an opening balance and then one can`() {
        createAtVersion(37) {
            it.execSQL("INSERT INTO ledger_closed_months (month) VALUES ('2026-09')")
        }

        withMigratedDatabase { database ->
            val october = YearMonth.of(2026, 10)
            assertEquals(null, database.ledger().opening(october))

            database.ledger().setOpening(OpeningBalance(october, -8_520, carried = true))
            assertEquals(OpeningBalance(october, -8_520, carried = true), database.ledger().opening(october))
        }
    }

    @Test
    fun `version 38 moves to version 39 where no fixed booking ends and then one can`() {
        createAtVersion(38) {
            it.execSQL("INSERT INTO ledger_categories (id, kind, name, is_other) VALUES (1, 'expense', 'Wohnen', 0)")
            it.execSQL(
                "INSERT INTO recurring_bookings (id, amount_cents, category_id, description, interval, day, first_month) " +
                    "VALUES (1, 85000, 1, 'Miete', 'monthly', 1, '2026-10')",
            )
        }

        withMigratedDatabase { database ->
            val rent = checkNotNull(database.ledger().template(1))
            assertEquals(RecurrenceEnd.Never, rent.end)

            database.ledger().updateTemplate(rent.copy(endsAfter = 12))
            assertEquals(RecurrenceEnd.AfterTimes(12), database.ledger().template(1)?.end)
        }
    }

    @Test
    fun `version 39 moves to version 40 where no month has a budget of its own and then one can`() {
        createAtVersion(39) {
            it.execSQL("INSERT INTO ledger_categories (id, kind, name, is_other, budget_cents) VALUES (1, 'expense', 'Lebensmittel', 0, 30000)")
        }

        withMigratedDatabase { database ->
            val december = YearMonth.of(2026, 12)
            assertEquals(emptyList<MonthBudget>(), database.ledger().observeMonthBudgets(december).first())

            database.ledger().setMonthBudget(MonthBudget(december, 1, 45_000))
            assertEquals(MonthBudget(december, 1, 45_000), database.ledger().monthBudget(december, 1))
        }
    }

    @Test
    fun `version 40 moves to version 41 where no note or folder is archived and then one can be`() {
        createAtVersion(40) {
            it.execSQL(
                "INSERT INTO note_folders (id, name, tab_id, parent_id, position, sort, changed_at, pinned) " +
                    "VALUES (1, 'Grammatik', NULL, NULL, 0, 'changed', '2026-10-23T05:00:00Z', 0)",
            )
            it.execSQL(
                "INSERT INTO notes (id, title, text, tab_id, changed_at, folder_id, position, pinned, on_today) " +
                    "VALUES (1, 'Verben', '', NULL, '2026-10-23T05:00:00Z', 1, 0, 0, 0)",
            )
        }

        withMigratedDatabase { database ->
            assertEquals(null, database.notes().get(1)?.archivedAt)
            assertEquals(listOf(null), database.notes().folders().map { it.archivedAt })

            database.notes().archiveFolder(1, Instant.parse("2026-11-02T12:00:00Z"))
            assertEquals(Instant.parse("2026-11-02T12:00:00Z"), database.notes().folders().single().archivedAt)
        }
    }

    @Test
    fun `version 41 moves to version 42 where months closed keep no total budget and then one can be set`() {
        createAtVersion(41) {
            it.execSQL("INSERT INTO ledger_closed_months (month) VALUES ('2026-09')")
        }

        withMigratedDatabase { database ->
            val ledger = database.ledger()
            assertEquals(listOf(ClosedMonth(YearMonth.of(2026, 9), totalBudgetCents = null)), ledger.closed())
            assertEquals(null, ledger.standardTotal())

            ledger.setStandardTotal(StandardTotalBudget.of(TotalBudget.FromIncome(10_000)))
            ledger.setMonthTotal(MonthTotalBudget.of(YearMonth.of(2026, 12), TotalBudget.Fixed(150_000)))
            assertEquals(TotalBudget.FromIncome(10_000), ledger.standardTotal()?.budget)
            assertEquals(TotalBudget.Fixed(150_000), ledger.monthTotal(YearMonth.of(2026, 12))?.budget)
        }
    }

    @Test
    fun `version 42 moves to version 43 without Abos and then one can be linked to a fixed booking`() {
        createAtVersion(42) {
            it.execSQL("INSERT INTO ledger_categories (id, kind, name, is_other, budget_cents) VALUES (1, 'expense', 'Freizeit', 0, NULL)")
            it.execSQL(
                "INSERT INTO recurring_bookings (id, amount_cents, category_id, description, interval, day, first_month) " +
                    "VALUES (7, 1299, 1, 'Streaming', 'monthly', 1, '2026-12')",
            )
        }

        withMigratedDatabase { database ->
            val dao = database.subscriptions()
            assertEquals(null, dao.ofRecurring(7))

            val id = dao.insert(Subscription(name = "Streaming", recurringId = 7, cancelBy = LocalDate.parse("2027-01-31")))
            assertEquals(id, dao.ofRecurring(7)?.id)
        }
    }

    @Test
    fun `version 43 moves to version 44 where the Abos there remind at all their times and then one can count from a moment`() {
        createAtVersion(43) {
            it.execSQL(
                "INSERT INTO subscriptions (id, name, note, cancel_by, lead_days, runs_on) VALUES (1, 'Streaming', '', '2027-01-31', 14, 0)",
            )
        }

        withMigratedDatabase { database ->
            val dao = database.subscriptions()
            assertEquals(null, dao.get(1)?.remindsFrom)

            dao.update(checkNotNull(dao.get(1)).copy(remindsFrom = Instant.parse("2026-11-12T10:00:00Z")))
            assertEquals(Instant.parse("2026-11-12T10:00:00Z"), dao.get(1)?.remindsFrom)
        }
    }

    @Test
    fun `version 44 moves to version 45 without languages and then a lesson can be held with its language kept while it is there`() {
        createAtVersion(44) {}

        withMigratedDatabase { database ->
            val dao = database.languages()
            assertEquals(emptyList<Language>(), dao.languages())

            val arabic = dao.insertLanguage(Language(name = "Arabisch"))
            val amal = dao.insertTeacher(Teacher(name = "Amal"))
            dao.insertTeaching(listOf(TeacherLanguage(amal, arabic)))
            val lesson = dao.insertLesson(Lesson(date = LocalDate.parse("2026-11-12"), minutes = 45, languageId = arabic, teacherId = amal))
            assertEquals(45, dao.lesson(lesson)?.minutes)
            assertEquals(listOf(arabic), dao.languagesOf(amal))
            assertTrue(runCatching { dao.deleteLanguage(arabic) }.isFailure)
        }
    }

    @Test
    fun `version 45 moves to version 46 without topics and then a lesson treats one which an exam deleted leaves without it`() {
        createAtVersion(45) {}

        withMigratedDatabase { database ->
            val dao = database.languages()
            val arabic = dao.insertLanguage(Language(name = "Arabisch"))
            val amal = dao.insertTeacher(Teacher(name = "Amal"))
            val lesson = dao.insertLesson(Lesson(date = LocalDate.parse("2026-11-12"), minutes = 45, languageId = arabic, teacherId = amal))
            val exam = dao.insertExam(Exam(languageId = arabic, name = "A2", date = LocalDate.parse("2026-12-25")))
            val verbs = dao.insertTopic(Topic(languageId = arabic, name = "Verben", examId = exam))
            dao.insertLessonTopics(listOf(LessonTopic(lesson, verbs)))
            assertEquals(listOf(verbs), dao.topicsOfLesson(lesson))

            dao.deleteExam(exam)
            assertEquals(null, dao.topic(verbs)?.examId)
            dao.deleteLesson(lesson)
            assertEquals(emptyList<Long>(), dao.topicsOfLesson(lesson))
        }
    }

    @Test
    fun `version 46 moves to version 47 without attachments and then a lesson has one that goes with it`() {
        createAtVersion(46) {}

        withMigratedDatabase { database ->
            val dao = database.languages()
            val arabic = dao.insertLanguage(Language(name = "Arabisch"))
            val amal = dao.insertTeacher(Teacher(name = "Amal"))
            val lesson = dao.insertLesson(Lesson(date = LocalDate.parse("2026-11-12"), minutes = 45, languageId = arabic, teacherId = amal))
            val file = "0f8fad5b-d9cb-469f-a165-70867728950e.att"
            dao.insertAttachments(listOf(LessonAttachment(lessonId = lesson, kind = AttachmentKind.Pdf, file = file, bytes = 10, name = "a.pdf", position = 0)))
            assertEquals(listOf(file), database.vault().owned())

            dao.deleteLesson(lesson)
            assertEquals(emptyList<String>(), database.vault().owned())
        }
    }

    @Test
    fun `version 47 moves to version 48 with exams at no goal and then one is part of a goal until that goes`() {
        createAtVersion(47) {
            it.execSQL("INSERT INTO languages (id, name, archived) VALUES (1, 'Arabisch', 0)")
            it.execSQL("INSERT INTO exams (id, language_id, name, date, taken, result) VALUES (1, 1, 'A2', '2026-12-25', 0, '')")
        }

        withMigratedDatabase { database ->
            val dao = database.languages()
            assertEquals(null, dao.exam(1)?.goalId)
            val goal = database.wishes().insert(Wish(title = "A2 erreichen", description = "", period = ""))
            dao.updateExam(checkNotNull(dao.exam(1)).copy(goalId = goal))
            assertEquals(goal, dao.exam(1)?.goalId)

            database.wishes().delete(goal)
            assertEquals(null, dao.exam(1)?.goalId)
        }
    }

    @Test
    fun `version 48 moves to version 49 with the inbox empty and then a thought is kept in it`() {
        createAtVersion(48) {}

        withMigratedDatabase { database ->
            val dao = database.inbox()
            assertEquals(emptyList<InboxEntry>(), dao.observeAll().first())
            val id = dao.insert(InboxEntry(text = "Zahnarzt anrufen", capturedAt = Instant.parse("2026-11-13T08:00:00Z")))
            assertEquals("Zahnarzt anrufen", dao.find(id)?.text)
        }
    }

    @Test
    fun `version 49 moves to version 50 with no run started and then the first start of a run is kept`() {
        createAtVersion(49) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, status, planned_from) " +
                    "VALUES (1, 'Morgens', '', '08:00', 'daily', 'active', '2026-11-01T00:00:00Z')",
            )
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (1, 1, '2026-11-14', '08:00', 'open')")
        }

        withMigratedDatabase { database ->
            val dao = database.routines()
            assertEquals(null, dao.occurrence(1)?.runStartedAt)
            dao.startRun(1, Instant.parse("2026-11-14T07:00:00Z"))
            dao.startRun(1, Instant.parse("2026-11-14T07:05:00Z"))
            assertEquals(Instant.parse("2026-11-14T07:00:00Z"), dao.occurrence(1)?.runStartedAt)
        }
    }

    @Test
    fun `version 50 moves to version 51 with items without minutes and no run and then both are kept`() {
        createAtVersion(50) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, status, planned_from) " +
                    "VALUES (1, 'Morgens', '', '08:00', 'daily', 'active', '2026-11-01T00:00:00Z')",
            )
            it.execSQL("INSERT INTO checklist_items (id, routine_id, position, text) VALUES (1, 1, 0, 'Wasser')")
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (1, 1, '2026-11-14', '08:00', 'open')")
        }

        withMigratedDatabase { database ->
            val dao = database.routines()
            assertEquals(listOf<Int?>(null), dao.checklist(1).map { it.minutes })
            dao.updateChecklistItems(dao.checklist(1).map { it.copy(minutes = 5) })
            assertEquals(listOf<Int?>(5), dao.checklist(1).map { it.minutes })

            val runs = database.runs()
            assertEquals(emptyList<RunWithStart>(), runs.runs())
            runs.save(RunRow(occurrenceId = 1, routineId = 1, stepItemId = 1, stepStartedAt = Instant.parse("2026-11-14T07:00:00Z")))
            assertEquals(1L, runs.runs().single().row.stepItemId)
            dao.deleteOccurrences(listOf(1))
            assertEquals(emptyList<RunWithStart>(), runs.runs())
        }
    }

    @Test
    fun `version 51 moves to version 52 with no cards and ten new a day and then a card and an answer are kept`() {
        createAtVersion(51) {
            it.execSQL("INSERT INTO languages (id, name, archived) VALUES (1, 'Arabisch', 0)")
        }

        withMigratedDatabase { database ->
            assertEquals(10, database.languages().language(1)?.newCardsPerDay)
            val cards = database.cards()
            assertEquals(emptyList<Card>(), cards.of(1))
            val id = cards.insert(Card(languageId = 1, front = "كتاب", back = "Buch"))
            cards.insert(CardReview(cardId = id, at = Instant.parse("2026-11-14T07:00:00Z"), grade = 3))
            assertEquals("Buch", cards.card(id)?.back)
            assertEquals(listOf(3), cards.reviewsOf(id).map { it.grade })
            cards.delete(id)
            assertEquals(emptyList<CardReview>(), cards.reviewsOf(id))
        }
    }

    @Test
    fun `version 52 moves to version 53 with no routine done by cards and no Karten-Ziel and then both are kept`() {
        createAtVersion(52) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day) VALUES (1, 'Arabisch', 0, 10)")
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, status, planned_from) " +
                    "VALUES (1, 'Vokabeln', '', '08:00', 'daily', 'active', '2026-11-01T00:00:00Z')",
            )
            it.execSQL("INSERT INTO wishes (id, title, description, period, status) VALUES (1, 'Wortschatz', '', '', 'open')")
        }

        withMigratedDatabase { database ->
            val routines = database.routines()
            assertEquals(null, routines.get(1)?.vocabularyLanguageId)
            routines.update(checkNotNull(routines.get(1)).copy(vocabularyLanguageId = 1))
            assertEquals(1L, routines.get(1)?.vocabularyLanguageId)

            val cards = database.cards()
            assertEquals(null, cards.goal(1))
            cards.setGoal(CardGoal(goalId = 1, languageId = 1, count = 1000))
            assertEquals(1000, cards.goal(1)?.count)
            database.wishes().delete(1)
            assertEquals(null, cards.goal(1))
        }
    }

    @Test
    fun `version 53 moves to version 54 with the to-dos kept and read by when they were ticked off`() {
        createAtVersion(53) {
            it.execSQL("INSERT INTO todos (id, title, description, priority, done_at) VALUES (1, 'Müll', '', 'normal', NULL)")
            it.execSQL(
                "INSERT INTO todos (id, title, description, priority, done_at) VALUES (2, 'Arzt', '', 'normal', '2026-11-13T09:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val todos = database.todos()
            assertEquals(listOf(1L), todos.open().map { it.todo.id })
            assertEquals(1, todos.observeArchivedCount().first())
            assertEquals(listOf(Instant.parse("2026-11-13T09:00:00Z")), todos.doneSince(Instant.parse("2026-11-13T00:00:00Z")))
            val indices = database.openHelper.readableDatabase.query("PRAGMA index_list(`todos`)").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name"))) }
            }
            assertTrue("index_todos_done_at" in indices)
        }
    }

    @Test
    fun `version 54 moves to version 55 with the cards asked from their front only and then a card asked both ways is kept`() {
        createAtVersion(54) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day) VALUES (1, 'Arabisch', 0, 10)")
            it.execSQL(
                "INSERT INTO cards (id, language_id, front, back, transcription, note, stability, difficulty, first_review, last_review, due, interval) " +
                    "VALUES (1, 1, 'kitab', 'Buch', '', '', 30.0, 5.0, '2026-10-01', '2026-11-01', '2026-12-01', 30)",
            )
            it.execSQL("INSERT INTO card_reviews (id, card_id, at, grade) VALUES (1, 1, '2026-11-01T07:00:00Z', 3)")
        }

        withMigratedDatabase { database ->
            val cards = database.cards()
            val book = checkNotNull(cards.cardWithPrompts(1))
            assertEquals(false, book.card.bothWays)
            assertEquals(null, book.prompt(de.emilyshub.languages.CardPrompt.BACK))
            assertEquals(listOf(false), cards.reviewsOf(1).map { it.reverse })
            assertEquals("sure from its front", 1, cards.sureCount(1))

            cards.update(book.card.copy(bothWays = true))
            cards.insertPrompt(
                de.emilyshub.languages.CardPrompt(
                    cardId = 1,
                    promptKey = de.emilyshub.languages.CardPrompt.BACK,
                    position = 1,
                    interval = 2,
                    due = LocalDate.parse("2026-11-20"),
                ),
            )
            cards.insert(CardReview(cardId = 1, at = Instant.parse("2026-11-18T07:00:00Z"), grade = 3, reverse = true))
            assertEquals(LocalDate.parse("2026-11-20"), cards.cardWithPrompts(1)?.prompt(de.emilyshub.languages.CardPrompt.BACK)?.due)
            assertEquals(listOf(false, true), cards.reviewsOf(1).map { it.reverse })
            assertEquals("sure only both ways", 0, cards.sureCount(1))
        }
    }

    @Test
    fun `version 55 moves to version 56 with no voice for the languages there and then one chosen is kept`() {
        createAtVersion(55) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day) VALUES (1, 'Arabisch', 0, 10)")
        }

        withMigratedDatabase { database ->
            val languages = database.languages()
            assertEquals(null, languages.language(1)?.voice)
            languages.setVoice(1, "ar-xa-x-arc-local")
            assertEquals("ar-xa-x-arc-local", languages.language(1)?.voice)
        }
    }

    @Test
    fun `version 56 moves to version 57 with no example on the cards there and then one written is kept`() {
        createAtVersion(56) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day) VALUES (1, 'Arabisch', 0, 10)")
            it.execSQL("INSERT INTO cards (id, language_id, front, back, transcription, note) VALUES (1, 1, 'kitab', 'Buch', '', '')")
        }

        withMigratedDatabase { database ->
            val cards = database.cards()
            val book = checkNotNull(cards.card(1))
            assertEquals("", book.example)
            cards.update(book.copy(example = "Das ist ein kitab."))
            assertEquals("Das ist ein kitab.", cards.card(1)?.example)
        }
    }

    @Test
    fun `version 57 moves to version 58 with the languages there uncovered and then one typed is kept`() {
        createAtVersion(57) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day) VALUES (1, 'Arabisch', 0, 10)")
        }

        withMigratedDatabase { database ->
            val languages = database.languages()
            assertEquals(false, languages.language(1)?.typedAnswers)
            languages.setTypedAnswers(1, typed = true)
            assertEquals(true, languages.language(1)?.typedAnswers)
        }
    }

    @Test
    fun `version 58 moves to version 59 with the languages there asked with their vowel marks and then one without is kept`() {
        createAtVersion(58) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers) VALUES (1, 'Arabisch', 0, 10, 0)")
        }

        withMigratedDatabase { database ->
            val languages = database.languages()
            assertEquals(VowelMarksHidden.Never, languages.language(1)?.vowelMarksHidden)
            languages.setVowelMarksHidden(1, VowelMarksHidden.Always)
            assertEquals(VowelMarksHidden.Always, languages.language(1)?.vowelMarksHidden)
        }
    }

    @Test
    fun `version 59 moves to version 60 without limits and with answers that tell nothing of them and then both are kept`() {
        createAtVersion(59) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers, hide_vowel_marks) VALUES (1, 'Arabisch', 0, 10, 0, 0)")
            it.execSQL("INSERT INTO cards (id, language_id, front, back, transcription, note) VALUES (1, 1, 'kitab', 'Buch', '', '')")
            it.execSQL("INSERT INTO card_reviews (id, card_id, at, grade, reverse) VALUES (1, 1, '2026-11-20T09:00:00Z', 3, 0)")
        }

        withMigratedDatabase { database ->
            val languages = database.languages()
            assertEquals(null, languages.language(1)?.dailyLimit)
            languages.setDailyLimit(1, 50)
            assertEquals(50, languages.language(1)?.dailyLimit)

            val cards = database.cards()
            val old = cards.reviewsOf(1).single()
            assertEquals(false to false, old.wasDue to old.inWorkload)
            assertEquals(null, cards.settings())
            cards.setSettings(CardSettings(dailyLimit = 200))
            assertEquals(200, cards.settings()?.dailyLimit)
        }
    }

    @Test
    fun `version 60 moves to version 61 with the to-dos due on their day only and then one due over a weekend is kept`() {
        createAtVersion(60) {
            it.execSQL("INSERT INTO todos (id, title, description, due_date, priority) VALUES (1, 'Fenster', '', '2026-10-24', 'normal')")
        }

        withMigratedDatabase { database ->
            val todos = database.todos()
            val window = checkNotNull(todos.get(1))
            assertEquals(null, window.dueUntil)
            todos.update(window.copy(dueUntil = LocalDate.parse("2026-10-25")))
            assertEquals(LocalDate.parse("2026-10-25"), todos.get(1)?.dueUntil)
        }
    }

    @Test
    fun `version 61 moves to version 62 without reasons and then one is kept in its place`() {
        createAtVersion(61) {}

        withMigratedDatabase { database ->
            val dao = database.reasons()
            assertEquals(emptyList<Reason>(), dao.all())
            val id = dao.insert(Reason(text = "Lina", position = -1))
            assertEquals(Reason(id, "Lina", -1), dao.find(id))
        }
    }

    @Test
    fun `version 62 moves to version 63 with the reasons without photos and then one is kept with one`() {
        createAtVersion(62) {
            it.execSQL("INSERT INTO reasons (id, text, position) VALUES (1, 'Lina', 0)")
        }

        withMigratedDatabase { database ->
            val dao = database.reasons()
            val lina = checkNotNull(dao.find(1))
            assertEquals(null, lina.photo)
            dao.update(lina.copy(photo = "0b8c3f3e-1d2a-4c5b-9e6f-7a8b9c0d1e2f.att"))
            assertEquals("0b8c3f3e-1d2a-4c5b-9e6f-7a8b9c0d1e2f.att", dao.find(1)?.photo)
        }
    }

    @Test
    fun `version 63 moves to version 64 with the reasons looking as Standard and then a look of their own is kept`() {
        createAtVersion(63) {
            it.execSQL("INSERT INTO reasons (id, text, position, photo) VALUES (1, 'Lina', 0, NULL)")
        }

        withMigratedDatabase { database ->
            val dao = database.reasons()
            val lina = checkNotNull(dao.find(1))
            assertEquals(ReasonLook(), lina.look)
            val look = ReasonLook(ReasonFont.Hand, ReasonSize.Small, ReasonColor.Yellow1, ReasonColor.Purple4)
            dao.update(lina.lookingAs(look))
            assertEquals(look, dao.find(1)?.look)
        }
    }

    @Test
    fun `version 64 moves to version 65 with the cards keyed by no vocable and then a key is kept`() {
        createAtVersion(64) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers, hide_vowel_marks) VALUES (1, 'Arabisch', 0, 10, 0, 0)")
            it.execSQL("INSERT INTO cards (id, language_id, front, back, transcription, note) VALUES (1, 1, 'kitab', 'Buch', '', '')")
        }

        withMigratedDatabase { database ->
            val cards = database.cards()
            val book = checkNotNull(cards.card(1))
            assertEquals(null, book.vocabKey)
            cards.update(book.copy(vocabKey = "v0001"))
            assertEquals("v0001", cards.card(1)?.vocabKey)
        }
    }

    @Test
    fun `version 65 moves to version 66 without Schontage and the routines resting on one and then both are kept`() {
        createAtVersion(65) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Medikamente', '', '08:00', 'daily', '2026-10-01T06:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val routines = database.routines()
            val medicine = checkNotNull(routines.get(1))
            assertEquals(false, medicine.onRestDays)
            assertEquals(false, routines.isRestDay(LocalDate.parse("2026-10-23")))
            routines.update(medicine.copy(onRestDays = true))
            routines.insertRestDay(RestDay(LocalDate.parse("2026-10-23")))
            assertEquals(true, routines.get(1)?.onRestDays)
            assertEquals(true, routines.isRestDay(LocalDate.parse("2026-10-23")))
        }
    }

    @Test
    fun `version 66 moves to version 67 with the routines opening nothing in Tracking and then one opening an entry is kept`() {
        createAtVersion(66) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Abendeintrag', '', '20:00', 'daily', '2026-10-01T06:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val routines = database.routines()
            val evening = checkNotNull(routines.get(1))
            assertEquals(null, evening.opensTracking)
            routines.update(evening.copy(opensTracking = OpensTracking.Evening))
            assertEquals(OpensTracking.Evening, routines.get(1)?.opensTracking)
        }
    }

    @Test
    fun `version 67 moves to version 68 with the cards without a root and the languages as their names say and then both are kept`() {
        createAtVersion(67) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers, hide_vowel_marks) VALUES (1, 'Arabisch', 0, 10, 0, 0)")
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers, hide_vowel_marks) VALUES (2, 'Thai', 0, 10, 0, 0)")
            it.execSQL("INSERT INTO cards (id, language_id, front, back, transcription, note) VALUES (1, 1, 'kitab', 'Buch', '', 'Wurzel k-t-b')")
        }

        withMigratedDatabase { database ->
            val cards = database.cards()
            val book = checkNotNull(cards.card(1))
            assertEquals("", book.root)
            assertEquals("Wurzel k-t-b", book.note)
            cards.update(book.copy(root = "k-t-b"))
            assertEquals("k-t-b", cards.card(1)?.root)
            val languages = database.languages()
            assertEquals(listOf(true, false), listOf(1L, 2L).map { checkNotNull(languages.language(it)).rootsShown })
            languages.setShowRoots(2, true)
            assertEquals(true, languages.language(2)?.showRoots)
        }
    }

    @Test
    fun `version 68 moves to version 69 with the vowel marks left out always where they were and else never and then a choice is kept`() {
        createAtVersion(68) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers, hide_vowel_marks) VALUES (1, 'Arabisch', 0, 10, 0, 1)")
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, typed_answers, hide_vowel_marks) VALUES (2, 'Persisch', 0, 10, 0, 0)")
            it.execSQL("INSERT INTO cards (id, language_id, front, back, transcription, note) VALUES (1, 1, 'كِتَاب', 'Buch', '', '')")
        }

        withMigratedDatabase { database ->
            val languages = database.languages()
            assertEquals(
                listOf(VowelMarksHidden.Always, VowelMarksHidden.Never),
                listOf(1L, 2L).map { checkNotNull(languages.language(it)).vowelMarksHidden },
            )
            languages.setVowelMarksHidden(2, VowelMarksHidden.WhenSure)
            assertEquals(VowelMarksHidden.WhenSure, languages.language(2)?.vowelMarksHidden)
            assertEquals("the rest of the language stays", "Arabisch", languages.language(1)?.name)
            assertEquals("its cards stay", "كِتَاب", database.cards().card(1)?.front)
        }
    }

    @Test
    fun `version 69 moves to version 70 with each language read at Langsamer 70 percent and then listening is kept`() {
        createAtVersion(69) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day, voice, typed_answers, vowel_marks_hidden) VALUES (1, 'Thai', 0, 10, 'th-local', 1, 'always')")
            it.execSQL("INSERT INTO cards (id, language_id, front, back, transcription, note) VALUES (1, 1, 'หนังสือ', 'Buch', 'nang-sue', '')")
        }

        withMigratedDatabase { database ->
            val languages = database.languages()
            val thai = checkNotNull(languages.language(1))
            assertEquals(false to 70, thai.listening to thai.slowerPercent)
            assertEquals("the rest of the language stays", listOf("th-local", true, VowelMarksHidden.Always), listOf(thai.voice, thai.typedAnswers, thai.vowelMarksHidden))
            languages.setListening(1, listening = true)
            languages.setSlowerPercent(1, 60)
            val listened = checkNotNull(languages.language(1))
            assertEquals(true to 60, listened.listening to listened.slowerPercent)
            assertEquals("its cards stay", "หนังสือ", database.cards().card(1)?.front)
        }
    }

    @Test
    fun `version 70 moves to version 71 with an empty plan for hard moments and then its entries and sections are kept`() {
        createAtVersion(70) {
            it.execSQL("INSERT INTO reasons (id, text, position) VALUES (1, 'Lina', 0)")
        }

        withMigratedDatabase { database ->
            val plan = SafetyPlan({ database }, Dispatchers.Unconfined)
            assertTrue(plan.parts().first().all { it.title == null && !it.hidden && it.entries.isEmpty() })
            plan.add(PlanSection.Helpers, "Lina anrufen")
            plan.rename(PlanSection.Helpers, "Meine Leute")
            plan.hide(PlanSection.Safety, hidden = true)
            val parts = plan.parts().first().associateBy { it.section }
            assertEquals(listOf("Lina anrufen"), parts.getValue(PlanSection.Helpers).entries.map { it.text })
            assertEquals("Meine Leute", parts.getValue(PlanSection.Helpers).title)
            assertTrue(parts.getValue(PlanSection.Safety).hidden)
            assertEquals("the reasons stay", listOf("Lina"), database.reasons().all().map { it.text })
        }
    }

    @Test
    fun `version 71 moves to version 72 with routines and to-dos without energy and then their energy is kept`() {
        createAtVersion(71) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (1, 'Wäsche', '', '10:00', 'daily', '2026-10-01T06:00:00Z')",
            )
            it.execSQL("INSERT INTO todos (id, title, description, due_date, priority) VALUES (1, 'Einkaufen', '', '2026-12-01', 'normal')")
        }

        withMigratedDatabase { database ->
            val laundry = checkNotNull(database.routines().get(1))
            val shopping = checkNotNull(database.todos().get(1))
            assertEquals(null to null, laundry.energy to shopping.energy)
            database.routines().update(laundry.copy(energy = Energy.Heavy))
            database.todos().update(shopping.copy(energy = Energy.Medium))
            assertEquals(Energy.Heavy, database.routines().get(1)?.energy)
            assertEquals(Energy.Medium, database.todos().get(1)?.energy)
            assertEquals("the rest of the to-do stays", "Einkaufen", database.todos().get(1)?.title)
        }
    }

    @Test
    fun `version 72 moves to version 73 with the occurrences done keeping the energy of their routine and the others none`() {
        createAtVersion(72) {
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from, energy) " +
                    "VALUES (1, 'Wäsche', '', '10:00', 'daily', '2026-10-01T06:00:00Z', 'heavy')",
            )
            it.execSQL(
                "INSERT INTO routines (id, name, description, times, repetition, planned_from) " +
                    "VALUES (2, 'Lesen', '', '20:00', 'daily', '2026-10-01T06:00:00Z')",
            )
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (1, 1, '2026-11-30', '10:00', 'done')")
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (2, 1, '2026-12-01', '10:00', 'missed')")
            it.execSQL("INSERT INTO occurrences (id, routine_id, date, time, status) VALUES (3, 2, '2026-11-30', '20:00', 'done')")
        }

        withMigratedDatabase { database ->
            val energies = database.routines().occurrencesWithRoutines(listOf(1L, 2L, 3L)).associate { it.occurrence.id to it.occurrence.energy }
            assertEquals(mapOf(1L to Energy.Heavy, 2L to null, 3L to null), energies)
            val laundry = checkNotNull(database.routines().get(1))
            database.routines().update(laundry.copy(energy = Energy.Light))
            assertEquals(
                "done with it, it keeps what it was done with",
                Energy.Heavy,
                database.routines().occurrencesWithRoutines(listOf(1L)).single().occurrence.energy,
            )
        }
    }

    @Test
    fun `version 73 moves to version 74 with Hin and Rueck FSRS state moved to card_prompts and reviews keyed by prompt_key`() {
        createAtVersion(73) {
            it.execSQL("INSERT INTO languages (id, name, archived, new_cards_per_day) VALUES (1, 'Arabisch', 0, 10)")
            it.execSQL(
                "INSERT INTO cards (id, language_id, front, back, transcription, note, stability, difficulty, first_review, last_review, due, interval, " +
                    "both_ways, reverse_stability, reverse_difficulty, reverse_first_review, reverse_last_review, reverse_due, reverse_interval, example, vocab_key, root) " +
                    "VALUES (7, 1, 'كِتَاب', 'Buch', 'kitāb', 'Plural: كتب', 12.5, 4.2, '2026-10-01', '2026-11-01', '2026-11-25', 24, " +
                    "1, 6.5, 5.1, '2026-10-05', '2026-11-02', '2026-11-10', 8, 'هذا كِتَابٌ جديد', 'v0007', 'ك-ت-ب')",
            )
            it.execSQL(
                "INSERT INTO cards (id, language_id, front, back, transcription, note, stability, difficulty, first_review, last_review, due, interval, both_ways) " +
                    "VALUES (8, 1, 'قَلَم', 'Stift', '', '', 30.0, 4.0, '2026-10-01', '2026-11-01', '2026-12-01', 30, 0)",
            )
            it.execSQL("INSERT INTO card_reviews (id, card_id, at, grade, reverse, was_due, in_workload) VALUES (1, 7, '2026-11-01T07:00:00Z', 3, 0, 1, 1)")
            it.execSQL("INSERT INTO card_reviews (id, card_id, at, grade, reverse, was_due, in_workload) VALUES (2, 7, '2026-11-02T07:00:00Z', 2, 1, 0, 1)")
        }

        withMigratedDatabase { database ->
            val cards = database.cards()
            val book = checkNotNull(cards.cardWithPrompts(7))
            assertEquals("كِتَاب", book.card.front)
            assertEquals("Buch", book.card.back)
            assertEquals("kitāb", book.card.transcription)
            assertEquals("Plural: كتب", book.card.note)
            assertEquals("هذا كِتَابٌ جديد", book.card.example)
            assertEquals("v0007", book.card.vocabKey)
            assertEquals("ك-ت-ب", book.card.root)
            assertEquals(true, book.card.bothWays)

            val front = checkNotNull(book.prompt(de.emilyshub.languages.CardPrompt.FRONT))
            assertEquals(12.5, checkNotNull(front.stability), 0.0001)
            assertEquals(4.2, checkNotNull(front.difficulty), 0.0001)
            assertEquals(LocalDate.parse("2026-10-01"), front.firstReview)
            assertEquals(LocalDate.parse("2026-11-01"), front.lastReview)
            assertEquals(LocalDate.parse("2026-11-25"), front.due)
            assertEquals(24, front.interval)

            val back = checkNotNull(book.prompt(de.emilyshub.languages.CardPrompt.BACK))
            assertEquals(6.5, checkNotNull(back.stability), 0.0001)
            assertEquals(5.1, checkNotNull(back.difficulty), 0.0001)
            assertEquals(LocalDate.parse("2026-10-05"), back.firstReview)
            assertEquals(LocalDate.parse("2026-11-02"), back.lastReview)
            assertEquals(LocalDate.parse("2026-11-10"), back.due)
            assertEquals(8, back.interval)

            val pen = checkNotNull(cards.cardWithPrompts(8))
            assertEquals(listOf(de.emilyshub.languages.CardPrompt.FRONT), pen.subquestions.map { it.promptKey })
            assertEquals(30, pen.prompt(de.emilyshub.languages.CardPrompt.FRONT)?.interval)
            assertEquals("only pen is sure (book back interval is 8 < 21)", 1, cards.sureCount(1))

            val reviews = cards.reviewsOf(7)
            assertEquals(listOf(de.emilyshub.languages.CardPrompt.FRONT, de.emilyshub.languages.CardPrompt.BACK), reviews.map { it.promptKey })
            assertEquals(listOf(false, true), reviews.map { it.reverse })
            assertEquals(listOf(true, false), reviews.map { it.wasDue })
            assertEquals(listOf(true, true), reviews.map { it.inWorkload })

            cards.insertPrompt(de.emilyshub.languages.CardPrompt(cardId = 7, promptKey = "cloze:0", position = 2))
            assertEquals(3, cards.promptsOf(7).size)
        }
    }

    @Test
    fun `version 74 moves to version 75 gaining Lernen tables`() {
        createAtVersion(74) { db ->
            db.execSQL("INSERT INTO `settings` (`name`, `value`) VALUES ('theme', 'system')")
        }

        withMigratedDatabase { database ->
            assertEquals("system", database.settings().get("theme"))
            assertTrue(database.learning().allSubjects().isEmpty())
            val subjectId = database.learning().insertSubject(
                de.emilyshub.learning.Subject(name = "Physiologie", createdAt = Instant.parse("2026-10-23T06:00:00Z")),
            )
            assertEquals("Physiologie", database.learning().subject(subjectId)?.name)
        }
    }

    @Test
    fun `version 75 moves to version 76 gaining grammar cloze card fields and listening target options`() {
        createAtVersion(75) { db ->
            db.execSQL("INSERT INTO `languages` (`id`, `name`) VALUES (1, 'Arabisch')")
            db.execSQL("INSERT INTO `cards` (`id`, `language_id`, `front`, `back`, `transcription`, `note`) VALUES (7, 1, 'كِتَاب', 'Buch', '', '')")
            db.execSQL("INSERT INTO `card_prompts` (`card_id`, `prompt_key`, `position`) VALUES (7, 'front', 0)")
        }

        withMigratedDatabase { database ->
            val language = checkNotNull(database.languages().language(1))
            assertEquals(false, language.listeningTarget)
            assertEquals(false, language.listeningStrictMarks)

            val existing = checkNotNull(database.cards().card(7))
            assertEquals(de.emilyshub.languages.CardKind.Vocab, existing.kind)
            assertEquals(false, existing.strictMarks)
            assertEquals("", existing.answerChips)

            val clozeId = database.cards().insert(
                Card(
                    languageId = 1,
                    front = "قَرَأَ الطَّالِبُ {{c1::الكِتَابَ}} فِي {{c2::البَيْتِ}}",
                    back = "Akkusativ nach Verb, Genitiv nach Präposition",
                    kind = de.emilyshub.languages.CardKind.Cloze,
                    strictMarks = true,
                    answerChips = "-u / -a / -i",
                ),
            )
            val cloze = checkNotNull(database.cards().cardWithPrompts(clozeId))
            assertEquals(de.emilyshub.languages.CardKind.Cloze, cloze.card.kind)
            assertEquals(true, cloze.card.strictMarks)
            assertEquals("-u / -a / -i", cloze.card.answerChips)
            assertEquals(listOf("c1", "c2"), cloze.subquestions.map { it.promptKey })
        }
    }

    @Test
    fun `version 76 moves to version 77 adding Lernen exams and keywords while keeping topics`() {
        createAtVersion(76) { db ->
            db.execSQL(
                "INSERT INTO `lern_faecher` (`id`, `name`, `archived`, `new_per_day`, `created_at`) " +
                    "VALUES (1, 'Physiologie', 0, 10, '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `lern_themen` (`id`, `subject_id`, `name`, `done`, `created_at`) " +
                    "VALUES (1, 1, 'Atmung', 0, '2026-10-23T06:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val dao = database.learning()
            val topics = dao.topicsOf(1L)
            assertEquals(1, topics.size)
            assertEquals("Atmung", topics.single().name)
            assertEquals(null, topics.single().examId)

            val examId = dao.insertExam(
                de.emilyshub.learning.LearningExam(
                    subjectId = 1L,
                    name = "Physikum",
                    date = LocalDate.parse("2027-03-15"),
                    createdAt = Instant.parse("2026-10-23T06:00:00Z"),
                ),
            )
            dao.updateTopic(topics.single().copy(examId = examId))
            assertEquals(examId, dao.topic(1L)?.examId)

            val kwId = dao.insertKeyword(
                de.emilyshub.learning.LearningKeyword(
                    name = "Leitsymptom: Dyspnoe",
                    createdAt = Instant.parse("2026-10-23T06:00:00Z"),
                ),
            )
            dao.insertTopicKeyword(de.emilyshub.learning.LearningTopicKeyword(topicId = 1L, keywordId = kwId))
            assertEquals(listOf(kwId), dao.topicKeywordIds(1L))
        }
    }

    @Test
    fun `version 77 moves to version 78 adding learn_key and archived to lern_karten`() {
        createAtVersion(77) { db ->
            db.execSQL(
                "INSERT INTO `lern_faecher` (`id`, `name`, `archived`, `new_per_day`, `created_at`) " +
                    "VALUES (1, 'Physiologie', 0, 10, '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `lern_karten` (`id`, `subject_id`, `topic_id`, `kind`, `text`, `note`, `quelle`, `stand`, `search_text`, `created_at`) " +
                    "VALUES (1, 1, NULL, 'cloze', 'Das HZV beträgt {{c1::5 L/min}}.', '', 'Silbernagl', '2024', 'Das HZV beträgt 5 L/min.', '2026-10-23T06:00:00Z')",
            )
        }

        withMigratedDatabase { database ->
            val dao = database.learning()
            val card = checkNotNull(dao.card(1L))
            assertEquals(null, card.learnKey)
            assertEquals(false, card.archived)

            dao.updateCard(card.copy(learnKey = "phys-hzv-01", archived = true))
            val updated = checkNotNull(dao.card(1L))
            assertEquals("phys-hzv-01", updated.learnKey)
            assertEquals(true, updated.archived)
        }
    }

    @Test
    fun `version 78 moves to version 79 adding origin to lern_protokoll`() {
        createAtVersion(78) { db ->
            db.execSQL(
                "INSERT INTO `lern_faecher` (`id`, `name`, `archived`, `new_per_day`, `created_at`) " +
                    "VALUES (1, 'Physiologie', 0, 10, '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `lern_karten` (`id`, `subject_id`, `topic_id`, `kind`, `text`, `note`, `quelle`, `stand`, `search_text`, `created_at`, `learn_key`, `archived`) " +
                    "VALUES (1, 1, NULL, 'cloze', 'Das HZV beträgt {{c1::5 L/min}}.', '', 'Silbernagl', '2024', 'Das HZV beträgt 5 L/min.', '2026-10-23T06:00:00Z', NULL, 0)",
            )
            db.execSQL(
                "INSERT INTO `lern_teilfragen` (`id`, `card_id`, `schluessel`, `anspruch`, `active`, `stability`, `difficulty`, `first_review`, `last_review`, `due`, `interval`) " +
                    "VALUES (1, 1, 'c1', 'Medium', 1, NULL, NULL, NULL, NULL, NULL, NULL)",
            )
            db.execSQL(
                "INSERT INTO `lern_protokoll` (`id`, `teilfrage_id`, `card_id`, `at`, `grade`, `was_due`, `in_workload`) " +
                    "VALUES (1, 1, 1, '2026-10-23T07:00:00Z', 3, 0, 1)",
            )
        }

        withMigratedDatabase { database ->
            val reviews = database.learning().observeReviewsOfSubject(1L).first()
            assertEquals(1, reviews.size)
            assertEquals(de.emilyshub.learning.LearningReview.ORIGIN_CARD, reviews.single().origin)
        }
    }

    @Test
    fun `version 79 moves to version 80 adding lern_bilder and image_id and occlusion_json on lern_karten`() {
        createAtVersion(79) { db ->
            db.execSQL(
                "INSERT INTO `lern_faecher` (`id`, `name`, `archived`, `new_per_day`, `created_at`) " +
                    "VALUES (1, 'Anatomie', 0, 10, '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `lern_karten` (`id`, `subject_id`, `topic_id`, `kind`, `text`, `note`, `quelle`, `stand`, `search_text`, `created_at`, `learn_key`, `archived`) " +
                    "VALUES (1, 1, NULL, 'cloze', 'Der {{c1::N. vagus}} ist der X. Hirnnerv.', '', 'Prometheus', '2024', 'Der N. vagus ist der X. Hirnnerv.', '2026-10-23T06:00:00Z', NULL, 0)",
            )
        }

        withMigratedDatabase { database ->
            val dao = database.learning()
            val card = checkNotNull(dao.card(1L))
            assertEquals(null, card.imageId)
            assertEquals(null, card.occlusionJson)

            val file = "11111111-2222-3333-4444-555555555555.att"
            val imageId = dao.insertImage(
                de.emilyshub.learning.LearningImage(
                    sha256 = "a".repeat(64),
                    sourceSha256 = "b".repeat(64),
                    file = file,
                    bytes = 12_345L,
                    width = 800,
                    height = 600,
                    createdAt = Instant.parse("2026-10-23T06:00:00Z"),
                ),
            )
            assertEquals(listOf(file), database.vault().owned())

            dao.updateCard(card.copy(imageId = imageId, occlusionJson = """[{"id":"r1","x":0.1,"y":0.2,"w":0.3,"h":0.15,"group":"c1"}]"""))
            assertEquals(imageId, dao.card(1L)?.imageId)

            dao.deleteImage(imageId)
            assertEquals("ON DELETE SET NULL clears card image_id", null, dao.card(1L)?.imageId)
            assertEquals(emptyList<String>(), database.vault().owned())
        }
    }

    @Test
    fun `version 80 moves to version 81 adding Lernen limits and routine and wish learning columns`() {
        createAtVersion(80) { db ->
            db.execSQL(
                "INSERT INTO `lern_faecher` (`id`, `name`, `archived`, `new_per_day`, `created_at`) " +
                    "VALUES (1, 'Physiologie', 0, 10, '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `lern_pruefungen` (`id`, `subject_id`, `name`, `date`, `taken`, `result`, `created_at`) " +
                    "VALUES (1, 1, 'Physikum', '2027-03-15', 0, '', '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `routines` (`id`, `name`, `description`, `times`, `repetition`, `planned_from`) " +
                    "VALUES (1, 'Physiologie lernen', '', '08:00', 'daily', '2026-10-23T06:00:00Z')",
            )
            db.execSQL(
                "INSERT INTO `wishes` (`id`, `title`, `description`, `period`, `status`) " +
                    "VALUES (1, 'Physikum bestehen', '', '2027', 'open')",
            )
        }

        withMigratedDatabase { database ->
            val ldao = database.learning()
            val subject = checkNotNull(ldao.subject(1L))
            assertEquals(null, subject.dailyLimit)
            assertEquals(null, ldao.settings())

            ldao.updateSubject(subject.copy(dailyLimit = 80))
            ldao.setSettings(de.emilyshub.learning.LearningSettings(dailyLimit = 200))
            assertEquals(80, ldao.subject(1L)?.dailyLimit)
            assertEquals(200, ldao.settings()?.dailyLimit)

            val routine = checkNotNull(database.routines().get(1L))
            assertEquals(null, routine.learningSubjectId)

            val wish = checkNotNull(database.wishes().get(1L))
            assertEquals(null, wish.learningExamId)
            assertEquals(null, wish.learningCardsSubjectId)
            assertEquals(null, wish.learningCardsTarget)

            database.wishes().update(
                wish.copy(learningExamId = 1L, learningCardsSubjectId = 1L, learningCardsTarget = 100),
            )
            val updatedWish = checkNotNull(database.wishes().get(1L))
            assertEquals(1L, updatedWish.learningExamId)
            assertEquals(1L, updatedWish.learningCardsSubjectId)
            assertEquals(100, updatedWish.learningCardsTarget)

            ldao.deleteExam(1L)
            assertEquals("ON DELETE SET NULL clears wish learning_exam_id", null, database.wishes().get(1L)?.learningExamId)
            ldao.deleteSubject(1L)
            assertEquals("ON DELETE SET NULL clears wish learning_cards_subject_id", null, database.wishes().get(1L)?.learningCardsSubjectId)
        }
    }

    @Test
    fun `version 81 moves to version 82 adding lern_ordner and folder_id and pinned on lern_faecher`() {
        createAtVersion(81) { db ->
            db.execSQL("INSERT INTO lern_faecher (id, name, archived, new_per_day, created_at) VALUES (1, 'Pharmakologie', 0, 10, '2026-10-20T08:00:00Z')")
        }

        withMigratedDatabase { database ->
            val ldao = database.learning()
            val subject = ldao.subject(1L)!!
            assertEquals(null, subject.folderId)
            assertEquals(false, subject.pinned)

            val klinikId = ldao.insertFolder(
                de.emilyshub.learning.SubjectFolder(
                    name = "Klinik",
                    createdAt = Instant.parse("2026-10-20T08:00:00Z"),
                ),
            )
            ldao.updateSubject(subject.copy(folderId = klinikId, pinned = true))
            val updated = ldao.subject(1L)!!
            assertEquals(klinikId, updated.folderId)
            assertEquals(true, updated.pinned)

            ldao.deleteFolder(klinikId)
            assertEquals("ON DELETE SET NULL clears folder_id on lern_faecher", null, ldao.subject(1L)?.folderId)
        }
    }

    /** Every to-do, open or ticked off, with its checklist, tags and places. */
    private suspend fun HubDatabase.allTodos(): List<TodoWithDetails> = todos().observeOpenOrDoneSince(Instant.EPOCH).first()

    private fun startOf(date: String) = LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant()

    private fun withMigratedDatabase(block: suspend (HubDatabase) -> Unit) {
        val database = HubDatabase.open(context, key, name)
        try {
            runBlocking { block(database) }
        } finally {
            database.close()
        }
    }

    /** An encrypted database as [version] of the app created it, built from the schema Room exported for it. */
    private fun createAtVersion(version: Int, fill: (SQLCipherDatabase) -> Unit) {
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("${HubDatabase::class.java.name}/$version.json")
            .bufferedReader()
            .use { JSONObject(it.readText()) }
            .getJSONObject("database")

        System.loadLibrary("sqlcipher")
        val file = context.getDatabasePath(name).also { it.parentFile?.mkdirs() }
        val flags = SQLCipherDatabase.OPEN_READWRITE or SQLCipherDatabase.CREATE_IF_NECESSARY
        SQLCipherDatabase.openDatabase(file.path, HubDatabase.rawKey(key), null, flags, null, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace(TABLE_NAME, table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace(TABLE_NAME, table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = version
            fill(db)
        }
    }

    private companion object {
        const val TABLE_NAME = "\${TABLE_NAME}"
    }
}
