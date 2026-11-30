package de.emilyshub

import android.Manifest
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.warum.PlanSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Mein Plan, the plan for hard moments in Mein Warum (SPEC.md §18; #177): empty at first with what it is for, written
 * section by section, looked at without the empty and hidden sections, and edited.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp") // the Galaxy A52
class SafetyPlanScreenTest {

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
    fun `the plan opens empty from the menu of Mein Warum, saying what it is for, with nothing of the app's in it`() {
        launchApp().use {
            openPlan()
            compose.onNode(isHeading() and hasText("Mein Plan")).assertIsDisplayed()
            compose.onNodeWithText(
                "Hier schreibst du in eigenen Worten auf, was dir in einem schweren Moment hilft, eins nach dem anderen.",
            ).assertIsDisplayed()
            compose.onNodeWithText("Fachliche Hilfe").assertDoesNotExist()

            // Edited, the six sections, empty; their order is the plan's (SafetyPlanTest).
            compose.onNode(hasText("Plan schreiben") and hasClickAction()).performClick()
            listOf(
                "Woran ich merke, dass es schwer wird", "Was ich selbst tun kann", "Menschen und Orte, die mich ablenken",
                "Menschen, die ich um Hilfe bitten kann", "Fachliche Hilfe", "Was mich sicherer macht",
            ).forEach { heading -> compose.onNode(isHeading() and hasText(heading)).performScrollTo().assertIsDisplayed() }
        }
        assertTrue(runBlocking { app.safetyPlan.parts().first() }.all { it.entries.isEmpty() })
    }

    @Test
    fun `entries are written, and looked at the plan shows only the sections with them`() {
        launchApp().use {
            openPlan()
            compose.onNode(hasText("Plan schreiben") and hasClickAction()).performClick()
            add("Was ich selbst tun kann", "Kalt duschen")
            add("Was ich selbst tun kann", "Um den Block gehen")
            add("Menschen, die ich um Hilfe bitten kann", "Lina anrufen")
            compose.onNodeWithContentDescription("Fertig").performClick()

            compose.onNode(isHeading() and hasText("Was ich selbst tun kann")).assertIsDisplayed()
            compose.onNodeWithText("Kalt duschen").assertIsDisplayed()
            compose.onNodeWithText("Lina anrufen").assertIsDisplayed()
            compose.onNodeWithText("Woran ich merke, dass es schwer wird").assertDoesNotExist()
            compose.onNodeWithText("Fachliche Hilfe").assertDoesNotExist()
            compose.onNodeWithContentDescription("Eintrag hinzufügen zu „Fachliche Hilfe“").assertDoesNotExist()
        }
        assertEquals(listOf("Kalt duschen", "Um den Block gehen"), texts(PlanSection.Coping))
    }

    @Test
    fun `an empty entry is not saved`() {
        launchApp().use {
            openPlan()
            compose.onNode(hasText("Plan schreiben") and hasClickAction()).performClick()
            compose.onNodeWithContentDescription("Eintrag hinzufügen zu „Fachliche Hilfe“").performScrollTo().performClick()
            save()
            compose.onNodeWithText("Ein Eintrag braucht einen Text.").assertIsDisplayed()
        }
        assertTrue(texts(PlanSection.Professionals).isEmpty())
    }

    @Test
    fun `edited, an entry is changed, moved and deleted, and a section renamed and hidden`() {
        runBlocking {
            app.safetyPlan.add(PlanSection.Coping, "Duschen")
            app.safetyPlan.add(PlanSection.Coping, "Spazieren")
            app.safetyPlan.add(PlanSection.Safety, "Tabletten bei Lina")
        }
        launchApp().use {
            openPlan()
            compose.onNodeWithContentDescription("Bearbeiten").performClick()

            compose.onNodeWithText("Duschen").performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("Kalt duschen")
            save()
            menuOf("Spazieren", "Nach vorn")
            compose.waitUntil(5_000) { texts(PlanSection.Coping) == listOf("Spazieren", "Kalt duschen") }

            menuOf("Kalt duschen", "Löschen")
            compose.onNode(hasText("Diesen Eintrag löschen?") and hasAnyAncestor(isDialog())).assertIsDisplayed()
            compose.onNode(hasText("Löschen") and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(5_000) { texts(PlanSection.Coping) == listOf("Spazieren") }

            menuOf("Was ich selbst tun kann", "Umbenennen")
            compose.onNode(hasSetTextAction()).performTextReplacement("Was mir guttut")
            save()
            compose.onNode(isHeading() and hasText("Was mir guttut")).assertIsDisplayed()

            menuOf("Was mich sicherer macht", "Ausblenden")
            compose.onNodeWithText("Ausgeblendet").performScrollTo().assertIsDisplayed()

            compose.onNodeWithContentDescription("Fertig").performClick()
            compose.onNode(isHeading() and hasText("Was mir guttut")).assertIsDisplayed()
            compose.onNodeWithText("Tabletten bei Lina").assertDoesNotExist()
        }
        val parts = runBlocking { app.safetyPlan.parts().first() }.associateBy { it.section }
        assertEquals("Was mir guttut", parts.getValue(PlanSection.Coping).title)
        assertTrue(parts.getValue(PlanSection.Safety).hidden)
    }

    @Test
    fun `a plan whose sections with entries are all hidden is not said to be empty`() {
        runBlocking {
            app.safetyPlan.add(PlanSection.Coping, "Duschen")
            app.safetyPlan.hide(PlanSection.Coping, hidden = true)
        }
        launchApp().use {
            openPlan()
            compose.onNode(isHeading() and hasText("Mein Plan")).assertIsDisplayed()
            compose.onNodeWithText("Plan schreiben").assertDoesNotExist()
            compose.onNodeWithText("Duschen").assertDoesNotExist()
        }
    }

    @Test
    fun `edited, an entry is dragged to another place in its section by a long press`() {
        runBlocking {
            app.safetyPlan.add(PlanSection.Coping, "Duschen")
            app.safetyPlan.add(PlanSection.Coping, "Spazieren")
            app.safetyPlan.add(PlanSection.Coping, "Tee")
        }
        launchApp().use {
            openPlan()
            compose.onNodeWithContentDescription("Bearbeiten").performClick()
            val from = compose.onNodeWithText("Tee").fetchSemanticsNode().boundsInRoot
            val to = compose.onNodeWithText("Duschen").fetchSemanticsNode().boundsInRoot
            compose.onNodeWithText("Tee").performTouchInput { down(center) }
            // Held long enough to be a long press.
            compose.mainClock.advanceTimeBy(1_000)
            // Halfway, a step a frame, onto the one before it.
            repeat(5) {
                compose.onNodeWithText("Tee").performTouchInput { moveBy(Offset(0f, (to.center.y - from.center.y) / 10)) }
                compose.waitForIdle()
            }
            // The rest in one go, faster than the list is laid out, onto the first.
            compose.onNodeWithText("Tee").performTouchInput {
                repeat(5) { moveBy(Offset(0f, (to.center.y - from.center.y) / 10)) }
                up()
            }
            compose.waitUntil(5_000) { texts(PlanSection.Coping) == listOf("Tee", "Duschen", "Spazieren") }
        }
    }

    private fun save() = compose.onNode(hasText("Speichern") and hasClickAction()).performClick()

    private fun openPlan() {
        compose.onNode(isSelectable() and hasText("Sonstiges")).performClick()
        compose.onNode(hasText("Mein Warum") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("Mehr zu „Mein Warum“").performClick()
        compose.onNode(hasText("Mein Plan") and hasAnyAncestor(isPopup())).performClick()
    }

    /** Adds [text] to the section under [heading]. */
    private fun add(heading: String, text: String) {
        compose.onNode(hasContentDescription("Eintrag hinzufügen zu „$heading“")).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput(text)
        save()
        compose.onNodeWithText(text).assertExists()
    }

    /** Chooses [item] in the menu of what says [name]. */
    private fun menuOf(name: String, item: String) {
        compose.onNodeWithContentDescription("Mehr zu „$name“").performScrollTo().performClick()
        compose.onNode(hasText(item) and hasAnyAncestor(isPopup())).performClick()
    }

    private fun texts(section: PlanSection) =
        runBlocking { app.safetyPlan.parts().first().single { it.section == section }.entries.map { it.text } }
}
