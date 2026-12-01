package de.emilyshub.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.emilyshub.reminders.DefaultTones
import de.emilyshub.reminders.Tone
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OpensTracking
import de.emilyshub.stats.StreakRule
import de.emilyshub.today.SavedEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.coroutines.CoroutineContext

/** The in-app design choice (SPEC.md §1): follow the system, or always light (Flieder) or dark (Lila). */
enum class Design(val stored: String) { System("system"), Light("light"), Dark("dark") }

/**
 * [remindersAsked]: whether the permissions reminders need were asked for already, which happens once.
 * [lookAroundEnabled]: whether the app looks around every 30 minutes while a to-do waits for a place, so that arriving
 * there is noticed without a WLAN too; on unless turned off. [tones]: the default tones of alarms and notifications.
 * [captureInNotifications]: whether "Gedanke festhalten" stands in the notifications (SPEC.md §16); off unless turned on.
 */
data class Settings(
    val design: Design,
    val appLockEnabled: Boolean,
    val remindersAsked: Boolean,
    val lookAroundEnabled: Boolean,
    val tones: DefaultTones = DefaultTones(),
    val captureInNotifications: Boolean = false,
    /** From when a day counts for the overall streak (SPEC.md §8; #109), on this device only. */
    val streakRule: StreakRule = StreakRule.DEFAULT,
    /**
     * "Energie-Budget pro Tag" (SPEC.md §1; #183): what a day may ask of energy, 1 to 30 ([Energy.BUDGETS]), for Heute to
     * name beside what it asks; none: off. On this device only.
     */
    val energyBudget: Int? = null,
    /**
     * Which morning and evening entries of Tracking were saved through the app (SPEC.md §1; #189), for Heute's big button
     * to go; on this device only.
     */
    val savedEntries: SavedEntries = SavedEntries(),
)

/**
 * The settings every screen depends on, read from the encrypted database and then kept in memory.
 *
 * [dao] is only called on [io], since the first call opens the database. Stored values are
 * checked strictly: anything unknown counts as the default, and for the app lock that is "on".
 * After looking around is turned on or off, [onLookAroundChange] runs, for the reminders to follow, and after a default
 * tone changes, [onTonesChange], for the reminders' channels to follow; after "Gedanke festhalten" is turned on or off,
 * [onCaptureChange], for its notification to follow.
 */
