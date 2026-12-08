package de.emilyshub.languages

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.learningcore.LearningRandom
import de.emilyshub.ui.languages.CardFace
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/**
 * UI tests for Sprachen sentence-order (`CardPrompt.ORDER`) practice in [CardFace] (#204).
 */
@RunWith(AndroidJUnit4::class)
class SentenceOrderUiTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun `sentence-order CardFace shuffles example words deterministically, suggests Hard on single swap, and keeps manual rating`() {
        val card = Card(
            id = 1,
            languageId = 1,
            front = "Hund",
            back = "Der Hund bellt (Übersetzung)",
            example = "Der Hund bellt",
        )
        val prompt = Prompt(
            card = card,
            subquestion = CardPrompt(cardId = 1, promptKey = CardPrompt.ORDER, position = CardPrompt.ORDER_POSITION),
        )
        val intervals = Rating.entries.associateWith { 1 }
        var chosen: Rating? = null

        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            CardFace(
                prompt = prompt,
                intervals = intervals,
                hint = false,
                enabled = true,
                onAnswer = { chosen = it },
                random = LearningRandom.seeded(11L),
            )
        }

        compose.onNodeWithText("Satzbau").assertIsDisplayed()
        compose.onNodeWithText("Der Hund bellt (Übersetzung)").assertIsDisplayed()

        // Tap words with a single swap: "Der", "bellt", "Hund"
        compose.onNodeWithText("Der").performScrollTo().performClick()
        compose.onNodeWithText("bellt").performScrollTo().performClick()
        compose.onNodeWithText("Hund").performScrollTo().performClick()
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Ein Vertauschen – Vorschlag: Schwer").assertIsDisplayed()
        // Manual rating stays in user's hand: user can still choose Good.
        compose.onNodeWithText("Gut").performClick()
        assertEquals(Rating.Good, chosen)
    }
}
