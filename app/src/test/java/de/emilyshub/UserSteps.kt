package de.emilyshub

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import de.emilyshub.places.Area
import de.emilyshub.places.PlaceDraft
import de.emilyshub.reminders.RemindingStyle
import de.emilyshub.reminders.Tone
import de.emilyshub.routines.ChecklistDraftItem
import de.emilyshub.routines.Energy
import de.emilyshub.routines.FollowUps
import de.emilyshub.routines.Occurrence
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.routines.OpensTracking
import de.emilyshub.routines.Priority
import de.emilyshub.routines.Repetition
import de.emilyshub.routines.RoutineDraft
import de.emilyshub.routines.RoutineTarget
import de.emilyshub.routines.TimeWindow
import de.emilyshub.security.FakeAuthenticator
import de.emilyshub.todos.Due
import de.emilyshub.todos.Recurrence
import de.emilyshub.todos.RecurrenceEnd
import de.emilyshub.todos.TodoDraft
import de.emilyshub.todos.WakeTime
import de.emilyshub.wishes.WishDraft
import de.emilyshub.wishes.WishStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalTime

/** What a user does with the whole app, shared by the Robolectric tests that drive [MainActivity]. */
fun launchApp(): ActivityScenario<MainActivity> = ActivityScenario.launch(MainActivity::class.java)

/**
 * Answers the app's request to Android's choice of tones, which it opened last, with [picked]: a tone's address, or
 * none for "Lautlos". Returns the request, as the app made it.
 */
fun ActivityScenario<MainActivity>.pickTone(picked: Uri?): Intent {
    var request: Intent? = null
    onActivity { request = shadowOf(it).nextStartedActivityForResult.intent }
    val answer = Intent().putExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, picked)
    onActivity { shadowOf(it).receiveResult(checkNotNull(request), Activity.RESULT_OK, answer) }
    return checkNotNull(request)
}

/**
 * Answers the app's request to Android's file dialog, which it opened last, with [file]. Returns the request, as the app
 * made it.
 */
fun ActivityScenario<MainActivity>.pickFile(file: Uri): Intent {
    var request: Intent? = null
    onActivity { request = shadowOf(it).nextStartedActivityForResult.intent }
    onActivity { shadowOf(it).receiveResult(checkNotNull(request), Activity.RESULT_OK, Intent().setData(file)) }
    return checkNotNull(request)
}

/** Leaves the app the way the home button does, lets [whileAway] happen, and opens it again. */
fun ActivityScenario<*>.leaveAndReturn(whileAway: () -> Unit) {
    moveToState(Lifecycle.State.CREATED)
    whileAway()
    moveToState(Lifecycle.State.RESUMED)
}

/**
 * A routine at [times] ("07:30"), daily unless given another [repetition], with the default follow-ups, time
 * window and priority unless given others, without a [fullScreen] alarm and with a [checklist] (its [minutes] for the
 * Ablauf-Modus), [tags],
 * [places], a [goal] and a [target] only if given, set up before the test opens the app.
 */
fun TestApplication.routine(
    name: String,
    vararg times: String,
    repetition: Repetition = Repetition.Daily,
    followUps: FollowUps = FollowUps(),
    fullScreen: Boolean = false,
    window: TimeWindow = TimeWindow(),
    priority: Priority = Priority.Normal,
    checklist: List<String> = emptyList(),
    minutes: List<Int?> = emptyList(),
    tags: Set<Long> = emptySet(),
    places: Set<Long> = emptySet(),
    goal: Long? = null,
    target: RoutineTarget? = null,
    endsOn: LocalDate? = null,
    nameOnLockScreen: Boolean = false,
    tone: Tone = Tone.Standard,
    coupledWith: Set<Long> = emptySet(),
    opensTracking: OpensTracking? = null,
    energy: Energy? = null,
): Long = runBlocking {
    val draft = RoutineDraft(
        name, description = "", times.map(LocalTime::parse), repetition, followUps,
        RemindingStyle(fullScreen, nameOnLockScreen, tone), window, priority,
        checklist.mapIndexed { i, text -> ChecklistDraftItem(text = text, minutes = minutes.getOrNull(i)) }, tags, places, goal, target, endsOn,
        coupledWith, opensTracking = opensTracking, energy = energy,
    )
    routines.create(draft)
}

/** A place recognised by the WLANs named [wifis], by its GPS [area], or by both, set up before the test opens the app. */
fun TestApplication.place(name: String, vararg wifis: String, area: Area? = null): Long = runBlocking {
    val draft = PlaceDraft(name, wifis.toList())
    places.create(area?.let { draft.withCenter(it.center).copy(radius = it.radius) } ?: draft)
}

/**
 * A to-do, open and [due] whenever unless given, under a [goal] and coming again by a [recurrence] if given, set up
 * before the test opens the app.
 */