class AppSettings(
    private val dao: () -> SettingsDao,
    private val io: CoroutineContext = Dispatchers.IO,
    private val onLookAroundChange: suspend () -> Unit = {},
    private val onTonesChange: suspend () -> Unit = {},
    private val onCaptureChange: suspend () -> Unit = {},
) {
    /** Compose state: null until [load] has finished. */
    var current: Settings? by mutableStateOf(null)
        private set

    suspend fun load(): Settings {
        val stored = withContext(io) {
            listOf(DESIGN, APP_LOCK, REMINDERS_ASKED, LOOK_AROUND, CAPTURE, STREAK_RULE, ENERGY_BUDGET, SAVED_MORNING, SAVED_EVENING).map { dao().get(it) }
        }
        val (design, appLock, remindersAsked, lookAround, capture) = stored
        val streakRule = stored[STORED_STREAK_RULE]
        val energyBudget = stored[STORED_ENERGY_BUDGET]
        return Settings(
            design = Design.entries.firstOrNull { it.stored == design } ?: Design.System,
            appLockEnabled = isOn(appLock),
            remindersAsked = remindersAsked == YES,
            lookAroundEnabled = isOn(lookAround),
            tones = defaultTones(),
            captureInNotifications = capture == ON,
            streakRule = StreakRule.of(streakRule),
            energyBudget = energyBudget?.toIntOrNull()?.takeIf { it in Energy.BUDGETS },
            savedEntries = SavedEntries(morning = dayOf(stored[STORED_SAVED_MORNING]), evening = dayOf(stored[STORED_SAVED_EVENING])),
        ).also { current = it }
    }

    suspend fun setDesign(design: Design) =
        save(DESIGN, design.stored) { it.copy(design = design) }

    suspend fun setAppLockEnabled(enabled: Boolean) =
        save(APP_LOCK, if (enabled) ON else OFF) { it.copy(appLockEnabled = enabled) }

    suspend fun setRemindersAsked() =
        save(REMINDERS_ASKED, YES) { it.copy(remindersAsked = true) }

    suspend fun setLookAroundEnabled(enabled: Boolean) =
        save(LOOK_AROUND, if (enabled) ON else OFF, then = onLookAroundChange) { it.copy(lookAroundEnabled = enabled) }

    /** From when a day counts for the overall streak (SPEC.md §8; #109), on this device only: not in the backups. */
    suspend fun setStreakRule(rule: StreakRule) = save(STREAK_RULE, rule.stored) { it.copy(streakRule = rule) }

    /**
     * What a day may ask of energy (SPEC.md §1; #183), one of [Energy.BUDGETS], or none to turn it off; on this device
     * only: not in the backups.
     */
    suspend fun setEnergyBudget(budget: Int?) {
        require(budget == null || budget in Energy.BUDGETS) { "An energy budget is 1 to 30, or none" }
        save(ENERGY_BUDGET, budget?.toString() ?: OFF) { it.copy(energyBudget = budget) }
    }

    /**
     * That the entry [opens] of Tracking for [day] was saved through the app (SPEC.md §1; #189), for Heute's big button to
     * go; nothing of the entry itself. On this device only: not in the backups.
     */
    suspend fun setEntrySaved(opens: OpensTracking, day: LocalDate) {
        val name = when (opens) {
            OpensTracking.Morning -> SAVED_MORNING
            OpensTracking.Evening -> SAVED_EVENING
        }
        save(name, day.toString()) { it.copy(savedEntries = it.savedEntries.saved(opens, day)) }
    }

    /** "Gedanke festhalten" in the notifications (SPEC.md §16), on this device only. */
    suspend fun setCaptureInNotifications(enabled: Boolean) =
        save(CAPTURE, if (enabled) ON else OFF, then = onCaptureChange) { it.copy(captureInNotifications = enabled) }

    /** Whether "Gedanke festhalten" is on, read anew from the database: asked while the app may be closed. */
    suspend fun mayCaptureInNotifications(): Boolean = withContext(io) { dao().get(CAPTURE) } == ON

    /** The default tone of full-screen alarms (SPEC.md §3), for those without one of their own. */
    suspend fun setAlarmTone(tone: Tone) =
        save(ALARM_TONE, tone.stored, then = onTonesChange) { it.copy(tones = it.tones.copy(alarm = tone)) }

    /** The default tone of notifications (SPEC.md §3), for those without one of their own. */
    suspend fun setNotificationTone(tone: Tone) =
        save(NOTIFICATION_TONE, tone.stored, then = onTonesChange) { it.copy(tones = it.tones.copy(notification = tone)) }

    /** The default tones, read anew from the database: the reminders ask while the app may be closed. */
    suspend fun defaultTones(): DefaultTones = withContext(io) {
        DefaultTones(alarm = Tone.of(dao().get(ALARM_TONE)), notification = Tone.of(dao().get(NOTIFICATION_TONE)))
    }

    /** Whether the app may look around, read anew from the database: the reminders ask while the app may be closed. */
    suspend fun mayLookAround(): Boolean = isOn(withContext(io) { dao().get(LOOK_AROUND) })

    /** The day [stored], none if it is none or unknown. */
    private fun dayOf(stored: String?): LocalDate? =
        try {
            stored?.let(LocalDate::parse)
        } catch (_: DateTimeParseException) {
            null
        }

    /** On unless stored as off, as for the app lock and looking around. */
    private fun isOn(stored: String?) = stored != OFF

    /**
     * Writes first and only then shows the change, applied to whatever is current by then, and does what follows it
     * ([then]); all of it to its end, though the screen that asked is gone meanwhile, as when the app locks.
     */
    private suspend fun save(name: String, value: String, then: suspend () -> Unit = {}, change: (Settings) -> Settings) =
        withContext(NonCancellable) {
            checkNotNull(current) { "Settings can only change after load()" }
            withContext(io) { dao().put(Setting(name, value)) }
            current = current?.let(change)
            then()
        }

    private companion object {
        const val DESIGN = "design"
        const val APP_LOCK = "app-lock"
        const val ON = "on"
        const val OFF = "off"
        const val REMINDERS_ASKED = "reminders-asked"
        const val LOOK_AROUND = "look-around"
        const val YES = "yes"
        const val ALARM_TONE = "alarm-tone"
        const val NOTIFICATION_TONE = "notification-tone"
        const val CAPTURE = "capture-notification"
        const val STREAK_RULE = "streak-rule"
        const val ENERGY_BUDGET = "energy-budget"
        const val SAVED_MORNING = "saved-morning-entry"
        const val SAVED_EVENING = "saved-evening-entry"

        /** Where the rule of the overall streak is among what [load] reads, past the five it takes apart. */
        const val STORED_STREAK_RULE = 5

        /** Where the energy budget is among what [load] reads, after the rule of the overall streak. */
        const val STORED_ENERGY_BUDGET = 6

        /** Where the days of the entries saved through the app are among what [load] reads (#189). */
        const val STORED_SAVED_MORNING = 7
        const val STORED_SAVED_EVENING = 8
    }
}
