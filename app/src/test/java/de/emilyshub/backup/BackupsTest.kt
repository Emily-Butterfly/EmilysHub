package de.emilyshub.backup

import android.app.AlarmManager
import android.content.Context
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.TestApplication
import de.emilyshub.alarmsFor
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.Saving
import de.emilyshub.data.Setting
import de.emilyshub.history
import de.emilyshub.languages.AttachmentImport
import de.emilyshub.languages.CardDraft
import de.emilyshub.languages.ExamDraft
import de.emilyshub.languages.LessonDraft
import de.emilyshub.languages.LessonEditing
import de.emilyshub.languages.Rating
import de.emilyshub.languages.TeacherDraft
import de.emilyshub.languages.TeacherEditing
import de.emilyshub.languages.VowelMarksHidden
import de.emilyshub.ledger.BookingDraft
import de.emilyshub.ledger.BookingInterval
import de.emilyshub.ledger.BookingKind
import de.emilyshub.ledger.RecurringDraft
import de.emilyshub.ledger.SubscriptionDraft
import de.emilyshub.ledger.SubscriptionEditing
import de.emilyshub.ledger.TotalBudget
import de.emilyshub.ledger.saveNew
import de.emilyshub.notes.Container
import de.emilyshub.notes.NoteDraft
import de.emilyshub.notes.NoteLink
import de.emilyshub.notes.NoteSort
import de.emilyshub.place
import de.emilyshub.places.Area
import de.emilyshub.places.Coordinates
import de.emilyshub.reminders.ReminderReceiver
import de.emilyshub.reminders.Tone
import de.emilyshub.routine
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus.Done
import de.emilyshub.routines.OccurrenceStatus.Dropped
import de.emilyshub.routines.OccurrenceStatus.Missed
import de.emilyshub.routines.RoutineTarget
import de.emilyshub.routines.RunRow
import de.emilyshub.stats.ReviewWeek
import de.emilyshub.tag
import de.emilyshub.todo
import de.emilyshub.todos.Due
import de.emilyshub.todos.Recurrence
import de.emilyshub.todos.RecurrenceEnd
import de.emilyshub.todos.WakeTime
import de.emilyshub.warum.PlanSection
import de.emilyshub.warum.ReasonColor
import de.emilyshub.warum.ReasonDraft
import de.emilyshub.warum.ReasonFont
import de.emilyshub.warum.ReasonLook
import de.emilyshub.warum.ReasonSize
import de.emilyshub.wish
import de.emilyshub.wishes.WishStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/**
 * Backups of all data (SPEC.md §10): made with the backup password set once, opened with it and checked strictly, and
 * only then put in place of all data, or nothing changes.
 */
@RunWith(AndroidJUnit4::class)
class BackupsTest {

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()
    private val backups = app.backups

    @Test
    fun `a backup brings back all data as they were when it was made`() {
        val made = someOfEverything()
        val file = exported()
        changeEverything()

        restore(file)

        assertEquals(made, everything())
        assertEquals(listOf("Vitamine", "Yoga", "Vokabeln"), runBlocking { app.routines.inUse().first() }.map { it.name })
    }

    @Test
    fun `opening a backup changes nothing yet`() {
        someOfEverything()
        val file = exported()
        changeEverything()
        val changed = everything()

        val backup = open(file)

        assertEquals(changed, everything())
        assertEquals(Instant.parse("2026-10-23T05:00:00Z"), backup.created.toInstant())
        assertEquals(Backup.Summary(routines = 3, todos = 4, wishes = 3, notes = 2, places = 2, tags = 2), backup.summary)
    }

    @Test
    fun `what shows the data sees those restored`() {
        someOfEverything()
        val file = exported()
        changeEverything()
        val shown = mutableListOf<List<String>>()
        val showing = CoroutineScope(Dispatchers.Unconfined).launch {
            app.routines.inUse().collect { all -> shown += all.map { it.name } }
        }

        restore(file)

        showing.cancel()
        assertEquals(listOf("Vitamine", "Yoga", "Vokabeln"), shown.last())
    }