fun TestApplication.todo(
    title: String,
    due: Due = Due.None,
    priority: Priority = Priority.Normal,
    checklist: List<String> = emptyList(),
    tags: Set<Long> = emptySet(),
    places: Set<Long> = emptySet(),
    goal: Long? = null,
    recurrence: Recurrence? = null,
    end: RecurrenceEnd = RecurrenceEnd.Never,
    showsDaysBefore: Int? = null,
    fullScreen: Boolean = false,
    wake: WakeTime? = null,
    nameOnLockScreen: Boolean = false,
    description: String = "",
    tone: Tone = Tone.Standard,
    energy: Energy? = null,
): Long = runBlocking {
    val items = checklist.map { ChecklistDraftItem(text = it) }
    val draft = TodoDraft(
        title, description, due = due, priority = priority, checklist = items, tagIds = tags, placeIds = places, goalId = goal,
    )
    todos.create(
        draft.copy(
            recurrence = recurrence, end = end, showsDaysBefore = showsDaysBefore, wake = wake,
            style = RemindingStyle(fullScreen, nameOnLockScreen, tone), energy = energy,
        ),
    )
}

/** A tag, set up before the test opens the app. */
fun TestApplication.tag(name: String): Long = runBlocking { tags.create(name) }

/** A wish, open unless given another [status], under a [parent] goal if given, set up before the test opens the app. */
fun TestApplication.wish(
    title: String,
    period: String = "",
    status: WishStatus = WishStatus.Open,
    doneOn: LocalDate? = null,
    tags: Set<Long> = emptySet(),
    parent: Long? = null,
): Long = runBlocking {
    wishes.create(WishDraft(title, period = period, status = status, doneOn = doneOn, tagIds = tags, parentId = parent))
}

/** Opens the goals (SPEC.md §6): under "Sonstiges" in the bottom bar, then "Ziele" in its list. */
fun ComposeTestRule.openGoals() {
    onNode(isSelectable() and hasText("Sonstiges")).performClick()
    onNode(hasText("Ziele") and hasClickAction()).performClick()
}

/**
 * Opens [item] of the ledger's menu in its top bar (SPEC.md §13; #113): "Fixbuchungen", "Abos", "Kategorien" or
 * "Archiv".
 */
fun ComposeTestRule.openFromLedgerMenu(item: String) {
    onNodeWithContentDescription("Mehr zu „Haushaltsbuch“").performClick()
    onNode(hasText(item) and hasClickAction() and hasAnyAncestor(isPopup())).performClick()
}

/** Unfolds "Mehr Optionen" in the editor of a routine or to-do (SPEC.md §8), where all but what is needed lies. */
fun ComposeTestRule.openMoreOptions() {
    onNode(hasText("Mehr Optionen") and hasClickAction()).performScrollTo().performClick()
}

/** Unfolds "Schon vorbei" on Heute (SPEC.md §1, Drei Blöcke), where what is done, skipped, missed or dropped lies. */
fun ComposeTestRule.openPast() {
    onNode(isHeading() and hasText("Schon vorbei", substring = true)).performScrollTo().performClick()
}

/** Unfolds "Überfällig" on Heute (SPEC.md §1, Drei Blöcke), where the overdue to-dos lie. */
fun ComposeTestRule.openOverdue() {
    onNode(isHeading() and hasText("Überfällig", substring = true)).performScrollTo().performClick()
}

/** Once the prompt is up, the user puts a finger on the sensor and the app shows. */
fun ComposeTestRule.unlockWithFingerprint(authenticator: FakeAuthenticator) {
    waitForIdle()
    authenticator.succeed()
    waitForIdle()
}

/** The names of the routines of [low], [normal] and [high] priority are bolder with each, and the one of high larger. */
fun ComposeTestRule.assertNamesStandOutByPriority(low: String, normal: String, high: String) {
    val styles = listOf(low, normal, high).map { name ->
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(name, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        layouts.single().layoutInput.style
    }
    val weights = styles.map { it.fontWeight ?: FontWeight.Normal }
    assertTrue("Bolder with each priority: $weights", weights.zipWithNext().all { (lower, higher) -> lower < higher })
    val sizes = styles.map { it.fontSize.value }
    assertTrue("Larger at high priority: $sizes", sizes[0] == sizes[1] && sizes[1] < sizes[2])
}

/** The alarms set for [action] of the reminders' receiver, such as the next reminder or looking around. */
fun ShadowAlarmManager.alarmsFor(action: String): List<ShadowAlarmManager.ScheduledAlarm> =
    scheduledAlarms.filter { shadowOf(it.operation).savedIntent.action == action }

/** The routine's occurrences on [days] gone by, ended as given, at its first time, set up before the test opens the app. */
fun TestApplication.history(routineId: Long, vararg days: Pair<String, OccurrenceStatus>) = runBlocking {
    val routine = checkNotNull(routines.get(routineId))
    testDatabase.routines().insertOccurrences(
        days.map { (date, status) ->
            // One done as with the routine's energy now, as ticking it off keeps it (#184).
            val energy = routine.energy.takeIf { status == OccurrenceStatus.Done }
            Occurrence(routineId = routineId, date = LocalDate.parse(date), time = routine.times.first(), status = status, energy = energy)
        },
    )
}

/** A thought in the inbox (SPEC.md §16), captured now. */
fun TestApplication.inbox(text: String) = runBlocking { check(inbox.capture(text)) }

/** What the focused text field tells the keyboard, as Android asks for it. */
fun ActivityScenario<MainActivity>.editorInfo(compose: ComposeTestRule): EditorInfo {
    compose.waitForIdle()
    val info = EditorInfo()
    onActivity { activity ->
        val content = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as AbstractComposeView
        val owner = content.getChildAt(0)
        checkNotNull(owner.onCreateInputConnection(info)) { "No text field has the focus" }
    }
    return info
}
