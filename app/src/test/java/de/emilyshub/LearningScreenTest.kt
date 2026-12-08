package de.emilyshub

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.learning.LearningCardDraft
import de.emilyshub.learning.SubjectSaveResult
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end UI tests for **Lernen** under Sonstiges (#197):
 * navigation & tab persistence, creating subjects/topics/cloze cards ("Speichern und neue"),
 * practising rounds (Aufdecken, Eintippen, Rückgängig), and global search.
 */
@RunWith(AndroidJUnit4::class)
class LearningScreenTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<TestApplication>()

    @Test
    fun `Lernen opens under Sonstiges and stays open across tab switches`() {
        launchApp().use {
            tab("Sonstiges").performClick()
            compose.onNode(hasText("Lernen") and hasClickAction()).performClick()

            heading("Lernen").assertIsDisplayed()
            tab("Sonstiges").assertIsSelected()
            compose.onNodeWithText("Noch keine Fächer", substring = true).assertIsDisplayed()

            tab("Heute").performClick()
            tab("Sonstiges").performClick()
            heading("Lernen").assertIsDisplayed()

            compose.onNodeWithContentDescription("Zurück").performClick()
            heading("Sonstiges").assertIsDisplayed()
        }
    }

    @Test
    fun `creating a Fach, Thema, and Lückentext cards with Speichern und neue shows due and new counts and practises`() {
        launchApp().use {
            openLearning()

            // Create a Fach via FAB.
            compose.onNodeWithContentDescription("Fach anlegen").performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Physiologie")
            compose.onNode(hasText("Speichern") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("Physiologie").assertIsDisplayed()

            // Open Fach -> create a Thema on Themen tab.
            compose.onNodeWithText("Physiologie").performClick()
            compose.onNodeWithContentDescription("Thema anlegen").performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Atmung")
            compose.onNode(hasText("Speichern") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("Atmung").assertIsDisplayed()

            // Switch to Karten tab and create 2 cards using "Speichern und neue".
            compose.onNodeWithText("Karten").performClick()
            compose.onNodeWithContentDescription("Karte anlegen").performClick()
            compose.onNodeWithText("Lückentext", substring = true)
                .performTextInput("Der normale pH liegt bei {{c1::7,35–7,45}} und pCO2 bei {{c2::35–45 mmHg}}.")
            compose.onNodeWithText("Quelle", substring = true).performScrollTo().performTextInput("Silbernagl")
            compose.onNodeWithText("Stand", substring = true).performScrollTo().performTextInput("2024")
            compose.onNodeWithText("Speichern und neue").performScrollTo().performClick()

            // Second card saved directly.
            compose.onNodeWithText("Lückentext", substring = true)
                .performScrollTo()
                .performTextInput("Die {{c1::Alveolen}} sind Ort des Gasaustauschs.")
            compose.onNodeWithText("Speichern").performScrollTo().performClick()

            // Back on Karten tab: multi-cloze card shows "0 von 2 sicher".
            compose.onNodeWithText("0 von 2 sicher", substring = true).assertIsDisplayed()

            // Navigate back to Lernen home -> shows "2 neu" (1 new Teilfrage per card due to Geschwister-Regel).
            compose.onNodeWithContentDescription("Zurück").performClick()
            compose.onNodeWithText("2 neu", substring = true).assertIsDisplayed()

            // Start practice round -> Aufdecken -> Gut -> Rückgängig -> Eintippen -> Prüfen -> Gut.
            compose.onNodeWithText("Üben").performClick()
            compose.onNodeWithText("Aufdecken").performClick()
            compose.onNodeWithText("Gut").performClick()

            // Undo brings back first card.
            compose.onNodeWithContentDescription("Rückgängig").performClick()

            // Switch to Eintippen mode.
            compose.onNodeWithText("Eintippen").performClick()
            compose.onNodeWithText("Antwort eintippen").performTextInput("7,35–7,45")
            compose.onNodeWithText("Prüfen").performClick()
            compose.onNodeWithText("Passt").assertIsDisplayed()
            compose.onNodeWithText("Gut").performClick()

            // Answer second card -> round finishes.
            compose.onNodeWithText("Antwort eintippen").performTextInput("Alveolen")
            compose.onNodeWithText("Prüfen").performClick()
            compose.onNodeWithText("Gut").performClick()
            compose.onNodeWithText("Runde geschafft").assertIsDisplayed()
        }
    }

    @Test
    fun `Lernen card is found through global search`() {
        runBlocking {
            val subjectId = (app.learning.createSubject("Anatomie") as SubjectSaveResult.Saved).id
            app.learning.saveCard(
                null,
                LearningCardDraft(
                    subjectId = subjectId,
                    text = "Der {{c1::Nervus vagus}} ist der zehnte Hirnnerv.",
                    source = "Prometheus",
                ),
            )
        }

        launchApp().use {
            compose.onNodeWithContentDescription("Suchen").performClick()
            compose.onNode(hasSetTextAction()).performTextInput("vagus")
            compose.waitUntil(timeoutMillis = 3_000) {
                compose.onAllNodes(hasText("Nervus vagus", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Nervus vagus", substring = true).assertIsDisplayed()
        }
    }

    private fun openLearning() {
        tab("Sonstiges").performClick()
        compose.onNode(hasText("Lernen") and hasClickAction()).performClick()
    }

    private fun tab(label: String) =
        compose.onNode(hasText(label) and androidx.compose.ui.test.isSelectable())

    private fun heading(text: String) =
        compose.onNode(hasText(text) and androidx.compose.ui.test.isHeading())
}
