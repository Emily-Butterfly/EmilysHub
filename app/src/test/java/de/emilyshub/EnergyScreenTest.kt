package de.emilyshub

import android.Manifest
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.todos.Due
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalTime

/**
 * The energy of routines and to-dos (SPEC.md §1, §2, §5; #183): set in their editors under "Mehr Optionen", added up on
 * Heute and in "Gestern nachtragen" as "Energie heute: 7", beside the budget of the settings if one is set, calmly.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp") // the Galaxy A52
class EnergyScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()
    private val today = LocalDate.parse("2026-10-23")

    @Before
    fun allowReminders() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        app.settingsDao.values["reminders-asked"] = "yes"
    }

    @Test
    fun `the energy is set in the editors under Mehr Optionen, and their row names it`() {
        app.routine("Wäsche", "13:00")
        app.todo("Einkaufen")

        launchApp().use {
            compose.onNode(hasText("Routinen") and hasClickAction()).performClick()
            compose.onNodeWithText("Wäsche").performClick()
            compose.openMoreOptions()
            compose.onNode(hasText("Mittel") and hasClickAction()).performScrollTo().performClick()
            compose.onNode(hasText("Speichern") and hasClickAction()).performClick()

            compose.onNodeWithText("Wäsche").performClick()
            moreOptions().assert(hasText("Energie: mittel"))
            compose.onNodeWithContentDescription("Zurück").performClick()

            compose.onNode(hasText("To-dos") and hasClickAction()).performClick()
            compose.onNodeWithText("Einkaufen").performClick()
            moreOptions().assert(hasText("Energie", substring = true))
            compose.openMoreOptions()
            compose.onNode(hasText("Schwer") and hasClickAction()).performScrollTo().performClick()
            compose.onNode(hasText("Speichern") and hasClickAction()).performClick()
        }
        assertEquals(listOf(Energy.Medium), runBlocking { app.routines.inUse().first() }.map { it.energy })
        assertEquals(listOf(Energy.Heavy), runBlocking { app.todos.open().first() }.map { it.todo.energy })
    }

    @Test
    fun `the lists of the routines and to-dos stay as they are`() {
        app.routine("Wäsche", "13:00", energy = Energy.Medium)
        app.todo("Einkaufen", energy = Energy.Heavy)

        launchApp().use {
            compose.onNode(hasText("Routinen") and hasClickAction()).performClick()
            compose.onNodeWithText("Wäsche").assertIsDisplayed()
            compose.onNodeWithText("mittel", substring = true).assertDoesNotExist()
            compose.onNode(hasText("To-dos") and hasClickAction()).performClick()
            compose.onNodeWithText("Einkaufen").assertIsDisplayed()
            compose.onNodeWithText("schwer", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `without an entry with energy Heute has no line for it`() {
        app.routine("Lesen", "21:00")
        app.todo("Müll", due = Due.On(today))

        launchApp().use {
            compose.onNodeWithText("Lesen").assertIsDisplayed()
            compose.onNodeWithText("Energie heute", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `Heute adds up the energy of the day, and each entry names its own in its small line`() {
        app.routine("Wäsche", "13:00", energy = Energy.Medium)
        app.routine("Lesen", "21:00")
        app.todo("Einkaufen", due = Due.On(today), energy = Energy.Heavy)
        app.todo("Anrufen", due = Due.At(today, LocalTime.of(15, 0)), energy = Energy.Light)

        launchApp().use {
            compose.onNodeWithText("Energie heute: 6").assertIsDisplayed()
            compose.onNodeWithText("13:00 · mittel").assertIsDisplayed()
            compose.onNodeWithText("To-do · schwer").assertIsDisplayed()
            compose.onNodeWithText("To-do, 15:00 · leicht").assertIsDisplayed()
            compose.onNodeWithText("21:00").assertIsDisplayed()

            // Done, it still counts.
            compose.onNodeWithText("Einkaufen").performClick()
            compose.onNodeWithText("Energie heute: 6").assertIsDisplayed()
        }
    }

    @Test
    fun `with a budget the line names it, and over it the number says so, in the same calm color`() {
        repeat(4) { app.routine("Schwer $it", "1$it:00", energy = Energy.Heavy) }
        app.settingsDao.values["energy-budget"] = "10"

        launchApp().use {
            val over = colorOf("Energie heute: 12 von 10")
            runBlocking { app.settings.setEnergyBudget(20) }
            val within = colorOf("Energie heute: 12 von 20")
            assertEquals(within, over)
            compose.onNodeWithText("Budget", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `the budget is set in the settings, from off to 1 to 30`() {
        app.routine("Wäsche", "13:00", energy = Energy.Medium)

        launchApp().use {
            compose.onNodeWithContentDescription("Einstellungen").performClick()
            val budget = compose.onNode(isToggleable() and hasText("Energie-Budget pro Tag", substring = true))
            budget.performScrollTo().performClick()
            compose.onNodeWithText("10").performScrollTo().assertIsDisplayed()
            compose.onNode(hasContentDescription("Budget größer")).performScrollTo().performClick()
            compose.onNodeWithText("11").assertIsDisplayed()
        }
        assertEquals("11", app.settingsDao.values["energy-budget"])
        assertEquals(11, app.settings.current?.energyBudget)

        launchApp().use {
            compose.onNodeWithText("Energie heute: 2 von 11").assertIsDisplayed()
            runBlocking { app.settings.setEnergyBudget(null) }
            compose.onNodeWithText("Energie heute: 2").assertIsDisplayed()
        }
        assertEquals("off", app.settingsDao.values["energy-budget"])
    }

    @Test
    fun `Gestern nachtragen names the energy of the day before, without what was skipped`() {
        val laundry = app.routine("Wäsche", "13:00", energy = Energy.Heavy)
        val shopping = app.routine("Einkaufen", "15:00", energy = Energy.Medium)
        app.history(laundry, "2026-10-22" to OccurrenceStatus.Done)
        app.history(shopping, "2026-10-22" to OccurrenceStatus.Skipped)
        app.settingsDao.values["energy-budget"] = "5"

        launchApp().use {
            compose.onNodeWithText("‹ Gestern").performClick()
            compose.onNodeWithText("Energie gestern: 3 von 5").assertIsDisplayed()
        }
    }

    private fun moreOptions() = compose.onNode(hasText("Mehr Optionen") and hasClickAction())

    /** The color the text [text] is drawn in. */
    private fun colorOf(text: String): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.style.color
    }
}
