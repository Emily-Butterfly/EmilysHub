package de.emilyshub

import de.emilyshub.backup.Backups
import de.emilyshub.backup.DataRescue
import de.emilyshub.backup.NightlyBackups
import de.emilyshub.data.AppSettings
import de.emilyshub.data.HubData
import de.emilyshub.doku.Appointments
import de.emilyshub.doku.Assessments
import de.emilyshub.doku.Doku
import de.emilyshub.doku.Measurements
import de.emilyshub.doku.Patients
import de.emilyshub.doku.TestCatalog
import de.emilyshub.inbox.Inbox
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.Languages
import de.emilyshub.languages.LessonFiles
import de.emilyshub.ledger.Ledger
import de.emilyshub.ledger.Subscriptions
import de.emilyshub.notes.Notes
import de.emilyshub.places.CurrentLocation
import de.emilyshub.places.CurrentWifi
import de.emilyshub.places.Places
import de.emilyshub.reminders.Reminders
import de.emilyshub.reminders.RunToOpen
import de.emilyshub.reminders.ToneCollection
import de.emilyshub.routines.RoutineRuns
import de.emilyshub.routines.Routines
import de.emilyshub.search.Search
import de.emilyshub.security.AppLock
import de.emilyshub.security.DeviceAuthenticator
import de.emilyshub.speech.Speech
import de.emilyshub.tags.Tags
import de.emilyshub.stats.WeekReviews
import de.emilyshub.today.Heute
import de.emilyshub.todos.Todos
import de.emilyshub.tracking.Tracking
import de.emilyshub.tracking.TrackingModules
import de.emilyshub.warum.BoardExport
import de.emilyshub.warum.Reasons
import de.emilyshub.warum.SafetyPlan
import de.emilyshub.wishes.Wishes

/**
 * What the screens work with: the modules they show and change, and what of the device they ask. The composition root
 * ([EmilysHubApplication]) is it, and the UI takes it whole, so that a module reaches the screen that needs it without
 * being passed down through each layer above.
 */
interface Hub {
    /** The app's data as they lie on the phone: whether they open, and what was laid aside (#100). */
    val data: HubData

    /** The ways out while the data cannot be opened (#100). */
    val rescue: DataRescue
    val settings: AppSettings
    val appLock: AppLock
    val authenticator: DeviceAuthenticator
    val routines: Routines
    val todos: Todos
    val wishes: Wishes
    val notes: Notes
    val tags: Tags

    /** The Eingang, thoughts captured to be sorted in later (SPEC.md §16). */
    val inbox: Inbox

    /** Mein Warum: the Gründe, to look at in hard moments (SPEC.md §18). */
    val reasons: Reasons

    /** Mein Warum's plan for hard moments (SPEC.md §18). */
    val safetyPlan: SafetyPlan

    /** Mein Warum as images, the only copy of it outside its encryption (SPEC.md §18). */
    val boardExport: BoardExport
    val places: Places
    val wifi: CurrentWifi
    val location: CurrentLocation
    val backups: Backups
    val nightlyBackups: NightlyBackups
    val search: Search
    val ledger: Ledger

    /** The Abos of the household book (SPEC.md §13). */
    val subscriptions: Subscriptions

    /** Sprachen: languages, teachers and the lessons held (SPEC.md §15). */
    val languages: Languages

    /** The Vokabeltrainer of Sprachen: cards planned by FSRS-6 (SPEC.md §15). */
    val flashcards: Flashcards

    /** Lernen under Sonstiges: non-language subjects with Teilfragen planned by FSRS-6 (ADR 0005; #197). */
    val learning: de.emilyshub.learning.Learning

    /** Injectable randomness seam for learning-core generators and shuffling (#196, #208). */
    val learningRandom: de.emilyshub.learningcore.LearningRandom

    /** The phone's speech output, its voices without network only, which reads cards aloud (SPEC.md §15; #157). */
    val speech: Speech

    /** What is imported into the lessons: text into their notes, photos and PDFs as attachments (SPEC.md §15). */
    val lessonFiles: LessonFiles
    val toneCollection: ToneCollection
    val day: Day
    /** The Wochenrückblick of any week (SPEC.md §1, §8; #170). */
    val weekReviews: WeekReviews

    val heute: Heute

    /** The Ablauf-Modus: a routine's checklist, step by step (SPEC.md §2). */
    val runs: RoutineRuns

    /** The Doku (SPEC.md §14), with its own lock. */
    val doku: Doku

    /** The Doku's patients, read and written only while it is open. */
    val patients: Patients

    /** The patients' appointments and the appointment template, as [patients]. */
    val appointments: Appointments

    /** The Doku's tests, set up once for all patients, as [patients]. */
    val tests: TestCatalog

    /** The measurements of the tests at the appointments, as [patients]. */
    val measurements: Measurements

    /** The built-in forms filled in at the appointments, as [patients]. */
    val assessments: Assessments

    /** Tracking (SPEC.md §17), with its own lock, apart from the Doku's. */
    val tracking: Tracking

    /** What Tracking's pages read and write, each only while it is open. */
    val trackingModules: TrackingModules

    /** A reminder to try, from "Funktioniert alles?" (SPEC.md §11). */
    fun probe()

    /**
     * "Starten" on the reminder of the occurrence [occurrenceId] (#103), answered as [Reminders.answer] has it: the run to
     * open, or none once it is answered otherwise.
     */
    suspend fun startFromReminder(occurrenceId: Long): RunToOpen?
}
