package de.emilyshub.ui.languages

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import de.emilyshub.languages.Answering
import de.emilyshub.languages.AnswerChips
import de.emilyshub.languages.Card
import de.emilyshub.languages.CardDraft
import de.emilyshub.languages.CardKind
import de.emilyshub.languages.CardPrompt
import de.emilyshub.languages.FakeLessonDocuments
import de.emilyshub.languages.Flashcards
import de.emilyshub.languages.Language
import de.emilyshub.languages.Prompt
import de.emilyshub.languages.Rating
import de.emilyshub.speech.FakeSpeech
import de.emilyshub.speech.OfflineVoice
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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

    @Test
    fun `grammar cloze card offers ending chips, checks answer and records FSRS rating`() {
        val card = Card(
            id = 1,
            languageId = 1,
            front = "Der Kasus nach Verb ist {{c1::-a}}.",
            back = "Akkusativ nach transitivem Verb",
            kind = CardKind.Cloze,
            strictMarks = true,
            answerChips = "-u / -a / -i",
        )
        val prompt = Prompt(card, CardPrompt(cardId = 1, promptKey = "c1", position = 0))
        var rated: Rating? = null
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            Column {
                CardFace(
                    prompt = prompt,
                    intervals = Rating.entries.associateWith { 1 },
                    hint = false,
                    enabled = true,
                    onAnswer = { rated = it },
                )
            }
        }

        compose.onNodeWithText("Lückentext").assertExists()
        compose.onNodeWithText("Der Kasus nach Verb ist [...].").assertExists()
        compose.onNodeWithText("-a").performClick()
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Richtig").assertExists()
        compose.onNodeWithText("Der Kasus nach Verb ist -a.").assertExists()
        compose.onNodeWithText("Akkusativ nach transitivem Verb").assertExists()
        assertTrue(
            compose.onNodeWithText("Gut").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
                .contains("vorgeschlagen"),
        )
        compose.onNodeWithText("Gut").performClick()
        assertEquals(Rating.Good, rated)
    }

    @Test
    fun `grammar cloze card with strict marks flags missing Arabic Harakat as error`() {
        val card = Card(
            id = 2,
            languageId = 1,
            front = "قَرَأَ الطَّالِبُ {{c1::الكِتَابَ}}",
            back = "Akkusativ (Fatḥa)",
            kind = CardKind.Cloze,
            strictMarks = true,
            answerChips = "ـُ / ـَ / ـِ",
        )
        val prompt = Prompt(card, CardPrompt(cardId = 2, promptKey = "c1", position = 0))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            Column {
                CardFace(
                    prompt = prompt,
                    intervals = Rating.entries.associateWith { 1 },
                    hint = false,
                    enabled = true,
                    onAnswer = {},
                )
            }
        }

        compose.onNodeWithText("Antwort").performTextInput("الكتاب")
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Vokalzeichen oder Shadda falsch").assertExists()
        compose.onNodeWithText("الكِتَابَ").assertExists()
        assertTrue(
            compose.onNodeWithText("Nochmal").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
                .contains("vorgeschlagen"),
        )
    }

    @Test
    fun `pure Arabic mark chip appends vowel mark to typed stem`() {
        val card = Card(
            id = 3,
            languageId = 1,
            front = "قَرَأَ {{c1::كتابَ}}",
            back = "Endung -a",
            kind = CardKind.Cloze,
            strictMarks = true,
            answerChips = "ـُ / ـَ / ـِ",
        )
        val prompt = Prompt(card, CardPrompt(cardId = 3, promptKey = "c1", position = 0))
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            Column {
                CardFace(
                    prompt = prompt,
                    intervals = Rating.entries.associateWith { 1 },
                    hint = false,
                    enabled = true,
                    onAnswer = {},
                )
            }
        }

        compose.onNodeWithText("Antwort").performTextInput("كتاب")
        compose.onNodeWithText("ـَ").performClick()
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Richtig").assertExists()
    }

    @Test
    fun `regular vocab typing stays tolerant of missing Arabic vowel marks`() {
        val card = Card(id = 4, languageId = 1, front = "كِتَاب", back = "Buch", bothWays = true)
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            Column {
                CardFace(
                    prompt = Prompt(card, reverse = true),
                    intervals = Rating.entries.associateWith { 1 },
                    hint = false,
                    enabled = true,
                    answering = Answering(typed = true),
                    onAnswer = {},
                )
            }
        }

        compose.onNodeWithText("Antwort").performTextInput("كتاب")
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Richtig, bis auf die Vokalzeichen").assertExists()
        compose.onNodeWithText("Vokalzeichen oder Shadda falsch").assertDoesNotExist()
    }

    @Test
    fun `cards tab menu configures target-language listening practice with strict vowel marks`() {
        val database = inMemoryDatabase()
        try {
            val (flashcards, languageId) = flashcards(database)
            val speech = FakeSpeech().apply { voices += OfflineVoice("ar-local", Locale.forLanguageTag("ar")) }
            runBlocking {
                database.languages().setVoice(languageId, "ar-local")
                flashcards.setListening(languageId, listening = true)
            }
            Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
                CardsTabContent(flashcards, Day(clock), languageId, null, {}, {}, onPractice = {}, speech = speech)
            }

            compose.onNodeWithContentDescription("Mehr zu den Karten").performClick()
            compose.onNodeWithText("Hör-Antwort: Bedeutung").performClick()
            compose.onNodeWithText("Gehörte Zielsprache (Vokalzeichen & Shadda zählen)").performClick()
            compose.waitForIdle()

            val answering = runBlocking { flashcards.answering(languageId).first() }
            assertTrue(answering.listeningTarget)
            assertTrue(answering.listeningStrictMarks)

            compose.onNodeWithContentDescription("Mehr zu den Karten").performClick()
            compose.onNodeWithText("Hör-Antwort: Zielsprache (Vokalzeichen)").assertExists()
        } finally {
            database.close()
        }
    }

    @Test
    fun `listening practice in target language checks heard front with strict vowel marks`() {
        val card = Card(id = 5, languageId = 1, front = "كِتَاب", back = "Buch")
        val heard = mutableListOf<Pair<String, Boolean>>()
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            Column {
                CardFace(
                    prompt = Prompt(card),
                    intervals = Rating.entries.associateWith { 1 },
                    hint = false,
                    enabled = true,
                    listen = { text, slower -> heard += text to slower },
                    answering = Answering(listening = true, listeningTarget = true, listeningStrictMarks = true),
                    onAnswer = {},
                )
            }
        }

        compose.waitForIdle()
        assertEquals(listOf("كِتَاب" to false), heard)
        compose.onNodeWithText("كِتَاب").assertDoesNotExist()
        compose.onNodeWithText("Nochmal hören").assertExists()
        compose.onNodeWithText("Antwort").performTextInput("كتاب")
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Vokalzeichen oder Shadda falsch").assertExists()
        compose.onNodeWithText("كِتَاب").assertExists()
        compose.onNodeWithText("Buch").assertExists()
        assertTrue(
            compose.onNodeWithText("Nochmal").fetchSemanticsNode().config[SemanticsProperties.StateDescription]
                .contains("vorgeschlagen"),
        )
    }

    @Test
    fun `listening practice in target language without strict marks accepts unvocalized input`() {
        val card = Card(id = 6, languageId = 1, front = "كِتَاب", back = "Buch")
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent {
            Column {
                CardFace(
                    prompt = Prompt(card),
                    intervals = Rating.entries.associateWith { 1 },
                    hint = false,
                    enabled = true,
                    listen = { _, _ -> },
                    answering = Answering(listening = true, listeningTarget = true, listeningStrictMarks = false),
                    onAnswer = {},
                )
            }
        }

        compose.onNodeWithText("Antwort").performTextInput("كتاب")
        compose.onNodeWithText("Prüfen").performClick()

        compose.onNodeWithText("Richtig, bis auf die Vokalzeichen").assertExists()
        compose.onNodeWithText("كِتَاب").assertExists()
        compose.onNodeWithText("Buch").assertExists()
    }
}