    @Test
    fun `a wrong password, a changed file or a cut one is refused, and the data stay as they are`() {
        someOfEverything()
        val file = exported()
        changeEverything()
        val changed = everything()

        assertProblem(BackupProblem.WrongPassword) { open(file, password = "Lila und Flieder") }
        assertProblem(BackupProblem.Damaged) { open(file.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }) }
        assertProblem(BackupProblem.Damaged) { open(file.copyOf(file.size - 100)) }
        assertProblem(BackupProblem.NotABackup) { open("Einkaufsliste".toByteArray()) }
        assertEquals(changed, everything())
    }

    @Test
    fun `a backup of a newer app version, or of one before any the app knows, is refused as such`() {
        someOfEverything()
        val file = exported()
        val content = contentOf(file)

        assertProblem(BackupProblem.NewerVersion) { open(sealed(content.put("schema", HubDatabase.VERSION + 1))) }
        assertProblem(BackupProblem.OlderVersion) { open(sealed(content.put("schema", 0), attachmentsOf(file))) }
    }

    @Test
    fun `a backup of an older app version is brought up to this one, as an update of the app would`() {
        val made = someOfEverything(before19 = true)
        val file = sealed(asOf(16, contentOf(exported())))
        changeEverything()

        val backup = open(file)
        runBlocking { backups.restore(backup) }

        // Version 16 had no wishes yet, nor notes, so there are none after the update either.
        assertEquals(Backup.Summary(routines = 2, todos = 2, wishes = 0, notes = 0, places = 2, tags = 2), backup.summary)
        val restored = everything()
        val newer = tablesSince(16)
        assertEquals(made - newer, restored - newer)
        assertEquals(newer.map { emptyList<Any>() }, newer.map(restored::getValue))
    }

    @Test
    fun `a backup several versions old goes through each migration on the way`() {
        val made = someOfEverything(before19 = true)
        val file = sealed(asOf(14, contentOf(exported())))
        changeEverything()

        restore(file)

        // Version 14 had no places for to-dos, nor their reminders: they start as an update would have left them.
        val restored = everything()
        val newer = tablesSince(14) + "todos"
        assertEquals(made - newer, restored - newer)
        assertEquals(emptyList<Any>(), restored.getValue("todo_places"))
        assertEquals(listOf("Milch kaufen", "Steuer machen"), runBlocking { app.todos.open().first() }.map { it.todo.title }.sorted())
    }

    @Test
    fun `a series under way in a backup from before ends could be set counts on from its first to-do`() {
        val market = app.todo("Markt", due = Due.On(LocalDate.parse("2026-10-24")), recurrence = Recurrence.Daily)
        runBlocking { app.todos.markDone(market) }
        runBlocking { app.todos.markDone(app.todos.open().first().single().todo.id) }
        app.todo("Steuer machen")
        val file = sealed(asOf(25, contentOf(exported())))

        restore(file)

        val numbers = runBlocking { app.todos.archived().first() + app.todos.open().first().map { it.todo } }
            .associate { "${it.title} ${it.due.date}" to it.seriesNumber }
        assertEquals(
            mapOf("Markt 2026-10-24" to 1, "Markt 2026-10-25" to 2, "Markt 2026-10-26" to 3, "Steuer machen null" to 1),
            numbers,
        )
    }

    @Test
    fun `a backup from before fixed bookings could end loads them without an end`() {
        someOfEverything()
        val file = sealed(asOf(38, contentOf(exported())))
        changeEverything()

        restore(file)

        assertTrue(runBlocking { app.ledger.templates().first() }.all { it.draft.end == RecurrenceEnd.Never })
    }

    @Test
    fun `a backup from before the archive of notes loads with none archived, and a backup now keeps it`() {
        val verbs = runBlocking { app.notes.create(NoteDraft("Verben")).also { app.notes.archiveNote(it) } }
        val now = exported()
        val older = sealed(asOf(40, contentOf(now)))

        restore(now)
        assertTrue(runBlocking { app.notes.notebook().first().let { it.isArchived(checkNotNull(it.note(verbs))) } })

        restore(older)
        assertTrue(runBlocking { app.notes.notebook().first().all().any { it.id == verbs } })
    }

    @Test
    fun `a backup from before budgets of single months loads without them`() {
        val made = someOfEverything()
        val file = sealed(asOf(39, contentOf(exported())))
        changeEverything()

        restore(file)

        val restored = everything()
        assertEquals(emptyList<Any>(), restored.getValue("ledger_month_budgets"))
        assertEquals(made.getValue("ledger_categories"), restored.getValue("ledger_categories"))
    }

    @Test
    fun `a backup keeps the inbox, and one from before it loads with it empty`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(48, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        assertEquals(made.getValue("inbox"), everything().getValue("inbox"))
        assertEquals(listOf("Zahnarzt anrufen\nwegen Kontrolle"), runBlocking { app.inbox.entries().first() }.map { it.text })

        restore(older)
        assertEquals(emptyList<Any>(), everything().getValue("inbox"))
    }

    @Test
    fun `a backup keeps the reasons of Mein Warum in their order, and one from before them loads without any`() {
        val made = someOfEverything()
        runBlocking { app.reasons.save(null, ReasonDraft("Das Meer")) }
        val now = exported()
        val older = sealed(asOf(61, contentOf(now)), attachmentsOf(now))
        changeEverything()
        runBlocking { app.reasons.board().first().forEach { app.reasons.delete(it.id) } }

        restore(now)
        assertEquals(listOf("Das Meer", "Lina und ihr Lachen"), runBlocking { app.reasons.board().first() }.map { it.text })
        assertTrue(made.getValue("reasons").single() in everything().getValue("reasons"))

        restore(older)
        assertEquals(emptyList<Any>(), everything().getValue("reasons"))
    }

    @Test
    fun `a backup keeps the plan for hard moments, and one from before it loads with an empty plan`() {
        val made = someOfEverything()
        runBlocking {
            app.safetyPlan.add(PlanSection.Helpers, "Ben schreiben")
            app.safetyPlan.hide(PlanSection.Safety, hidden = true)
        }
        val now = exported()
        val older = sealed(asOf(70, contentOf(now)), attachmentsOf(now))
        runBlocking {
            app.safetyPlan.parts().first().flatMap { it.entries }.forEach { app.safetyPlan.delete(it.id) }
            app.safetyPlan.rename(PlanSection.Professionals, "")
            app.safetyPlan.hide(PlanSection.Safety, hidden = false)
        }

        restore(now)
        val parts = runBlocking { app.safetyPlan.parts().first() }.associateBy { it.section }
        assertEquals(listOf("Lina anrufen", "Ben schreiben"), parts.getValue(PlanSection.Helpers).entries.map { it.text })
        assertEquals("Meine Ärztin", parts.getValue(PlanSection.Professionals).title)
        assertTrue(parts.getValue(PlanSection.Safety).hidden)
        assertTrue(made.getValue("plan_entries").single() in everything().getValue("plan_entries"))

        restore(older)
        assertEquals(emptyList<Any>(), everything().getValue("plan_entries"))
        assertEquals(emptyList<Any>(), everything().getValue("plan_sections"))
    }

    @Test
    fun `a backup from before the photos of the reasons loads with the reasons without any`() {
        someOfEverything()
        val now = exported()
        val older = sealed(asOf(62, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(older)

        assertEquals(listOf(ReasonDraft("Lina und ihr Lachen")), runBlocking { app.reasons.board().first() }.map { ReasonDraft(it.text, it.photo) })
    }

    @Test
    fun `a backup keeps how the reasons look, and one from before that loads with them as Standard`() {
        someOfEverything()
        val id = runBlocking { app.reasons.board().first().single().id }
        val look = ReasonLook(ReasonFont.Typewriter, ReasonSize.Small, ReasonColor.Cream, ReasonColor.Red4)
        runBlocking { app.reasons.save(id, ReasonDraft("Lina und ihr Lachen", look = look)) }
        val now = exported()
        val older = sealed(asOf(63, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        assertEquals(look, runBlocking { app.reasons.board().first().single().look })

        restore(older)
        assertEquals(ReasonLook(), runBlocking { app.reasons.board().first().single().look })
    }

    @Test
    fun `a backup keeps the cards and their answers, and one from before them loads without any, ten new a day`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(51, contentOf(now)), attachmentsOf(now))
        runBlocking { app.languages.languages().first().forEach { app.flashcards.setNewPerDay(it.language.id, 3) } }
        changeEverything()

        restore(now)
        assertEquals(made.getValue("cards"), everything().getValue("cards"))
        assertEquals(made.getValue("card_reviews"), everything().getValue("card_reviews"))
        assertEquals(listOf("Buch"), runBlocking { app.testDatabase.cards().observeAll().first() }.map { it.back })

        restore(older)
        assertEquals(emptyList<Any>(), everything().getValue("cards"))
        assertEquals(emptyList<Any>(), everything().getValue("card_reviews"))
        assertEquals(listOf(10), runBlocking { app.languages.languages().first() }.map { it.language.newCardsPerDay })
    }

    @Test
    fun `a backup from version 73 restores Hin and Rueck FSRS planning, review log and py-fsrs IDs into card_prompts`() {
        someOfEverything()
        val bookId = runBlocking {
            val card = app.testDatabase.cards().observeAll().first().single()
            app.flashcards.save(
                card.id,
                CardDraft.of(card).copy(bothWays = true, example = "هذا كِتَابٌ جديد", root = "ك-ت-ب"),
            )
            // Answer reverse on the next day so both Hin and Rück have distinct FSRS state & reviews.
            app.clock.now = app.clock.now.plus(java.time.Duration.ofDays(1))
            app.flashcards.answer(card.id, Rating.Hard, reverse = true)
            card.id
        }
        val expectedCard = runBlocking { checkNotNull(app.testDatabase.cards().cardWithPrompts(bookId)) }
        val expectedReviews = runBlocking { app.testDatabase.cards().reviewsOf(bookId) }
        val now = exported()
        val v73Json = asOf(73, contentOf(now))
        assertFalse("v73 backup has no card_prompts table", v73Json.tables().has("card_prompts"))
        val v73CardCols = v73Json.table("cards").getJSONArray("columns").let { a -> List(a.length(), a::getString) }
        assertTrue("v73 cards carries legacy reverse_due", "reverse_due" in v73CardCols)
        val v73ReviewCols = v73Json.table("card_reviews").getJSONArray("columns").let { a -> List(a.length(), a::getString) }
        assertTrue("v73 card_reviews carries legacy reverse", "reverse" in v73ReviewCols)
        val v73Backup = sealed(v73Json, attachmentsOf(now))
        changeEverything()

        restore(v73Backup)

        val restored = runBlocking { checkNotNull(app.testDatabase.cards().cardWithPrompts(bookId)) }
        assertEquals(expectedCard.card, restored.card)
        assertEquals(
            expectedCard.prompts.map { it.promptKey to it.plan },
            restored.prompts.map { it.promptKey to it.plan },
        )
        val restoredReviews = runBlocking { app.testDatabase.cards().reviewsOf(bookId) }
        assertEquals(expectedReviews, restoredReviews)
        assertEquals(listOf("front", "back"), restoredReviews.map { it.promptKey })
        val exportedLog = JSONObject(de.emilyshub.languages.ReviewLogExport.of("Arabisch", restoredReviews, app.clock.now, app.clock.zone))
            .getJSONArray("abfragen")
        assertEquals(listOf(bookId * 2, bookId * 2 + 1), List(exportedLog.length()) { exportedLog.getJSONObject(it).getLong("card_id") })
    }

    @Test
    fun `a backup keeps the roots of the cards and whether they are shown, and one from before them loads without`() {
        someOfEverything()
        runBlocking {
            val card = app.testDatabase.cards().observeAll().first().single()
            app.flashcards.save(card.id, CardDraft.of(card).copy(root = "ك-ت-ب"))
            app.flashcards.setRootsShown(card.languageId, false)
        }
        val now = exported()
        val older = sealed(asOf(67, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        val card = runBlocking { app.testDatabase.cards().observeAll().first() }.single()
        assertEquals("ك-ت-ب", card.root)
        assertEquals(false, runBlocking { app.testDatabase.languages().language(card.languageId) }?.showRoots)

        restore(older)
        val before = runBlocking { app.testDatabase.cards().observeAll().first() }.single()
        assertEquals("", before.root)
        assertEquals("Arabisch shows them as its name says", true, runBlocking { app.testDatabase.languages().language(before.languageId) }?.rootsShown)
    }

    @Test
    fun `a backup keeps when the vowel marks are left out, and one from before the choice loads with left out as always`() {
        someOfEverything()
        val arabic = runBlocking { app.languages.languages().first().single().language.id }
        runBlocking { app.flashcards.setVowelMarksHidden(arabic, VowelMarksHidden.WhenSure) }
        val now = exported()
        // Version 68 had a switch instead, which asOf leaves off.
        val leftOut = sealed(asOf(68, contentOf(now)).apply { setFirst("languages", "hide_vowel_marks", 1) }, attachmentsOf(now))
        val shown = sealed(asOf(68, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        assertEquals(VowelMarksHidden.WhenSure, runBlocking { app.testDatabase.languages().language(arabic) }?.vowelMarksHidden)

        restore(leftOut)
        assertEquals(VowelMarksHidden.Always, runBlocking { app.testDatabase.languages().language(arabic) }?.vowelMarksHidden)

        restore(shown)
        assertEquals(VowelMarksHidden.Never, runBlocking { app.testDatabase.languages().language(arabic) }?.vowelMarksHidden)
    }

    @Test
    fun `a backup keeps the Hör-Abfrage and its rate, and one from before them loads reading at 70 percent`() {
        someOfEverything()
        val arabic = runBlocking { app.languages.languages().first().single().language.id }
        runBlocking {
            app.flashcards.setListening(arabic, listening = true)
            app.flashcards.setSlowerPercent(arabic, 50)
        }
        val now = exported()
        val older = sealed(asOf(69, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        val kept = checkNotNull(runBlocking { app.testDatabase.languages().language(arabic) })
        assertEquals(true to 50, kept.listening to kept.slowerPercent)

        restore(older)
        val before = checkNotNull(runBlocking { app.testDatabase.languages().language(arabic) })
        assertEquals(false to 70, before.listening to before.slowerPercent)
    }

    @Test
    fun `a backup keeps grammar cloze cards and listening target options, and a v75 backup restores with defaults`() {
        someOfEverything()
        val arabic = runBlocking { app.languages.languages().first().single().language.id }
        val clozeId = runBlocking {
            app.flashcards.setListening(arabic, listening = true)
            app.flashcards.setListeningInput(arabic, target = true, strictMarks = true)
            (app.flashcards.create(
                arabic,
                CardDraft(
                    front = "قَرَأَ {{c1::الكِتَابَ}} فِي {{c2::البَيْتِ}}",
                    back = "Akkusativ + Genitiv",
                    kind = de.emilyshub.languages.CardKind.Cloze,
                    strictMarks = true,
                    answerChips = "-u / -a / -i",
                ),
            ) as de.emilyshub.data.Saving.Saved).id
        }
        val now = exported()
        val older = sealed(asOf(75, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        val keptLang = checkNotNull(runBlocking { app.testDatabase.languages().language(arabic) })
        assertEquals(true to true, keptLang.listeningTarget to keptLang.listeningStrictMarks)
        val keptCloze = checkNotNull(runBlocking { app.testDatabase.cards().cardWithPrompts(clozeId) })
        assertEquals(de.emilyshub.languages.CardKind.Cloze, keptCloze.card.kind)
        assertEquals(true, keptCloze.card.strictMarks)
        assertEquals("-u / -a / -i", keptCloze.card.answerChips)
        assertEquals(listOf("c1", "c2"), keptCloze.subquestions.map { it.promptKey })

        restore(older)
        val beforeLang = checkNotNull(runBlocking { app.testDatabase.languages().language(arabic) })
        assertEquals(false to false, beforeLang.listeningTarget to beforeLang.listeningStrictMarks)
        val beforeCard = checkNotNull(runBlocking { app.testDatabase.cards().card(clozeId) })
        assertEquals(de.emilyshub.languages.CardKind.Vocab, beforeCard.kind)
        assertEquals(false, beforeCard.strictMarks)
        assertEquals("", beforeCard.answerChips)
    }

    @Test
    fun `a backup keeps the Karten-Ziele, and one from before them loads without any`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(52, contentOf(now)), attachmentsOf(now))
        changeEverything()

        restore(now)
        assertEquals(made.getValue("card_goals"), everything().getValue("card_goals"))
        assertEquals(1, everything().getValue("card_goals").size)

        restore(older)
        assertEquals(emptyList<Any>(), everything().getValue("card_goals"))
    }

    @Test
    fun `a backup keeps the Abos, and one from before them loads without any`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(42, contentOf(now)))
        changeEverything()

        restore(now)
        assertEquals(made.getValue("subscriptions"), everything().getValue("subscriptions"))

        restore(older)
        val restored = everything()
        assertEquals(emptyList<Any>(), restored.getValue("subscriptions"))
        assertEquals(made.getValue("recurring_bookings"), restored.getValue("recurring_bookings"))
    }

    @Test
    fun `a backup keeps the languages, teachers and lessons, and one from before them loads without any`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(44, contentOf(now)))
        changeEverything()

        restore(now)
        for (table in listOf("languages", "teachers", "teacher_languages", "lessons")) {
            assertEquals(table, made.getValue(table), everything().getValue(table))
        }

        restore(older)
        val restored = everything()
        for (table in listOf("languages", "teachers", "teacher_languages", "lessons")) {
            assertEquals(table, emptyList<Any>(), restored.getValue(table))
        }
        assertEquals(made.getValue("notes"), restored.getValue("notes"))
    }

    @Test
    fun `a backup keeps which goal an exam is part of, and one from before that loads with none`() {
        someOfEverything()
        val now = exported()
        val older = sealed(asOf(47, contentOf(now)), attachmentsOf(now))

        restore(now)
        val goalColumn = { rows: List<List<Any?>> -> rows.map { it[6] } }
        assertTrue(goalColumn(everything().getValue("exams")).single() != null)

        restore(older)
        assertEquals(listOf(null), goalColumn(everything().getValue("exams")))
    }

    @Test
    fun `a backup keeps the topics, exams and the topics of the lessons, and one from before them loads without any`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(45, contentOf(now)))
        changeEverything()

        restore(now)
        for (table in listOf("exams", "topics", "lesson_topics")) {
            assertEquals(table, made.getValue(table), everything().getValue(table))
        }
        assertEquals(2, made.getValue("topics").size)

        restore(older)
        val restored = everything()
        for (table in listOf("exams", "topics", "lesson_topics")) {
            assertEquals(table, emptyList<Any>(), restored.getValue(table))
        }
        assertEquals(made.getValue("lessons"), restored.getValue("lessons"))
    }

    @Test
    fun `a backup keeps from when the Abos remind, and one from before that loads with all their times counting`() {
        someOfEverything()
        val now = exported()
        val older = sealed(asOf(43, contentOf(now)))
        val made = runBlocking { app.subscriptions.overview().first() }.running.map { it.subscription }
        changeEverything()

        restore(now)
        assertEquals(made.map { it.remindsFrom }, runBlocking { app.subscriptions.overview().first() }.running.map { it.subscription.remindsFrom })

        restore(older)
        val restored = runBlocking { app.subscriptions.overview().first() }.running.map { it.subscription }
        assertEquals(made.map { it.copy(remindsFrom = null) }, restored)
    }

    @Test
    fun `a backup keeps the total budgets, and one from before them loads without any`() {
        val made = someOfEverything()
        val now = exported()
        val older = sealed(asOf(41, contentOf(now)))
        changeEverything()

        restore(now)
        assertEquals(made.getValue("ledger_total_budget"), everything().getValue("ledger_total_budget"))
        assertEquals(made.getValue("ledger_closed_months"), everything().getValue("ledger_closed_months"))
        assertEquals(TotalBudget.FromIncome(10_000), runBlocking { app.ledger.month(YearMonth.of(2026, 12)).first().totalSetting })

        restore(older)
        val restored = everything()
        assertEquals(emptyList<Any>(), restored.getValue("ledger_total_budget"))
        assertEquals(emptyList<Any>(), restored.getValue("ledger_month_total_budgets"))
        assertEquals(null, runBlocking { app.ledger.month(YearMonth.of(2026, 9)).first().totalBudget })
        assertEquals(made.getValue("bookings"), restored.getValue("bookings"))
    }

    @Test
    fun `a backup from before opening balances loads without them`() {
        val made = someOfEverything()
        val file = sealed(asOf(37, contentOf(exported())))
        changeEverything()

        restore(file)

        val restored = everything()
        assertEquals(emptyList<Any>(), restored.getValue("ledger_opening_balances"))
        assertEquals(made.getValue("bookings"), restored.getValue("bookings"))
    }

    @Test
    fun `a backup from before budgets loads without them, its months closed with none`() {
        val made = someOfEverything()
        val file = sealed(asOf(31, contentOf(exported())))
        changeEverything()

        restore(file)

        val restored = everything()
        assertEquals(emptyList<Any>(), restored.getValue("ledger_closed_budgets"))
        // The months alone: the total budget they keep came later still.
        assertEquals(made.getValue("ledger_closed_months").map { it.first() }, restored.getValue("ledger_closed_months").map { it.first() })
        assertTrue(runBlocking { app.ledger.categories().first() }.all { it.budgetCents == null })
    }

    @Test
    fun `a backup from before full-screen to-dos loads with their alarms off, and a backup now keeps them`() {
        app.todo("Arzt anrufen", fullScreen = true)
        val now = exported()
        val older = sealed(asOf(32, contentOf(now)))

        restore(now)
        assertEquals(listOf(true), runBlocking { app.todos.open().first() }.map { it.todo.style.fullScreen })

        restore(older)
        assertEquals(listOf(false), runBlocking { app.todos.open().first() }.map { it.todo.style.fullScreen })
    }

    @Test
    fun `a backup from before wake times loads without them, and a backup now keeps them`() {
        app.todo("Müll", due = Due.On(LocalDate.parse("2026-10-30")), wake = WakeTime.Before(1, LocalTime.of(18, 0)))
        val now = exported()
        val older = sealed(asOf(33, contentOf(now)))

        restore(now)
        assertEquals(listOf(WakeTime.Before(1, LocalTime.of(18, 0))), runBlocking { app.todos.open().first() }.map { it.todo.wake })

        restore(older)
        assertEquals(listOf(null), runBlocking { app.todos.open().first() }.map { it.todo.wake })
    }

    @Test
    fun `a backup keeps the energy of routines and to-dos, and one from before it loads without any`() {
        app.routine("Wäsche", "10:00", energy = Energy.Heavy)
        app.todo("Einkaufen", energy = Energy.Medium)
        val now = exported()
        val older = sealed(asOf(71, contentOf(now)))

        restore(now)
        assertEquals(listOf(Energy.Heavy), runBlocking { app.routines.inUse().first() }.map { it.energy })
        assertEquals(listOf(Energy.Medium), runBlocking { app.todos.open().first() }.map { it.todo.energy })

        restore(older)
        assertEquals(listOf(null), runBlocking { app.routines.inUse().first() }.map { it.energy })
        assertEquals(listOf(null), runBlocking { app.todos.open().first() }.map { it.todo.energy })
    }

    @Test
    fun `a backup keeps the energy an occurrence was done with, and one from before it has its routine's for those done`() {
        val laundry = app.routine("Wäsche", "10:00", energy = Energy.Heavy)
        app.history(laundry, "2026-10-20" to Done, "2026-10-21" to Missed)
        runBlocking { app.testDatabase.routines().update(checkNotNull(app.routines.get(laundry)).copy(energy = Energy.Light)) }
        val now = exported()
        val older = sealed(asOf(72, contentOf(now)))
        val week = ReviewWeek(LocalDate.parse("2026-10-19"))

        restore(now)
        assertEquals("as it was done", 3, runBlocking { app.weekReviews.of(week) }.done.energy)

        restore(older)
        assertEquals("as its routine asks now", 1, runBlocking { app.weekReviews.of(week) }.done.energy)
    }

    @Test
    fun `a backup from before names on the lock screen loads with them off, and a backup now keeps them`() {
        app.routine("Arzttermin", "07:30", nameOnLockScreen = true)
        app.todo("Arzt anrufen", nameOnLockScreen = true)
        val now = exported()
        val older = sealed(asOf(34, contentOf(now)))

        restore(now)
        assertEquals(listOf(true), runBlocking { app.routines.inUse().first() }.map { it.style.nameOnLockScreen })
        assertEquals(listOf(true), runBlocking { app.todos.open().first() }.map { it.todo.style.nameOnLockScreen })

        restore(older)
        assertEquals(listOf(false), runBlocking { app.routines.inUse().first() }.map { it.style.nameOnLockScreen })
        assertEquals(listOf(false), runBlocking { app.todos.open().first() }.map { it.todo.style.nameOnLockScreen })
    }

    @Test
    fun `a backup keeps the tone chosen, not the sound itself, and one from before tones loads with the default`() {
        val morning = Tone.Of("content://media/internal/audio/media/12")
        app.routine("Vitamine", "07:30", tone = morning)
        app.todo("Arzt anrufen", tone = Tone.Silent)
        val now = exported()
        val older = sealed(asOf(35, contentOf(now)))

        restore(now)
        assertEquals(listOf(morning), runBlocking { app.routines.inUse().first() }.map { it.style.tone })
        assertEquals(listOf(Tone.Silent), runBlocking { app.todos.open().first() }.map { it.todo.style.tone })

        restore(older)
        assertEquals(listOf(Tone.Standard), runBlocking { app.routines.inUse().first() }.map { it.style.tone })
        assertEquals(listOf(Tone.Standard), runBlocking { app.todos.open().first() }.map { it.todo.style.tone })
    }

    @Test
    fun `a backup keeps coupled routines and what one done skipped, and one from before loads without couplings`() {
        val home = app.routine("Tabletten zu Hause", "08:00")
        app.routine("Tabletten auf der Arbeit", "09:00", coupledWith = setOf(home))
        runBlocking { app.routines.markDone(app.routines.dueOn(app.routines.today()).first().first().occurrenceId) }
        val now = exported()
        val older = sealed(asOf(36, contentOf(now)))

        restore(now)
        assertEquals(1, runBlocking { app.routines.coupledWith(home) }.size)
        assertEquals("Tabletten zu Hause", runBlocking { app.routines.dueOn(app.routines.today()).first() }.last().coveredBy)

        restore(older)
        assertEquals(emptySet<Long>(), runBlocking { app.routines.coupledWith(home) })
        assertEquals(null, runBlocking { app.routines.dueOn(app.routines.today()).first() }.last().coveredBy)
    }

    @Test
    fun `a backup of an older app version that does not fit how the data were laid out then is damaged`() {
        someOfEverything()
        // The data of this version, said to be of the one before: the wishes are tables too many for then.
        val content = contentOf(exported()).put("schema", 16)
        changeEverything()
        val changed = everything()

        assertProblem(BackupProblem.Damaged) { open(sealed(content)) }
        assertEquals(changed, everything())
    }

    @Test
    fun `a backup that does not fit the tables of the app is refused, and the data stay as they are`() {
        someOfEverything()
        val file = exported()
        changeEverything()
        val changed = everything()
        val unfitting: List<Pair<String, (JSONObject) -> Unit>> = listOf(
            "a table missing" to { it.tables().remove("tags") },
            "a table unknown" to { it.tables().put("passwords", it.tables().getJSONObject("tags")) },
            "a column unknown" to { it.table("tags").getJSONArray("columns").put("colour") },
            "a column missing" to { it.table("tags").put("columns", JSONArray(listOf("id"))) },
            "a row too short" to { it.rowsOf("tags").put(JSONArray(listOf(99))) },
            "text for a number" to { it.rowsOf("tags").getJSONArray(0).put(0, "eins") },
            "a number for text" to { it.rowsOf("tags").getJSONArray(0).put(1, 42) },
            "nothing where it must be" to { it.rowsOf("tags").getJSONArray(0).put(1, JSONObject.NULL) },
            "the same id twice" to { it.rowsOf("tags").put(it.rowsOf("tags").getJSONArray(0)) },
            "a tag on no to-do" to { it.rowsOf("todo_tags").getJSONArray(0).put(0, 999) },
            "a time not a time" to { it.put("created", "gestern") },
            "a list for a value" to { it.rowsOf("tags").getJSONArray(0).put(1, JSONArray()) },
            "a key unknown" to { it.put("passwords", JSONObject()) },
            "a key unknown in a table" to { it.table("tags").put("colour", "lila") },
            "a repetition the app cannot read" to { it.setFirst("routines", "repetition", "jede Woche") },
            "a recurrence the app cannot read" to { it.setFirst("todos", "recurrence", "monthly:32") },
            "a routine target the app cannot read" to { it.setFirst("routines", "target", "streak:0") },
            "a status the app cannot read" to { it.setFirst("occurrences", "status", "vielleicht") },
            "a sort the app cannot read" to { it.setFirst("note_folders", "sort", "zufällig") },
            "a folder within itself" to { it.setFirst("note_folders", "parent_id", it.rowsOf("note_folders").getJSONArray(0)[0]) },
            "a note in another tab than its folder" to { it.setFirst("note_folders", "tab_id", JSONObject.NULL) },
            "a note without a title" to { it.setFirst("notes", "title", " ") },
            "a note too long" to { it.setFirst("notes", "text", "x".repeat(NoteDraft.TEXT_MAX + 1)) },
            "a tab named as a tab the app has" to { it.setFirst("note_tabs", "name", "Alle") },
            "two tabs of the same name" to { it.rowsOf("note_tabs").put(JSONArray(listOf(99, "arabisch", 5, "changed"))) },
            "a folder without a name" to { it.setFirst("note_folders", "name", "") },
            "a time the app cannot read" to { it.setFirst("routines", "times", "halb acht") },
            "a date the app cannot read" to { it.setFirst("occurrences", "date", "2026-02-30") },
        )

        for ((what, change) in unfitting) {
            val content = contentOf(file).also(change)
            assertEquals(what, BackupProblem.Damaged, assertThrows(BackupException::class.java) { open(sealed(content)) }.problem)
        }
        assertProblem(BackupProblem.Damaged) { open(BackupFile.seal("{ kein JSON".toByteArray(), key())) }
        assertEquals(changed, everything())
    }

    @Test
    fun `a backup nested deeper than any the app makes is damaged, not a crash, and nothing changes`() {
        someOfEverything()
        val before = everything()
        // Within the size a backup may have, but nested far deeper than a parser's stack goes.
        val nested = """{"schema": ${HubDatabase.VERSION}, "created": "2026-10-23T05:00:00Z", "tables": {"notes": """ +
            """{"columns": [], "rows": ${"[".repeat(500_000)}"""

        assertProblem(BackupProblem.Damaged) { open(BackupFile.seal(nested.toByteArray(), key())) }
        assertEquals(before, everything())
    }

    @Test
    fun `the backup password is set once, and only its key is kept, sealed with the Keystore key`() {
        someOfEverything()
        assertFalse(runBlocking { backups.hasPassword() })
        assertThrows(IllegalStateException::class.java) { exported(setPassword = false) }

        runBlocking { backups.setPassword(PASSWORD) }

        assertTrue(runBlocking { backups.hasPassword() })
        val stored = app.settingsDao.values.values.joinToString()
        assertFalse(stored.contains(PASSWORD))
        assertThrows(IllegalStateException::class.java) { runBlocking { backups.setPassword("ein anderes Passwort") } }
        open(exported(setPassword = false), PASSWORD)
    }

    @Test
    fun `a new backup password has at least 10 characters, typed the same twice`() {
        assertEquals(PasswordProblem.TooShort, Backups.passwordProblem("Flieder", "Flieder"))
        assertEquals(PasswordProblem.NotRepeated, Backups.passwordProblem("Flieder und Lila", "Flieder und lila"))
        assertNull(Backups.passwordProblem("Fliederbaum", "Fliederbaum"))
    }

    @Test
    fun `restoring on a device without a backup password takes over the one of the backup`() {
        someOfEverything()
        val file = exported()
        app.settingsDao.values.clear()

        restore(file)

        assertTrue(runBlocking { backups.hasPassword() })
        open(exported(setPassword = false), PASSWORD)
    }

    @Test
    fun `restoring keeps the backup password set on this device`() {
        someOfEverything()
        val other = BackupKey.derive("das Passwort vom alten Handy", iterations = FEW_ITERATIONS)
        val made = exported()
        val file = BackupFile.seal(contentOf(made).toString().toByteArray(), other, attachmentsOf(made))

        restore(file, password = "das Passwort vom alten Handy")

        open(exported(setPassword = false), PASSWORD)
        assertProblem(BackupProblem.WrongPassword) { open(exported(setPassword = false), password = "das Passwort vom alten Handy") }
    }

    @Test
    fun `the settings of this device are no part of a backup`() {
        runBlocking { app.testDatabase.settings().put(Setting("design", "dark")) }
        val file = exported()
        runBlocking { app.testDatabase.settings().put(Setting("design", "light")) }

        restore(file)

        assertEquals("light", runBlocking { app.testDatabase.settings().get("design") })
        assertFalse(contentOf(file).tables().has("settings"))
    }

    @Test
    fun `after a restore, the reminders follow the data restored`() {
        val vitamins = app.routine("Vitamine", "07:30")
        val file = exported()
        runBlocking { app.routines.delete(vitamins) }
        assertEquals(emptyList<Any>(), reminderAlarms())

        restore(file)

        assertEquals(listOf(Instant.parse("2026-10-23T05:30:00Z")), reminderAlarms())
    }

    @Test
    fun `review logs are carried in their own record outside the content tables and come back intact`() {
        val made = someOfEverything()
        val file = exported()

        val opened = BackupFile.open(file, PASSWORD)
        val raw = JSONObject(String(opened.plaintext, Charsets.UTF_8))
        assertTrue(raw.has("review_logs"))
        assertFalse(raw.getJSONObject("tables").has("card_reviews"))
        val reviewBytes = opened.attachments.first()
        assertEquals(reviewBytes.size.toLong(), raw.getLong("review_logs"))
        val reviewJson = JSONObject(String(reviewBytes, Charsets.UTF_8))
        assertEquals(setOf("card_reviews", "lern_protokoll"), reviewJson.keys().asSequence().toSet())

        changeEverything()
        restore(file)

        assertEquals(made.getValue("card_reviews"), everything().getValue("card_reviews"))
        assertEquals(made, everything())
    }

    @Test
    fun `a format-3 backup with review logs still inside the content tables opens and restores cleanly`() {
        val made = someOfEverything()
        val now = exported()
        val older = BackupFile.seal3(contentOf(now).toString().toByteArray(), key(), attachmentsOf(now))

        val opened = BackupFile.open(older, PASSWORD)
        val raw = JSONObject(String(opened.plaintext, Charsets.UTF_8))
        assertFalse(raw.has("review_logs"))
        assertTrue(raw.getJSONObject("tables").has("card_reviews"))

        changeEverything()
        restore(older)

        assertEquals(made.getValue("card_reviews"), everything().getValue("card_reviews"))
        assertEquals(made, everything())
    }

    @Test
    fun `tampered, missing, truncated, oversized or misplaced review-log records are refused as damaged`() {
        someOfEverything()
        val file = exported()
        changeEverything()
        val before = everything()

        val opened = BackupFile.open(file, PASSWORD)
        val raw = JSONObject(String(opened.plaintext, Charsets.UTF_8))
        val records = opened.attachments
        val reviewBytes = records.first()

        // Missing review-log record.
        assertProblem(BackupProblem.Damaged) { open(BackupFile.seal(opened.plaintext, key(), records.drop(1))) }
        // Truncated review-log record.
        assertProblem(BackupProblem.Damaged) {
            open(BackupFile.seal(opened.plaintext, key(), listOf(reviewBytes.copyOf(reviewBytes.size - 1)) + records.drop(1)))
        }
        // Extra trailing record after the review-log record.
        assertProblem(BackupProblem.Damaged) { open(BackupFile.seal(opened.plaintext, key(), records + byteArrayOf(1))) }
        // Declared size <= 0, non-integer, or beyond MAX_REVIEW_LOGS_BYTES.
        for (bad in listOf<Any>(0, -5, "12", BackupContent.MAX_REVIEW_LOGS_BYTES + 1)) {
            val badContent = JSONObject(raw.toString()).put("review_logs", bad)
            assertProblem(BackupProblem.Damaged) { open(BackupFile.seal(badContent.toString().toByteArray(), key(), records)) }
        }
        // Non-review-log table smuggled into the review_logs record.
        val smuggled = JSONObject().put("routines", JSONObject().put("columns", JSONArray(listOf("id"))).put("rows", JSONArray()))
            .toString().toByteArray()
        val withSmuggled = JSONObject(raw.toString()).put("review_logs", smuggled.size)
        assertProblem(BackupProblem.Damaged) {
            open(BackupFile.seal(withSmuggled.toString().toByteArray(), key(), listOf(smuggled) + records.drop(1)))
        }
        // Duplicate table present in both main tables and review_logs record.
        val duplicated = JSONObject(raw.toString()).apply {
            getJSONObject("tables").put("card_reviews", JSONObject(String(reviewBytes, Charsets.UTF_8)).getJSONObject("card_reviews"))
        }
        assertProblem(BackupProblem.Damaged) { open(BackupFile.seal(duplicated.toString().toByteArray(), key(), records)) }
        // Flipped byte inside the encrypted file (covering header/records/tags).
        val flipped = file.copyOf().also { it[it.size - 20] = (it[it.size - 20].toInt() xor 1).toByte() }
        assertProblem(BackupProblem.Damaged) { open(flipped) }

        assertEquals(before, everything())
    }

    @Test
    fun `review logs larger than one piece are split across records and read back whole`() {
        val pad = "x".repeat(500)
        val rows = List(9_000) { index -> listOf<Any?>(index.toLong() + 1, 1L, pad) }
        val original = BackupContent(
            schema = HubDatabase.VERSION,
            created = Instant.parse("2026-10-23T05:00:00Z"),
            tables = mapOf(
                "card_reviews" to TableRows(listOf("id", "card_id", "note"), rows),
            ),
        )

        val json = original.toJson()
        val pieces = original.records().toList()
        assertTrue(pieces.size >= 2)
        assertTrue(pieces.sumOf { it.size } > BackupContent.PIECE_BYTES)
        assertFalse(JSONObject(String(json, Charsets.UTF_8)).getJSONObject("tables").has("card_reviews"))

        val iterator = pieces.iterator()
        val parsed = BackupContent.fromJson(json, records = { if (iterator.hasNext()) iterator.next() else null })
        assertFalse(iterator.hasNext())
        assertEquals(rows.size, parsed.tables.getValue("card_reviews").rows.size)
        assertEquals(rows.first(), parsed.tables.getValue("card_reviews").rows.first())
        assertEquals(rows.last(), parsed.tables.getValue("card_reviews").rows.last())
    }

    @Test
    fun `changing the backup password and nightly backup keep review logs intact`() {
        val made = someOfEverything()
        runBlocking { backups.setPassword(PASSWORD) }
        val newPassword = "Neues Passwort für die Nacht"
        assertTrue(runBlocking { backups.changePassword(PASSWORD, newPassword) })

        runBlocking { app.nightlyBackups.choose("content://ordner") }
        val file = app.backupFolder.files.values.single()
        assertTrue(JSONObject(String(BackupFile.open(file, newPassword).plaintext, Charsets.UTF_8)).has("review_logs"))

        changeEverything()
        restore(file, password = newPassword)

        assertEquals(made.getValue("card_reviews"), everything().getValue("card_reviews"))
        assertEquals(made, everything())
    }

    @Test
    fun `lern_protokoll travels in the dedicated review_logs record and restores cleanly`() {
        val made = someOfEverything()
        val file = exported()

        val opened = BackupFile.open(file, PASSWORD)
        val rawContent = JSONObject(String(opened.plaintext, Charsets.UTF_8))
        assertTrue(rawContent.has("review_logs"))
        assertFalse(rawContent.getJSONObject("tables").has("lern_protokoll"))
        assertTrue(rawContent.has("learning_data"))
        assertFalse(rawContent.getJSONObject("tables").has("lern_karten"))
        assertFalse(rawContent.getJSONObject("tables").has("lern_teilfragen"))
        assertFalse(rawContent.getJSONObject("tables").has("lern_karte_schlagwoerter"))

        changeEverything()
        restore(file)

        assertEquals(made.getValue("lern_faecher"), everything().getValue("lern_faecher"))
        assertEquals(made.getValue("lern_themen"), everything().getValue("lern_themen"))
        assertEquals(made.getValue("lern_karten"), everything().getValue("lern_karten"))
        assertEquals(made.getValue("lern_teilfragen"), everything().getValue("lern_teilfragen"))
        assertEquals(made.getValue("lern_protokoll"), everything().getValue("lern_protokoll"))
        assertEquals(made.getValue("lern_pruefungen"), everything().getValue("lern_pruefungen"))
        assertEquals(made.getValue("lern_schlagwoerter"), everything().getValue("lern_schlagwoerter"))
        assertEquals(made.getValue("lern_thema_schlagwoerter"), everything().getValue("lern_thema_schlagwoerter"))
        assertEquals(made.getValue("lern_karte_schlagwoerter"), everything().getValue("lern_karte_schlagwoerter"))
    }

    @Test
    fun `a backup of version 74 restores cleanly with empty Lernen tables`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(74, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        val added = tablesSince(74)
        assertEquals(
            setOf(
                "lern_faecher", "lern_themen", "lern_karten", "lern_teilfragen", "lern_protokoll",
                "lern_pruefungen", "lern_schlagwoerter", "lern_thema_schlagwoerter", "lern_karte_schlagwoerter",
                "lern_bilder", "lern_settings", "lern_ordner",
            ),
            added,
        )
        added.forEach { table -> assertTrue("Expected $table empty", restored.getValue(table).isEmpty()) }
        assertEquals(made - added, restored - added)
    }

    @Test
    fun `a backup of version 76 restores cleanly with empty Lernen exams and keywords`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(76, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        val added = tablesSince(76)
        assertEquals(
            setOf(
                "lern_pruefungen", "lern_schlagwoerter", "lern_thema_schlagwoerter", "lern_karte_schlagwoerter",
                "lern_bilder", "lern_settings", "lern_ordner",
            ),
            added,
        )
        added.forEach { table -> assertTrue("Expected $table empty", restored.getValue(table).isEmpty()) }
        // lern_themen had no exam_id in v76, so migrated rows have exam_id = null; lern_faecher had no daily_limit.
        val migratedTopics = runBlocking { app.testDatabase.learning().topicsOf(1L) }
        assertTrue(migratedTopics.all { it.examId == null })
        val migratedSubjects = runBlocking { app.testDatabase.learning().allSubjects() }
        assertTrue(migratedSubjects.all { it.dailyLimit == null })
        assertEquals(made.getValue("lern_teilfragen"), restored.getValue("lern_teilfragen"))
        assertEquals(made.getValue("lern_protokoll"), restored.getValue("lern_protokoll"))
    }

    @Test
    fun `a backup of version 77 restores cleanly with null learn_key and not archived`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(77, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        val cards = runBlocking { app.testDatabase.learning().cardsOf(1L) }
        assertTrue(cards.isNotEmpty())
        assertTrue(cards.all { it.learnKey == null && !it.archived && it.imageId == null })
        assertEquals(
            made - setOf("lern_bilder", "lern_karten", "lern_settings", "lern_ordner", "lern_faecher"),
            restored - setOf("lern_bilder", "lern_karten", "lern_settings", "lern_ordner", "lern_faecher"),
        )
    }

    @Test
    fun `a backup of version 78 restores cleanly with card origin on lern_protokoll`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(78, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        val reviews = runBlocking { app.testDatabase.backup().learningReviews() }
        assertTrue(reviews.all { it.origin == de.emilyshub.learning.LearningReview.ORIGIN_CARD })
        assertEquals(
            made - setOf("lern_bilder", "lern_karten", "lern_settings", "lern_ordner", "lern_faecher"),
            restored - setOf("lern_bilder", "lern_karten", "lern_settings", "lern_ordner", "lern_faecher"),
        )
    }

    @Test
    fun `a backup of version 79 restores cleanly with empty lern_bilder and null image_id`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(79, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        assertEquals(setOf("lern_bilder", "lern_settings", "lern_ordner"), tablesSince(79))
        assertTrue(restored.getValue("lern_bilder").isEmpty())
        val cards = runBlocking { app.testDatabase.learning().cardsOf(1L) }
        assertTrue(cards.isNotEmpty())
        assertTrue(cards.all { it.imageId == null && it.occlusionJson == null })
        assertEquals(
            made - setOf("lern_bilder", "lern_karten", "lern_settings", "lern_ordner", "lern_faecher"),
            restored - setOf("lern_bilder", "lern_karten", "lern_settings", "lern_ordner", "lern_faecher"),
        )
    }

    @Test
    fun `a backup of version 80 restores cleanly with empty lern_settings and null Lernen limits`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(80, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        assertEquals(setOf("lern_settings", "lern_ordner"), tablesSince(80))
        assertTrue(restored.getValue("lern_settings").isEmpty())
        assertTrue(restored.getValue("lern_ordner").isEmpty())
        val subjects = runBlocking { app.testDatabase.learning().allSubjects() }
        assertTrue(subjects.isNotEmpty())
        assertTrue(subjects.all { it.dailyLimit == null && it.folderId == null && !it.pinned })
        assertEquals(
            made - setOf("lern_settings", "lern_ordner", "lern_faecher"),
            restored - setOf("lern_settings", "lern_ordner", "lern_faecher"),
        )
    }

    @Test
    fun `a backup of version 81 restores cleanly with empty lern_ordner and unpinned root subjects`() {
        val made = someOfEverything()
        val file = exported()
        val old = sealed(asOf(81, contentOf(file)), attachmentsOf(file))

        changeEverything()
        restore(old)

        val restored = everything()
        assertEquals(setOf("lern_ordner"), tablesSince(81))
        assertTrue(restored.getValue("lern_ordner").isEmpty())
        val subjects = runBlocking { app.testDatabase.learning().allSubjects() }
        assertTrue(subjects.isNotEmpty())
        assertTrue(subjects.all { it.folderId == null && !it.pinned })
        assertEquals(made - setOf("lern_ordner", "lern_faecher"), restored - setOf("lern_ordner", "lern_faecher"))
    }

    @Test
    fun `a backup with an unreadable Lernbild nulls referencing card image_id FK-safely and restores cleanly`() {
        someOfEverything()
        val image = runBlocking { app.testDatabase.learning().allImages().single() }
        val cardWithImage = runBlocking { app.testDatabase.learning().cardsOf(1L).first { it.imageId == image.id } }
        // Corrupt the encrypted Lernbild file in the Ablage so it cannot be decrypted on export.
        java.io.File(app.filesDir, "attachments/${image.file}").writeBytes(ByteArray(32) { 0x7F })

        val file = exported()
        changeEverything()
        restore(file)

        assertTrue("unreadable Lernbild row was dropped on export", runBlocking { app.testDatabase.learning().allImages() }.isEmpty())
        val restoredCard = runBlocking { app.testDatabase.learning().card(cardWithImage.id) }
        assertEquals("referencing card stays intact with null imageId", null, restoredCard?.imageId)
        assertEquals(cardWithImage.text, restoredCard?.text)
    }

    /**
     * Two routines, one with a checklist ticked in part today and its run running, tags, places by WLAN and GPS, to-dos at them, wishes, notes
     * in a folder of a tab and in none, and, unless the data are to be as an app [before19] made them, a to-do coming again, ticked
     * off once, and a routine under a goal, aiming at a streak; a thought in the inbox.
     */
    private fun someOfEverything(before19: Boolean = false): Map<String, List<List<Any?>>> {
        val home = app.place("Zuhause", "FRITZ!Box 7590")
        val shop = app.place("Supermarkt", area = Area(Coordinates(52.52, 13.405), radius = 150))
        val health = app.tag("Gesundheit")
        val sport = app.tag("Sport")
        val vitamins = app.routine("Vitamine", "07:30", checklist = listOf("Vitamin D", "Magnesium"),
            // Minutes came with version 51: data as an older version made them have none.
            minutes = if (before19) emptyList() else listOf(null, 2), tags = setOf(health),
        )
        app.routine("Yoga", "18:00", tags = setOf(sport), places = setOf(home))
        app.history(vitamins, "2026-10-20" to Dropped, "2026-10-21" to Missed, "2026-10-22" to Done)
        runBlocking {
            val occurrence = app.testDatabase.routines().occurrencesOn(vitamins, LocalDate.parse("2026-10-23")).single()
            app.routines.tick(occurrence.id, app.routines.checklist(vitamins).first().id, ticked = true)
            // Its run running (SPEC.md §2, Ablauf-Modus), at the step left. For data as an older version made them, without
            // the occurrence's first start, which came with version 50; the run itself, of 51, such a backup leaves out.
            if (before19) {
                val left = app.routines.checklist(vitamins).last().id
                app.testDatabase.runs().save(RunRow(occurrence.id, vitamins, stepItemId = left, stepStartedAt = app.clock.now))
            } else {
                app.runs.start(occurrence.id, vitamins)
            }
        }
        val milk = app.todo("Milch kaufen", checklist = listOf("Hafermilch"), tags = setOf(health), places = setOf(shop))
        app.todo("Steuer machen")
        val northernLights = app.wish("Nordlichter sehen", period = "Winter 2027")
        if (!before19) {
            val rent = app.todo("Miete überweisen", due = Due.On(LocalDate.parse("2026-10-01")), recurrence = Recurrence.Monthly(1))
            runBlocking { app.todos.markDone(rent) }
            app.routine("Vokabeln", "20:00", goal = northernLights, target = RoutineTarget.Streak(30))
        }
        app.wish("Marathon laufen", status = WishStatus.Done, doneOn = LocalDate.parse("2026-10-03"), tags = setOf(sport))
        app.wish("Flüge buchen", parent = northernLights)
        runBlocking {
            val links = setOf(NoteLink.Todo(milk), NoteLink.Routine(vitamins))
            val shopping = app.notes.create(NoteDraft("Einkauf", "- [ ] Hafermilch", links = links))
            app.notes.pinOnToday(shopping, pinned = true)
            val arabic = app.notes.createTab("Arabisch")
            val grammar = app.notes.createFolder("Grammatik", Container(arabic))
            app.notes.sort(Container(arabic, grammar), NoteSort.Manual)
            app.notes.sort(Container(), NoteSort.Name)
            app.notes.pinFolder(grammar, pinned = true)
            val inGrammar = Container(arabic, grammar)
            val verbs = app.notes.create(NoteDraft("Verben", "## Präsens\n**kataba** – schreiben", container = inGrammar))
            app.notes.update(verbs, NoteDraft("Verben", "## Präsens", inGrammar, setOf(NoteLink.Goal(northernLights)), setOf(sport)))
            app.notes.pinNote(verbs, pinned = true)
            val food = app.ledger.categories().first().first { it.name == "Lebensmittel" }
            app.ledger.saveNew(BookingDraft(BookingKind.Expense, "45,30", LocalDate.parse("2026-10-21"), food.id, "Wocheneinkauf"))
            val rent = app.ledger.categories().first().first { it.name == "Wohnen" }
            app.ledger.createTemplate(
                RecurringDraft(BookingKind.Expense, "850", rent.id, "Miete", BookingInterval.Monthly, 1, YearMonth.of(2026, 10)),
            )
            app.ledger.setBudget(food.id, 30_000)
            app.ledger.setTotalBudget(TotalBudget.Fixed(200_000))
            app.ledger.close(YearMonth.of(2026, 9), carryOver = true)
            app.ledger.setTotalBudgetIn(YearMonth.of(2026, 12), TotalBudget.FromIncome(10_000))
            val rentId = app.ledger.templates().first().first().id
            app.subscriptions.save(
                SubscriptionEditing.New,
                SubscriptionDraft("Miete", recurringId = rentId, note = "Kündigung schriftlich", cancelBy = LocalDate.parse("2027-01-31")),
            )
            val arabicLessons = (app.languages.createLanguage("Arabisch") as Saving.Saved).id
            val amal = app.languages.saveTeacher(TeacherEditing.New, TeacherDraft("Amal", "italki", setOf(arabicLessons))) as Saving.Saved
            val a2 = app.languages.createExam(arabicLessons, ExamDraft("A2", LocalDate.parse("2026-12-25"), goalId = northernLights)) as Saving.Saved
            val numbers = app.languages.createTopic(arabicLessons, "Zahlen", a2.id) as Saving.Saved
            app.languages.setTopicDone(numbers.id, done = true)
            app.languages.save(
                LessonEditing.New,
                LessonDraft(
                    LocalDate.parse("2026-11-02"), "45", arabicLessons, amal.id, price = "12,50", note = "## Verben",
                    topicIds = setOf(numbers.id), newTopics = listOf("Verben"),
                    attachments = listOf(
                        (app.lessonFiles.importPdf(app.lessonDocuments.put("Blatt.pdf", "%PDF-1.7 Arbeitsblatt".toByteArray()), 0) as AttachmentImport.Added)
                            .attachment,
                    ),
                ),
            )
            app.languages.setExamTaken(a2.id, taken = true, result = "bestanden")
            val book = app.flashcards.create(arabicLessons, CardDraft("كتاب", "Buch", "kitāb", "Plural: كتب", numbers.id)) as Saving.Saved
            app.flashcards.answer(book.id, Rating.Good)
            app.wishes.update(
                northernLights,
                checkNotNull(app.wishes.editing(northernLights)?.original).copy(cardLanguageId = arabicLessons, cardCount = "500"),
            )
            app.inbox.capture("Zahnarzt anrufen\nwegen Kontrolle")
            app.reasons.save(null, ReasonDraft("Lina und ihr Lachen"))
            app.safetyPlan.add(PlanSection.Helpers, "Lina anrufen")
            app.safetyPlan.rename(PlanSection.Professionals, "Meine Ärztin")
            // Yesterday a Schontag (#168), with what was done on it kept.
            app.routines.rest(LocalDate.parse("2026-10-22"))
            app.flashcards.setOverallLimit(200)
            app.ledger.setOpening(YearMonth.of(2026, 11), -8_520)
            app.ledger.setBudgetIn(YearMonth.of(2026, 12), food.id, 45_000)
            app.ledger.createTemplate(
                RecurringDraft(
                    BookingKind.Expense, "9,99", rent.id, "Streaming", BookingInterval.Monthly, 5, YearMonth.of(2026, 9),
                    RecurrenceEnd.AfterTimes(12),
                ),
            )
            val ldao = app.testDatabase.learning()
            val folderId = ldao.insertFolder(
                de.emilyshub.learning.SubjectFolder(name = "Vorklinik", createdAt = app.clock.now),
            )
            val subjectId = ldao.insertSubject(
                de.emilyshub.learning.Subject(
                    name = "Physiologie",
                    createdAt = app.clock.now,
                    dailyLimit = 80,
                    folderId = folderId,
                    pinned = true,
                ),
            )
            ldao.setSettings(de.emilyshub.learning.LearningSettings(dailyLimit = 240))
            val examId = ldao.insertExam(
                de.emilyshub.learning.LearningExam(
                    subjectId = subjectId,
                    name = "Physikum",
                    date = LocalDate.parse("2027-03-15"),
                    taken = false,
                    result = "",
                    createdAt = app.clock.now,
                ),
            )
            val topicId = ldao.insertTopic(
                de.emilyshub.learning.LearningTopic(
                    subjectId = subjectId,
                    name = "Atmung",
                    createdAt = app.clock.now,
                    examId = examId,
                ),
            )
            val imageBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x10, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50)
            val imageFile = app.lessonFiles.vault.keep(imageBytes)
            val imageId = app.lessonFiles.vault.changing(app.testDatabase) {
                take(imageFile)
                ldao.insertImage(
                    de.emilyshub.learning.LearningImage(
                        sha256 = "0".repeat(64),
                        sourceSha256 = "1".repeat(64),
                        file = imageFile,
                        bytes = imageBytes.size.toLong(),
                        width = 640,
                        height = 480,
                        createdAt = app.clock.now,
                    ),
                )
            }
            val cardId = ldao.insertCard(
                de.emilyshub.learning.LearningCard(
                    subjectId = subjectId,
                    topicId = topicId,
                    text = "Der normale pH-Wert des arteriellen Blutes liegt bei {{c1::7,35–7,45}}.",
                    note = "Säure-Basen-Haushalt",
                    source = "Silbernagl",
                    edition = "2024",
                    searchText = "Der normale pH-Wert des arteriellen Blutes liegt bei 7,35–7,45. Säure-Basen-Haushalt Silbernagl 2024",
                    createdAt = app.clock.now,
                    imageId = imageId,
                ),
            )
            val keywordId = ldao.insertKeyword(
                de.emilyshub.learning.LearningKeyword(
                    name = "Säure-Basen",
                    createdAt = app.clock.now,
                ),
            )
            ldao.insertTopicKeyword(de.emilyshub.learning.LearningTopicKeyword(topicId = topicId, keywordId = keywordId))
            ldao.insertCardKeyword(de.emilyshub.learning.LearningCardKeyword(cardId = cardId, keywordId = keywordId))
            val subqId = ldao.insertSubquestion(
                de.emilyshub.learning.LearningSubquestion(
                    cardId = cardId,
                    subquestionKey = "c1",
                    demand = de.emilyshub.learningcore.Demand.Medium,
                    stability = 3.5,
                    difficulty = 5.0,
                    firstReview = LocalDate.parse("2026-10-23"),
                    lastReview = LocalDate.parse("2026-10-23"),
                    due = LocalDate.parse("2026-10-27"),
                    interval = 4,
                ),
            )
            ldao.insertReview(
                de.emilyshub.learning.LearningReview(
                    subquestionId = subqId,
                    cardId = cardId,
                    at = app.clock.now,
                    grade = 3,
                    wasDue = false,
                    inWorkload = true,
                ),
            )
        }
        return everything().also { all -> assertTrue("Some of everything: $all", all.values.all { it.isNotEmpty() }) }
    }

    private fun changeEverything() = runBlocking {
        app.routines.inUse().first().forEach { app.routines.delete(it.id) }
        app.tags.all().first().forEach { app.tags.delete(it.id) }
        app.todo("Neues To-do")
        app.wish("Neuer Wunsch")
        app.notes.create(NoteDraft("Neue Notiz"))
        app.inbox.capture("Neuer Gedanke")
    }

    /** Every row of every table but the settings, read here on its own, without the backups. */
    private fun everything(): Map<String, List<List<Any?>>> {
        val db = app.testDatabase.openHelper.readableDatabase
        val tables = db.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite%' " +
                "AND name NOT IN ('android_metadata', 'room_master_table', 'settings') ORDER BY name",
        ).use { cursor -> List(cursor.count) { cursor.moveToNext(); cursor.getString(0) } }
        return tables.associateWith { table ->
            // By the first two columns, or the only one.
            val order = db.query("SELECT * FROM `$table` LIMIT 0").use { if (it.columnCount > 1) "1, 2" else "1" }
            db.query("SELECT * FROM `$table` ORDER BY $order").use { cursor ->
                List(cursor.count) {
                    cursor.moveToNext()
                    List(cursor.columnCount) { column ->
                        when (cursor.getType(column)) {
                            android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(column)
                            android.database.Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(column)
                            android.database.Cursor.FIELD_TYPE_NULL -> null
                            else -> cursor.getString(column)
                        }
                    }
                }
            }
        }
    }

    private fun exported(setPassword: Boolean = true): ByteArray {
        if (setPassword) runBlocking { backups.setPassword(PASSWORD) }
        val file = ByteArrayOutputStream()
        runBlocking { backups.export { file } }
        return file.toByteArray()
    }

    private fun open(file: ByteArray, password: String = PASSWORD): Backup =
        runBlocking { backups.open({ ByteArrayInputStream(file) }, password) }

    private fun restore(file: ByteArray, password: String = PASSWORD) = runBlocking { backups.restore(open(file, password)) }

    /** The backup's JSON with any out-of-band review_logs and learning_data folded back into "tables". */
    private fun contentOf(file: ByteArray): JSONObject {
        val opened = BackupFile.open(file, PASSWORD)
        val content = JSONObject(String(opened.plaintext, Charsets.UTF_8))
        var offset = 0
        if (content.has("review_logs")) {
            val size = content.remove("review_logs").let { (it as Number).toInt() }
            val pieces = (size + BackupContent.PIECE_BYTES - 1) / BackupContent.PIECE_BYTES
            val combined = ByteArrayOutputStream().apply {
                opened.attachments.subList(offset, offset + pieces).forEach(::write)
            }.toByteArray()
            offset += pieces
            val logs = JSONObject(String(combined, Charsets.UTF_8))
            val tables = content.getJSONObject("tables")
            logs.keys().forEachRemaining { name -> tables.put(name, logs.getJSONObject(name)) }
        }
        if (content.has("learning_data")) {
            val size = content.remove("learning_data").let { (it as Number).toInt() }
            val pieces = (size + BackupContent.PIECE_BYTES - 1) / BackupContent.PIECE_BYTES
            val compressed = ByteArrayOutputStream().apply {
                opened.attachments.subList(offset, offset + pieces).forEach(::write)
            }.toByteArray()
            val plain = java.util.zip.GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
            val bulk = JSONObject(String(plain, Charsets.UTF_8))
            val tables = content.getJSONObject("tables")
            bulk.keys().forEachRemaining { name -> tables.put(name, bulk.getJSONObject(name)) }
        }
        return content
    }

    /** [content] sealed as a backup, with the [attachments] it lists following it. */
    private fun sealed(content: JSONObject, attachments: List<ByteArray> = emptyList()): ByteArray {
        val carried = if (content.optInt("schema", HubDatabase.VERSION) < 80) {
            attachments.take(content.optJSONArray("attachments")?.length() ?: 0)
        } else {
            attachments
        }
        return BackupFile.seal(content.toString().toByteArray(), key(), carried)
    }

    /** The attachments [file] carries after its content (excluding any review_logs and learning_data pieces folded into [contentOf]). */
    private fun attachmentsOf(file: ByteArray): List<ByteArray> {
        val opened = BackupFile.open(file, PASSWORD)
        val content = JSONObject(String(opened.plaintext, Charsets.UTF_8))
        var skip = 0
        if (content.has("review_logs")) {
            val size = (content.get("review_logs") as Number).toInt()
            skip += (size + BackupContent.PIECE_BYTES - 1) / BackupContent.PIECE_BYTES
        }
        if (content.has("learning_data")) {
            val size = (content.get("learning_data") as Number).toInt()
            skip += (size + BackupContent.PIECE_BYTES - 1) / BackupContent.PIECE_BYTES
        }
        return opened.attachments.drop(skip)
    }

    private fun key() = BackupKey.derive(PASSWORD, iterations = FEW_ITERATIONS)

    /**
     * [content] as [version] made it (SPEC.md §10): only the tables and columns that version had, as Room exported its
     * schema, so that a schema change needs nothing here.
     */
    private fun asOf(version: Int, content: JSONObject): JSONObject {
        val layout = migration().dataColumnsOf(version)
        val tables = content.tables()
        // Before 80, lern_bilder did not exist; drop its carried attachment entries along with the table.
        if (version < 80 && tables.has("lern_bilder") && content.has("attachments")) {
            val cols = content.table("lern_bilder").getJSONArray("columns").let { a -> List(a.length(), a::getString) }
            val fileIdx = cols.indexOf("file")
            val rows = content.rowsOf("lern_bilder")
            val droppedFiles = (0 until rows.length()).mapNotNull { rows.getJSONArray(it).optString(fileIdx).takeIf(String::isNotEmpty) }.toSet()
            val kept = org.json.JSONArray()
            val existing = content.getJSONArray("attachments")
            for (i in 0 until existing.length()) {
                val item = existing.getJSONArray(i)
                if (item.getString(0) !in droppedFiles) kept.put(item)
            }
            content.put("attachments", kept)
        }
        // Until 74, FSRS state lived on `cards` and `card_reviews` used `reverse` instead of `prompt_key` (#202).
        if (version < 74 && tables.has("card_prompts")) {
            val promptCols = content.table("card_prompts").getJSONArray("columns").let { a -> List(a.length(), a::getString) }
            val promptRows = content.rowsOf("card_prompts")
            val byCardAndKey = mutableMapOf<Pair<Long, String>, Map<String, Any>>()
            for (i in 0 until promptRows.length()) {
                val row = promptRows.getJSONArray(i)
                val map = promptCols.indices.associate { idx -> promptCols[idx] to row.get(idx) }
                val cardId = (map.getValue("card_id") as Number).toLong()
                val key = map.getValue("prompt_key") as String
                byCardAndKey[cardId to key] = map
            }
            val legacyCardsCols = layout["cards"].orEmpty()
            if (tables.has("cards") && legacyCardsCols.isNotEmpty()) {
                val cardCols = content.table("cards").getJSONArray("columns").let { a -> List(a.length(), a::getString) }
                val cardIdIdx = cardCols.indexOf("id")
                val cardRows = content.rowsOf("cards")
                val fsrsMappings = listOf(
                    "stability" to ("front" to "stability"),
                    "difficulty" to ("front" to "difficulty"),
                    "first_review" to ("front" to "first_review"),
                    "last_review" to ("front" to "last_review"),
                    "due" to ("front" to "due"),
                    "interval" to ("front" to "interval"),
                    "reverse_stability" to ("back" to "stability"),
                    "reverse_difficulty" to ("back" to "difficulty"),
                    "reverse_first_review" to ("back" to "first_review"),
                    "reverse_last_review" to ("back" to "last_review"),
                    "reverse_due" to ("back" to "due"),
                    "reverse_interval" to ("back" to "interval"),
                )
                for ((col, src) in fsrsMappings) {
                    if (col in legacyCardsCols && col !in cardCols) {
                        content.table("cards").getJSONArray("columns").put(col)
                        for (r in 0 until cardRows.length()) {
                            val row = cardRows.getJSONArray(r)
                            val cardId = (row.get(cardIdIdx) as Number).toLong()
                            row.put(byCardAndKey[cardId to src.first]?.get(src.second) ?: JSONObject.NULL)
                        }
                    }
                }
            }
            val legacyReviewCols = layout["card_reviews"].orEmpty()
            if (tables.has("card_reviews") && "reverse" in legacyReviewCols) {
                val reviewCols = content.table("card_reviews").getJSONArray("columns").let { a -> List(a.length(), a::getString) }
                if ("reverse" !in reviewCols) {
                    val keyIdx = reviewCols.indexOf("prompt_key")
                    content.table("card_reviews").getJSONArray("columns").put("reverse")
                    val reviewRows = content.rowsOf("card_reviews")
                    for (r in 0 until reviewRows.length()) {
                        val row = reviewRows.getJSONArray(r)
                        val isBack = keyIdx >= 0 && row.optString(keyIdx) == "back"
                        row.put(if (isBack) 1 else 0)
                    }
                }
            }
        }
        tables.keys().asSequence().toList().filter { it !in layout }.forEach(tables::remove)
        for ((table, columns) in layout) {
            val names = content.table(table).getJSONArray("columns").let { all -> List(all.length(), all::getString) }
            content.withoutColumns(table, *(names - columns.toSet()).toTypedArray())
        }
        // Until 69 the vowel marks were a switch under another name (#174), which today's content does not have: off.
        if ("hide_vowel_marks" in layout["languages"].orEmpty()) content.withColumn("languages", "hide_vowel_marks", 0)
        // The attachments came with the version that made them files of their own.
        if (version < 47) content.remove("attachments")
        return content.put("schema", version)
    }

    /** The tables of the app's data that came after [version], as Room exported its schemas. */
    private fun tablesSince(version: Int): Set<String> = migration().let { schemas ->
        schemas.dataColumnsOf(HubDatabase.VERSION).keys - schemas.dataColumnsOf(version).keys
    }

    private fun migration() = BackupMigration(app) { FrameworkSQLiteOpenHelperFactory() }

    private fun JSONObject.withoutColumns(table: String, vararg names: String) = apply {
        val columns = table(table).getJSONArray("columns")
        val rows = rowsOf(table)
        for (name in names) {
            val index = (0 until columns.length()).first { columns.getString(it) == name }
            columns.remove(index)
            for (row in 0 until rows.length()) rows.getJSONArray(row).remove(index)
        }
    }

    /** With a column [name] added to [table], [value] in each of its rows. */
    private fun JSONObject.withColumn(table: String, name: String, value: Any) = apply {
        table(table).getJSONArray("columns").put(name)
        val rows = rowsOf(table)
        for (row in 0 until rows.length()) rows.getJSONArray(row).put(value)
    }

    private fun JSONObject.tables() = getJSONObject("tables")

    private fun JSONObject.table(name: String) = tables().getJSONObject(name)

    private fun JSONObject.rowsOf(table: String) = table(table).getJSONArray("rows")

    /** Sets the [column] of the first row of [table] to [value]. */
    private fun JSONObject.setFirst(table: String, column: String, value: Any) {
        val columns = table(table).getJSONArray("columns")
        rowsOf(table).getJSONArray(0).put((0 until columns.length()).first { columns.getString(it) == column }, value)
    }

    private fun reminderAlarms() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        .alarmsFor(ReminderReceiver.ACTION_REMIND).map { Instant.ofEpochMilli(it.triggerAtMs) }

    private fun assertProblem(problem: BackupProblem, block: () -> Unit) {
        assertEquals(problem, assertThrows(BackupException::class.java, block).problem)
    }

    private companion object {
        const val PASSWORD = "Flieder und Lila"
        const val FEW_ITERATIONS = 1_000
    }
}
