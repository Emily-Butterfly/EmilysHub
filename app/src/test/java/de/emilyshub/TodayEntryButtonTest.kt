package de.emilyshub

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OpensTracking
import de.emilyshub.tracking.TrackingDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The big button at the top of Heute (SPEC.md §1, §17; #189): "Morgeneintrag" in the morning, "Abendeintrag" in the
 * evening, none otherwise; it opens the day's entry behind Tracking's lock, and once saved through it or through a
 * routine it is gone until the next window. The test clock stands at Friday, 23 October 2026, 07:00 in Berlin. Made-up
 * values only.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp")
class TodayEntryButtonTest {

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
    fun `Morgeneintrag opens the morning entry behind Tracking's lock, and saved, it is gone and Heute back`() {
        trackingSetUpAndLocked()

        launchApp().use {
            button("Morgeneintrag").assertIsDisplayed().performClick()
            compose.unlockTracking()
            compose.field("Ruhepuls im Liegen (/min)").performTextInput("64")
            compose.done()

            heuteTab().assertIsDisplayed()
            noButton()
        }
        // Heute knows only that it was saved, on the device.
        assertEquals("2026-10-23", app.settingsDao.values["saved-morning-entry"])
        assertNull(app.settingsDao.values["saved-evening-entry"])
        val saved = runBlocking {
            app.tracking.unlockWithPassword(TRACKING_PASSWORD)
            app.trackingModules.entries.morning(FRIDAY)
        }
        assertEquals(64, saved?.entry?.restingPulse)
    }

    @Test
    fun `the button sits right under the line with the date and the day's stand, before the energy of the day`() {
        app.routine("Wäsche", "10:00", energy = Energy.Heavy)

        launchApp().use {
            val header = compose.onNodeWithText("Fr., 23. Okt.", substring = true).getUnclippedBoundsInRoot()
            val entry = button("Morgeneintrag").getUnclippedBoundsInRoot()
            val energy = compose.onNodeWithText("Energie heute: 3").getUnclippedBoundsInRoot()

            assertTrue("under the header: $header, $entry", entry.top >= header.bottom)
            assertTrue("before the energy of the day: $entry, $energy", entry.bottom <= energy.top)
        }
    }

    @Test
    fun `back from the entry leads to Heute, and the button stays`() {
        trackingSetUpAndLocked()

        launchApp().use {
            button("Morgeneintrag").performClick()
            compose.unlockTracking()
            compose.onNodeWithContentDescription("Zurück").performClick()

            heuteTab().assertIsDisplayed()
            button("Morgeneintrag").assertIsDisplayed()
        }
    }

    @Test
    fun `Abendeintrag in the evening, none at noon, and it comes and goes as the time crosses an edge while Heute shows`() {
        at("12:00")
        launchApp().use {
            noButton()

            at("20:00:01")
            compose.mainClock.advanceTimeBy(A_MINUTE)
            button("Abendeintrag").assertIsDisplayed()
        }

        at("09:59:30")
        launchApp().use {
            button("Morgeneintrag").assertIsDisplayed()

            at("10:00:01")
            compose.mainClock.advanceTimeBy(A_MINUTE)
            noButton()
        }
    }

    @Test
    fun `saved through a routine's Eintragen on Heute, the button goes too`() {
        app.routine("Morgens messen", "08:00", opensTracking = OpensTracking.Morning)

        launchApp().use {
            compose.onNodeWithContentDescription("Mehr zu „Morgens messen“").performClick()
            compose.onNode(hasText("Eintragen") and hasAnyAncestor(isPopup())).performClick()
            compose.setUpTracking()
            compose.field("Ruhepuls im Liegen (/min)").performTextInput("64")
            compose.done()

            heuteTab().assertIsDisplayed()
            noButton()
        }
    }

    @Test
    fun `an entry made right in Tracking is not known to Heute, so the button stays`() {
        launchApp().use {
            compose.openTracking()
            compose.setUpTracking()
            compose.onNode(hasText("Morgeneintrag") and hasClickAction()).performScrollTo().performClick()
            compose.field("Ruhepuls im Liegen (/min)").performTextInput("64")
            compose.done()

            compose.onNode(isSelectable() and hasText("Heute")).performClick()
            button("Morgeneintrag").assertIsDisplayed()
        }
        assertNull(app.settingsDao.values["saved-morning-entry"])
    }

    @Test
    fun `on a Schontag too, but not when catching up on yesterday`() {
        launchApp().use {
            compose.onNodeWithText("Schontag").performClick()
            button("Morgeneintrag").assertIsDisplayed()

            compose.onNodeWithText("‹ Gestern").performClick()
            noButton()
        }
    }

    private fun trackingSetUpAndLocked() {
        runBlocking {
            app.tracking.load()
            app.tracking.setUp(TRACKING_PASSWORD)
        }
        app.tracking.lock()
    }

    /** The clock at [time] on Friday, in Berlin. */
    private fun at(time: String) {
        app.clock.now = LocalDateTime.parse("2026-10-23T$time").atZone(app.clock.timeZone).toInstant()
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun noButton() {
        compose.onNodeWithText("Morgeneintrag").assertDoesNotExist()
        compose.onNodeWithText("Abendeintrag").assertDoesNotExist()
    }

    private fun heuteTab() = compose.onNode(isSelectable() and isSelected() and hasText("Heute"))

    private companion object {
        val FRIDAY: LocalDate = LocalDate.parse("2026-10-23")

        /** Long enough for Heute to look at the clock again. */
        const val A_MINUTE = 61_000L
    }
}
