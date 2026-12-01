package de.emilyshub

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.routines.Energy
import de.emilyshub.routines.OccurrenceStatus
import de.emilyshub.todos.Due
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
 * The Schontag on Heute and in "Gestern nachtragen" (SPEC.md §1; #168): set with a tap and taken back, the to-dos of the
 * day asked about; and "Auch am Schontag" in the routine's editor.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp")
class RestDayScreenTest {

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
    fun `Schontag in the header lets the routines rest, says so, and is taken back`() {
        app.routine("Joggen", "18:00")

        launchApp().use {
            compose.onNodeWithText("Schontag").performClick()

            compose.onNodeWithText("Heute ist ein Schontag. Routinen ruhen, keine Serie bricht.").assertIsDisplayed()
            compose.onNodeWithText("Fr., 23. Okt. · Schontag").assertIsDisplayed()
            assertEquals(listOf(OccurrenceStatus.Rested), statuses(FRIDAY))
            compose.onNodeWithText("1 ruhen", substring = true).assertIsDisplayed()

            compose.onNodeWithText("Zurücknehmen").performClick()

            assertEquals(listOf(OccurrenceStatus.Open), statuses(FRIDAY))
            compose.onNodeWithText("Schontag").assertIsDisplayed()
        }
    }

    @Test
    fun `with to-dos of today, a dialog asks which go to tomorrow, none ticked first, and the rest stays`() {
        val doctor = app.todo("Arzt", due = Due.At(FRIDAY, LocalTime.of(9, 0)))
        val bin = app.todo("Müll", due = Due.On(FRIDAY))
        val overdue = app.todo("Steuer", due = Due.On(FRIDAY.minusDays(3)))

        launchApp().use {
            compose.onNodeWithText("Schontag").performClick()

            dialogRow("Arzt").assertIsDisplayed()
            dialogRow("Müll").assertIsDisplayed()
            compose.onNode(hasText("Steuer") and hasAnyAncestor(isDialog())).assertDoesNotExist()
            dialogRow("Arzt").performClick()
            dialogRow("Arzt").assertIsOn()
            compose.onNode(hasText("Auf morgen") and hasAnyAncestor(isDialog())).performClick()

            compose.onNodeWithText("1 auf morgen verschoben", substring = true).assertIsDisplayed()
            assertEquals(Due.At(FRIDAY.plusDays(1), LocalTime.of(9, 0)), due(doctor))
            assertEquals(Due.On(FRIDAY), due(bin))
            assertEquals(Due.On(FRIDAY.minusDays(3)), due(overdue))

            compose.onNodeWithText("Rückgängig").performClick()
            assertEquals(Due.At(FRIDAY, LocalTime.of(9, 0)), due(doctor))
        }
    }

    @Test
    fun `in the dialog each to-do names its energy, the heaviest first, those without after, none ticked`() {
        app.todo("Post", due = Due.On(FRIDAY))
        app.todo("Rezept abholen", due = Due.On(FRIDAY), energy = Energy.Medium)
        app.todo("Umzugskisten", due = Due.On(FRIDAY), energy = Energy.Heavy)

        launchApp().use {
            compose.onNodeWithText("Schontag").performClick()

            val rows = listOf("Umzugskisten · schwer", "Rezept abholen · mittel", "Post")
            rows.forEach { dialogRow(it).assertIsDisplayed().assertIsOff() }
            val tops = rows.map { dialogRow(it).fetchSemanticsNode().boundsInRoot.top }
            assertEquals(tops.sorted(), tops)
        }
    }

    @Test
    fun `yesterday can be a Schontag too, without a dialog`() {
        app.todo("Müll", due = Due.On(FRIDAY.minusDays(1)))

        launchApp().use {
            compose.onNodeWithText("‹ Gestern").performClick()
            compose.onNodeWithText("Schontag").performClick()

            compose.onNode(hasAnyAncestor(isDialog())).assertDoesNotExist()
            assertTrue(runBlocking { app.routines.isRestDay(FRIDAY.minusDays(1)).first() })
            compose.onNodeWithText("Zurücknehmen").performClick()
            assertFalse(runBlocking { app.routines.isRestDay(FRIDAY.minusDays(1)).first() })
        }
    }

    @Test
    fun `Auch am Schontag is under Mehr Optionen in the editor, off by default`() {
        val id = app.routine("Medikamente", "09:00")

        launchApp().use {
            compose.onNodeWithContentDescription("Mehr zu „Medikamente“").performClick()
            compose.onNode(hasText("Öffnen") and hasAnyAncestor(isPopup())).performClick()
            compose.openMoreOptions()
            compose.onNode(isToggleable() and hasText("Auch am Schontag")).performScrollTo().performClick()
            compose.onNodeWithText("Speichern").performClick()
        }

        assertTrue(runBlocking { app.routines.get(id) }!!.onRestDays)
    }

    private fun dialogRow(name: String) = compose.onNode(isToggleable() and hasText(name) and hasAnyAncestor(isDialog()))

    private fun statuses(date: LocalDate) = runBlocking { app.routines.dueOn(date).first().map { it.status } }

    private fun due(id: Long) = runBlocking { app.todos.get(id) }?.due

    private companion object {
        val FRIDAY: LocalDate = LocalDate.parse("2026-10-23")
    }
}
