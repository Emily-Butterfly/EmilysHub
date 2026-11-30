package de.emilyshub

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.routines.OpensTracking
import de.emilyshub.tracking.TrackingDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate

/**
 * A routine that opens an entry of Tracking (SPEC.md §2, §17; #169): "Eintragen" in its menu on Heute and its reminder
 * tapped open the day's entry behind Tracking's lock; saved, the routine is done and Heute back, left, it stays open.
 * The test clock stands at Friday, 23 October 2026, 07:00 in Berlin. Made-up values only.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp")
class TrackFromRoutineTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()

    @Before
    fun allowReminders() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.settingsDao.values["reminders-asked"] = "yes"
    }

    @After
    fun closeDatabase() {
        app.tracking.lock()
        app.deleteDatabase(TrackingDatabase.NAME)
    }

    @Test
    fun `Eintragen on Heute sets Tracking up first, then the morning entry saved does the routine and leads back`() {
        app.routine("Morgens messen", "08:00", opensTracking = OpensTracking.Morning)

        launchApp().use {
            menuOf("Morgens messen")
            item("Eintragen").performClick()
            compose.setUpTracking()

            compose.field("Ruhepuls im Liegen (/min)").performTextInput("64")
            compose.done()

            assertEquals(listOf(OccurrenceStatus.Done), statuses())
            compose.onNode(isSelectable() and isSelected() and hasText("Heute")).assertIsDisplayed()
        }
        // Saved as the page closed, before Tracking locked, as it does once its tab is left.
        val saved = runBlocking {
            app.tracking.unlockWithPassword(TRACKING_PASSWORD)
            app.trackingModules.entries.morning(FRIDAY)
        }
        assertEquals(64, saved?.entry?.restingPulse)
    }

    @Test
    fun `behind Tracking's lock the evening entry opens, and left without Fertig the routine stays open`() {
        trackingSetUpAndLocked()
        app.routine("Abendeintrag", "20:00", opensTracking = OpensTracking.Evening)

        launchApp().use {
            menuOf("Abendeintrag")
            item("Eintragen").performClick()
            compose.unlockTracking()

            compose.field("Notiz (Markdown)").performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("Zurück").performClick()

            assertEquals(listOf(OccurrenceStatus.Open), statuses())
            compose.onNode(isSelectable() and isSelected() and hasText("Heute")).assertIsDisplayed()
        }
    }

    @Test
    fun `its reminder tapped opens the entry too, and one of a routine without leads to Heute`() {
        trackingSetUpAndLocked()
        app.routine("Abendeintrag", "20:00", opensTracking = OpensTracking.Evening)
        val occurrence = runBlocking { app.routines.dueOn(FRIDAY).first().single().occurrenceId }

        ActivityScenario.launch<MainActivity>(MainActivity.trackFromReminder(app, occurrence)).use {
            compose.unlockTracking()
            compose.done()
        }

        assertEquals(listOf(OccurrenceStatus.Done), statuses())
        assertNull(runBlocking { app.routines.tracking(occurrence) })
    }

    @Test
    fun `the editor offers Oeffnet in Tracking under Mehr Optionen, nothing by default`() {
        val id = app.routine("Abends", "20:00")

        launchApp().use {
            menuOf("Abends")
            item("Öffnen").performClick()
            compose.openMoreOptions()
            compose.onNode(hasText("Abendeintrag") and hasClickAction()).performScrollTo().performClick()
            compose.onNodeWithText("Speichern").performClick()
        }

        assertEquals(OpensTracking.Evening, runBlocking { app.routines.get(id) }?.opensTracking)
    }

    private fun trackingSetUpAndLocked() {
        runBlocking {
            app.tracking.load()
            app.tracking.setUp(TRACKING_PASSWORD)
        }
        app.tracking.lock()
    }

    private fun menuOf(name: String) = compose.onNodeWithContentDescription("Mehr zu „$name“").performClick()

    private fun item(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isPopup()))

    private fun statuses() = runBlocking { app.routines.dueOn(FRIDAY).first().map { it.status } }

    private companion object {
        val FRIDAY: LocalDate = LocalDate.parse("2026-10-23")
    }
}
