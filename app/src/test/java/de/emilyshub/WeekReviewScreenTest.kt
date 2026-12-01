package de.emilyshub

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus.Done
import de.emilyshub.routines.OccurrenceStatus.Missed
import de.emilyshub.todos.Due
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.LocalDate

/**
 * The Wochenrückblick (SPEC.md §1, §8; #170): "Deine Woche" on Heute from Sunday 16:00 to the end of Monday, the review
 * it opens, and the weeks before in the statistics.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp")
class WeekReviewScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()

    @Before
    fun allowReminders() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.settingsDao.values["reminders-asked"] = "yes"
    }

    @Test
    fun `Deine Woche shows on Heute from Sunday 16_00 and is gone on Tuesday`() {
        app.routine("Yoga", "07:30")

        app.clock.now = Instant.parse("2026-10-25T14:59:00Z") // Sunday, 15:59 in Berlin
        launchApp().use { compose.onNodeWithText("Deine Woche").assertDoesNotExist() }

        app.clock.now = Instant.parse("2026-10-25T15:00:00Z") // Sunday, 16:00
        launchApp().use { compose.onNodeWithText("Deine Woche").assertIsDisplayed() }

        app.clock.now = Instant.parse("2026-10-26T22:30:00Z") // Monday, 23:30
        launchApp().use { compose.onNodeWithText("Deine Woche").assertIsDisplayed() }

        app.clock.now = Instant.parse("2026-10-26T23:00:00Z") // Tuesday, 00:00
        launchApp().use { compose.onNodeWithText("Deine Woche").assertDoesNotExist() }
    }

    @Test
    fun `tapped, it opens the review of the week that ends, with what was done and what comes, and nothing empty`() {
        val yoga = app.routine("Yoga", "07:30")
        app.history(yoga, "2026-10-19" to Done, "2026-10-20" to Done, "2026-10-21" to Missed)
        app.todo("Reifen wechseln", due = Due.On(LocalDate.parse("2026-10-28")))
        app.clock.now = Instant.parse("2026-10-25T15:30:00Z") // Sunday, 16:30

        launchApp().use {
            compose.onNodeWithText("Deine Woche").performClick()

            compose.onNode(isHeading() and hasText("Wochenrückblick")).assertIsDisplayed()
            compose.onNodeWithText("Mo. 19. Okt. – So. 25. Okt.").assertIsDisplayed()
            compose.onNodeWithText("Diese Woche").assertIsDisplayed()
            // Done on Monday and Tuesday; missed the other days since.
            compose.onNodeWithText("Routinen: 2 von", substring = true).assertExists()
            compose.onNodeWithText("Nächste Woche").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("1 To-do fällig").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("· Reifen wechseln").performScrollTo().assertIsDisplayed()
            // Nothing for what was not there: no expenses, no goals, no "0".
            compose.onNodeWithText("Ausgaben", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Ziel", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Energie", substring = true).assertDoesNotExist()
            compose.onNodeWithText(" 0 ", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `with energy done in the week, it says Energie erledigt among the numbers`() {
        val yoga = app.routine("Yoga", "07:30", energy = Energy.Medium)
        app.history(yoga, "2026-10-19" to Done, "2026-10-20" to Done, "2026-10-21" to Missed)
        app.clock.now = Instant.parse("2026-10-25T15:30:00Z") // Sunday, 16:30
        runBlocking { app.todos.markDone(app.todo("Rezept abholen", energy = Energy.Light)) }

        launchApp().use {
            compose.onNodeWithText("Deine Woche").performClick()

            // Yoga 2 + 2, Rezept abholen 1.
            compose.onNodeWithText("Energie erledigt: 5").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `in the statistics, the review goes back week by week, and not past the week it is`() {
        app.routine("Yoga", "07:30")

        launchApp().use {
            compose.onNode(hasText("Routinen") and hasClickAction()).performClick()
            compose.onNodeWithText("Statistik").performScrollTo().performClick()
            compose.onNode(hasText("Wochenrückblick") and hasClickAction()).performClick()

            compose.onNodeWithText("Mo. 19. Okt. – So. 25. Okt.").assertIsDisplayed()
            compose.onNodeWithContentDescription("Woche danach").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Woche davor").performClick()
            compose.onNodeWithText("Mo. 12. Okt. – So. 18. Okt.").assertIsDisplayed()
            compose.onNodeWithText("In dieser Woche steht hier nichts.").assertIsDisplayed()
            compose.onNodeWithContentDescription("Woche danach").performClick()
            compose.onNodeWithText("Mo. 19. Okt. – So. 25. Okt.").assertIsDisplayed()
        }
    }
}
