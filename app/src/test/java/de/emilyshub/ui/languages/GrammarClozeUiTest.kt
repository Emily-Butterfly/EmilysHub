package de.emilyshub.ui.languages

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.emilyshub.Day
import de.emilyshub.TestClock
import de.emilyshub.data.HubDatabase
import de.emilyshub.data.inMemoryDatabase
import de.emilyshub.inbox.Inbox
import de.emilyshub.languages.AnswerChips
import de.emilyshub.languages.CardDraft
import de.emilyshub.languages.CardKind
import de.emilyshub.languages.FakeLessonDocuments
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.Language
import de.emilyshub.speech.FakeSpeech
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * UI tests for grammar cloze cards, strict vowel marks & Shadda, ending/pattern chips,
 * and target-language listening practice (#203).
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w360dp-h720dp")
class GrammarClozeUiTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val clock = TestClock(Instant.parse("2026-11-16T09:00:00Z"), ZoneId.of("Europe/Berlin"))

    private fun flashcards(database: HubDatabase): Pair<Flashcards, Long> {
        val languageId = runBlocking { database.languages().insertLanguage(Language(name = "Arabisch")) }
        return Flashcards({ database }, clock, FakeLessonDocuments(), Dispatchers.Unconfined) to languageId
    }

    @Test
    fun `editor creates a grammar cloze card with strict marks on by default, preset chips and rule explanation`() {
        val database = inMemoryDatabase()
        try {
            val (flashcards, languageId) = flashcards(database)
            var closed = false
            val speech = FakeSpeech()
            Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
                CardEditorScreen(
                    flashcards,
                    speech,
                    Inbox({ database }, clock, Dispatchers.Unconfined),
                    CardEditorTarget.New(languageId),
                    onClose = { closed = true },
                )
            }

            compose.onNodeWithText("Lückentext").performClick()
            compose.onNodeWithText("Vokalzeichen & Shadda zählen").performScrollTo().assertIsOn()
            compose.onNodeWithText("Lückentext (z. B. {{c1::Antwort}})").performScrollTo()
                .performTextInput("قَرَأَ الطَّالِبُ {{c1::الكِتَابَ}} فِي {{c2::البَيْتِ}}")
            compose.onNodeWithText("Regelbegründung").performScrollTo()
                .performTextInput("Akkusativ nach Verb, Genitiv nach Präposition")
            compose.onNodeWithText(AnswerChips.CASE_ENDINGS_LATIN).performScrollTo().performClick()
            compose.onNodeWithText("In beide Richtungen abfragen").assertDoesNotExist()
            compose.onNodeWithText("Speichern").performClick()
            compose.waitForIdle()

            assertTrue(closed)
            val saved = runBlocking { database.cards().withPromptsOf(languageId) }.single()
            assertEquals(CardKind.Cloze, saved.card.kind)
            assertTrue(saved.card.strictMarks)
            assertEquals(AnswerChips.CASE_ENDINGS_LATIN, saved.card.answerChips)
            assertEquals("Akkusativ nach Verb, Genitiv nach Präposition", saved.card.back)
            assertEquals(listOf("c1", "c2"), saved.subquestions.map { it.promptKey })
        } finally {
            database.close()
        }
    }

    @Test
    fun `editor refuses a grammar cloze card without any blank`() {
        val database = inMemoryDatabase()
        try {
            val (flashcards, languageId) = flashcards(database)
            var closed = false
            val speech = FakeSpeech()
            Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
                CardEditorScreen(
                    flashcards,
                    speech,
                    Inbox({ database }, clock, Dispatchers.Unconfined),
                    CardEditorTarget.New(languageId),
                    onClose = { closed = true },
                )
            }

            compose.onNodeWithText("Lückentext").performClick()
            compose.onNodeWithText("Lückentext (z. B. {{c1::Antwort}})").performScrollTo()
                .performTextInput("قَرَأَ الطَّالِبُ الكِتَابَ")
            compose.onNodeWithText("Speichern").performClick()
            compose.waitForIdle()

            assertFalse(closed)
            compose.onNodeWithText("Mindestens eine Lücke wie {{c1::Antwort}} ist nötig.", useUnmergedTree = true).assertExists()
            assertEquals(emptyList<Any>(), runBlocking { database.cards().of(languageId) })
        } finally {
            database.close()
        }
    }

    @Test
    fun `cards tab displays cloze card without raw markup and marks it as Lueckentext`() {
        val database = inMemoryDatabase()
        try {
            val (flashcards, languageId) = flashcards(database)
            runBlocking {
                flashcards.create(
                    languageId,
                    CardDraft(
                        front = "قَرَأَ الطَّالِبُ {{c1::الكِتَابَ}}",
                        back = "Akkusativ",
                        kind = CardKind.Cloze,
                        strictMarks = true,
                    ),
                )
            }
            Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
                CardsTabContent(flashcards, Day(clock), languageId, null, {}, {}, onPractice = {})
            }

            compose.onNodeWithText("قَرَأَ الطَّالِبُ الكِتَابَ").assertExists()
            compose.onNodeWithText("قَرَأَ الطَّالِبُ {{c1::الكِتَابَ}}").assertDoesNotExist()
            compose.onNode(hasText("Lückentext", substring = true)).assertExists()
        } finally {
            database.close()
        }
    }
}
