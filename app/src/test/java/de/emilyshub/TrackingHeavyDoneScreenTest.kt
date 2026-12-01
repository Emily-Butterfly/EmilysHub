package de.emilyshub

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.routines.Energy
import de.emilyshub.tracking.Exertion
import de.emilyshub.tracking.ExertionKind
import de.emilyshub.tracking.ExertionOrigin
import de.emilyshub.tracking.TrackingDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * Heute's entries done heavy as a suggestion of an exertion in Tracking (SPEC.md §17; #185): on the start page and in
 * the evening entry, confirmed there with the kind chosen. The test clock stands at Friday, 23 October 2026, 07:00 in
 * Berlin.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h915dp")
class TrackingHeavyDoneScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()
    private val today = LocalDate.parse("2026-10-23")
    private val suggestion = "Vorschlag für 23.10.2026 – Erledigt, schwer: Wäsche, Einkaufen"

    @After
    fun closeDatabase() {
        app.tracking.lock()
        app.deleteDatabase(TrackingDatabase.NAME)
    }

    private fun SemanticsNodeInteraction.tap() = performScrollTo().performClick()

    @Test
    fun `the suggestion from Heute shows on the start page, and is confirmed in the evening entry with the kind chosen`() {
        runBlocking {
            app.todos.markDone(app.todo("Wäsche", energy = Energy.Heavy))
            app.clock.now = Instant.parse("2026-10-23T05:10:00Z")
            app.todos.markDone(app.todo("Einkaufen", energy = Energy.Heavy))
            app.todos.markDone(app.todo("Anrufen", energy = Energy.Medium))
        }
        launchApp().use {
            compose.openTracking()
            compose.setUpTracking()
            compose.onNodeWithText(suggestion).performScrollTo().assertIsDisplayed()

            compose.onNode(hasText("Abendeintrag") and hasClickAction()).tap()
            compose.onNodeWithText(suggestion).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Bestätigen").performScrollTo().assertIsNotEnabled()
            compose.onNode(hasContentDescription("Art: sozial")).tap()
            compose.onNodeWithText("Bestätigen").tap()
            compose.waitForIdle()

            val exertion = checkNotNull(runBlocking { app.trackingModules.exertions.list() }).single()
            assertEquals(Exertion(id = exertion.id, date = today, kind = ExertionKind.Social, strength = 2, origin = ExertionOrigin.Today), exertion)
            assertEquals(0, compose.onAllNodes(hasText(suggestion)).fetchSemanticsNodes().size)
        }
    }
}
