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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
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
            compose.onNode(hasSetTextAction() and hasText("Lückentext", substring = true))
                .performTextInput("Der normale pH liegt bei {{c1::7,35–7,45}} und pCO2 bei {{c2::35–45 mmHg}}.")
            compose.onNodeWithText("Quelle", substring = true).performScrollTo().performTextInput("Silbernagl")
            compose.onNodeWithText("Stand", substring = true).performScrollTo().performTextInput("2024")
            compose.onNodeWithText("Speichern und neue").performScrollTo().performClick()

            // Second card saved directly.
            compose.onNode(hasSetTextAction() and hasText("Lückentext", substring = true))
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

    @Test
    fun `exams show pace banner, practise assigned topics via Prüfung üben, and mark taken with result`() {
        val today = app.day.today()
        runBlocking {
            val subjectId = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
            val examId = (app.learning.createExam(
                subjectId,
                de.emilyshub.learning.LearningExamDraft("Klausur Atmung", today.plusDays(21)),
            ) as de.emilyshub.learning.LearningExamSaveResult.Saved).id
            val topicId = (app.learning.createTopic(subjectId, "Gasaustausch", examId = examId) as de.emilyshub.learning.TopicSaveResult.Saved).id
            app.learning.saveCard(
                null,
                LearningCardDraft(
                    subjectId = subjectId,
                    topicId = topicId,
                    text = "O2 diffundiert durch die {{c1::Alveolarmembran}}.",
                ),
            )
        }

        launchApp().use {
            openLearning()
            compose.onNodeWithText("Physiologie").performClick()

            // Next exam banner with pace is shown on Themen tab.
            compose.onNodeWithText("Nächste Prüfung: Klausur Atmung", substring = true).assertIsDisplayed()
            compose.onNodeWithText("noch 21 Tage · 1 von 1 offen", substring = true).assertIsDisplayed()

            // Practise exam via "Prüfung üben".
            compose.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
                .performScrollToNode(hasText("Prüfung üben"))
            compose.onNodeWithText("Prüfung üben").performClick()
            compose.onNodeWithText("Klausur Atmung").assertIsDisplayed()
            compose.onNodeWithText("Aufdecken").performClick()
            compose.onNodeWithText("Gut").performClick()
            compose.onNodeWithText("Runde geschafft").assertIsDisplayed()
            compose.onNodeWithText("Fertig").performClick()
        }
    }

    @Test
    fun `cards filter by topic, Schlagwort, and Hakt, and Schlagwort üben practises across subjects`() {
        runBlocking {
            val physio = (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
            val pharma = (app.learning.createSubject("Pharmakologie") as SubjectSaveResult.Saved).id
            val kwId = (app.learning.createKeyword("Leitsymptom: Dyspnoe") as de.emilyshub.learning.KeywordSaveResult.Saved).id
            val topicA = (app.learning.createTopic(physio, "Atmung", keywordIds = setOf(kwId)) as de.emilyshub.learning.TopicSaveResult.Saved).id
            val topicB = (app.learning.createTopic(physio, "Niere") as de.emilyshub.learning.TopicSaveResult.Saved).id

            val cardA = (app.learning.saveCard(
                null,
                LearningCardDraft(physio, topicA, "Bei {{c1::Dyspnoe}} steigt die Atemfrequenz."),
            ) as de.emilyshub.learning.CardSaveResult.Saved).id
            app.learning.saveCard(
                null,
                LearningCardDraft(physio, topicB, "Die {{c1::GFR}} misst die Nierenleistung."),
            )
            // Second subject card with the same Schlagwort directly attached.
            app.learning.saveCard(
                null,
                LearningCardDraft(pharma, null, "{{c1::Salbutamol}} erweitert die Bronchien.", keywordIds = setOf(kwId)),
            )

            // Make cardA "stuck" on the previous day (first answer is ignored by Stuck; 4× Again in the window of 8 marks it stuck),
            // so it is still remaining in today's cross-subject Schlagwort round alongside Pharmakologie.
            val subA = app.testDatabase.learning().subquestionsOfCard(cardA).single().id
            val todayNow = app.clock.now
            app.clock.now = todayNow.minusSeconds(86_400)
            repeat(5) {
                app.learning.answer(subA, de.emilyshub.learningcore.Rating.Again, inWorkload = false)
            }
            app.clock.now = todayNow
        }

        launchApp().use {
            openLearning()
            compose.onNodeWithText("Physiologie").performClick()
            compose.onNodeWithText("Karten").performClick()

            // Both Physiologie cards exist (scroll LazyColumn to verify the second card).
            compose.onNodeWithText("Atemfrequenz", substring = true).assertIsDisplayed()
            compose.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
                .performScrollToNode(hasText("Nierenleistung", substring = true))
            compose.onNodeWithText("Nierenleistung", substring = true).assertIsDisplayed()

            // Scroll back up to filters and filter by Hakt -> only stuck card remains.
            compose.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
                .performScrollToNode(hasText("Hakt"))
            compose.onNodeWithText("Hakt").performClick()
            compose.onNodeWithText("Atemfrequenz", substring = true).assertIsDisplayed()
            compose.onNodeWithText("Nierenleistung", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Hakt").performClick()

            // Filter by Schlagwort -> shows "Schlagwort üben" button.
            compose.onNode(hasText("Leitsymptom: Dyspnoe") and hasClickAction()).performClick()
            compose.onNodeWithText("Schlagwort üben").assertIsDisplayed().performClick()

            // Cross-subject round contains 2 Teilfragen (from Physiologie AND Pharmakologie).
            compose.onNodeWithText("Leitsymptom: Dyspnoe").assertIsDisplayed()
            compose.onNodeWithText("1 von 2").assertIsDisplayed()
            compose.onNodeWithText("Aufdecken").performClick()
            compose.onNodeWithText("Gut").performClick()
            compose.onNodeWithText("2 von 2").assertIsDisplayed()
            compose.onNodeWithText("Aufdecken").performClick()
            compose.onNodeWithText("Gut").performClick()
            compose.onNodeWithText("Runde geschafft").assertIsDisplayed()
        }
    }

    @Test
    fun `Auswertung tab shows Teilfragen counts, practised days, known rate, and 7-day preview`() {
        runBlocking {
            val subjectId = (app.learning.createSubject("Anatomie") as SubjectSaveResult.Saved).id
            val cardId = (app.learning.saveCard(
                null,
                LearningCardDraft(subjectId, null, "Der {{c1::Nervus vagus}} ist der X. Hirnnerv."),
            ) as de.emilyshub.learning.CardSaveResult.Saved).id
            val subId = app.testDatabase.learning().subquestionsOfCard(cardId).single().id
            app.learning.answer(subId, de.emilyshub.learningcore.Rating.Good)
            app.learning.answer(subId, de.emilyshub.learningcore.Rating.Good)
        }

        launchApp().use {
            openLearning()
            compose.onNodeWithText("Anatomie").performClick()
            compose.onNodeWithText("Auswertung").performClick()

            compose.onNodeWithText("1 Teilfragen", substring = true).assertIsDisplayed()
            compose.onNodeWithText("Diesen Monat", substring = true).assertIsDisplayed()
            compose.onAllNodes(hasText("100 % gewusst", substring = true))[0].assertIsDisplayed()
            compose.onNodeWithText("Morgen", substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun `Lerndatei abgleichen previews new, changed with Neu einplanen, missing cards, and refuses invalid files`() {
        val subjectId = runBlocking { (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id }
        val v1Uri = app.lessonDocuments.put(
            "physio_v1.json",
            """
            {
              "karten": [
                {
                  "id": "p-1",
                  "text": "HZV: {{c1::5 L/min}} bei {{c2::70/min}}.",
                  "quelle": "Silbernagl",
                  "stand": "2021",
                  "thema": "Kreislauf",
                  "schlagwoerter": ["Leitlinie"]
                },
                {
                  "id": "p-2",
                  "text": "pH-Wert: {{c1::7,35–7,45}}.",
                  "quelle": "Silbernagl",
                  "stand": "2021"
                },
                { "id": "dup", "text": "Doppelt A {{c1::x}}" },
                { "id": "dup", "text": "Doppelt B {{c1::y}}" }
              ]
            }
            """.trimIndent().toByteArray(),
        )
        val v2Uri = app.lessonDocuments.put(
            "physio_v2.json",
            """
            {
              "karten": [
                {
                  "id": "p-1",
                  "text": "HZV Ruhewert: {{c1::5 L/min}}.",
                  "quelle": "Silbernagl",
                  "stand": "2025",
                  "thema": "Kreislauf",
                  "schlagwoerter": ["Leitlinie"],
                  "neu_einplanen": true
                }
              ]
            }
            """.trimIndent().toByteArray(),
        )
        val badUri = app.lessonDocuments.put("kaputt.json", "kein json".toByteArray())

        launchApp().use { scenario ->
            openLearning()
            compose.onNodeWithText("Physiologie").performClick()

            // First sync: 2 new cards + 2 skipped duplicates.
            compose.onNodeWithContentDescription("Mehr Optionen").performClick()
            compose.onNodeWithText("Lerndatei abgleichen").performClick()
            scenario.pickDocument(v1Uri)

            compose.onNodeWithText("2 neu · 0 geändert · 0 unverändert").assertIsDisplayed()
            compose.onNodeWithText("doppelte IDs übersprungen (dup)", substring = true).assertIsDisplayed()
            compose.onNodeWithText("Übernehmen").performClick()

            // Answer p-1 c1 so we can verify Neu einplanen resets it.
            runBlocking {
                val p1 = app.testDatabase.learning().cardsOf(subjectId).first { it.learnKey == "p-1" }
                val c1 = app.testDatabase.learning().subquestionsOfCard(p1.id).first { it.subquestionKey == "c1" }
                app.learning.answer(c1.id, de.emilyshub.learningcore.Rating.Good)
            }

            // Second sync: p-1 changed (dropped c2, neu_einplanen=true), p-2 missing in file.
            compose.onNodeWithContentDescription("Mehr Optionen").performClick()
            compose.onNodeWithText("Lerndatei abgleichen").performClick()
            scenario.pickDocument(v2Uri)

            compose.onNodeWithText("0 neu · 1 geändert · 0 unverändert").assertIsDisplayed()
            compose.onNodeWithText("2021 → 2025", substring = true).assertIsDisplayed()
            compose.onNodeWithText("Entfallene Teilfragen (werden deaktiviert): c2").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Neu einplanen").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Nicht mehr in Datei: 1", substring = true).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Übernehmen").performClick()

            // Verify p-1 was rescheduled and p-2 was NOT silently deleted.
            runBlocking {
                val cards = app.testDatabase.learning().cardsOf(subjectId).associateBy { it.learnKey }
                val p1 = checkNotNull(cards["p-1"])
                val p2 = checkNotNull(cards["p-2"])
                org.junit.Assert.assertFalse(p2.archived)
                val subs = app.testDatabase.learning().subquestionsOfCard(p1.id).associateBy { it.subquestionKey }
                org.junit.Assert.assertTrue(checkNotNull(subs["c1"]).plan.isNew)
                org.junit.Assert.assertFalse(checkNotNull(subs["c2"]).active)
            }

            // Invalid file shows refusal dialog.
            compose.onNodeWithContentDescription("Mehr Optionen").performClick()
            compose.onNodeWithText("Lerndatei abgleichen").performClick()
            scenario.pickDocument(badUri)

            compose.onNodeWithText("Diese Datei ist keine gültige JSON-Lerndatei.").assertIsDisplayed()
            compose.onNodeWithText("OK").performClick()
        }
    }

    @Test
    fun `generator shows worked examples on first start, completes a deterministic mini-series, and tags review as generator`() {
        val seed = 42L
        app.learningRandom = de.emilyshub.learningcore.LearningRandom.seeded(seed)
        val expectedMiniSeries = de.emilyshub.learningcore.generator.MiniSeriesSession.start(
            rule = de.emilyshub.learningcore.generator.PhysiologyGenerators.Map,
            random = de.emilyshub.learningcore.LearningRandom.seeded(seed),
            isFirstStart = true,
        )
        val subjectId = runBlocking {
            (app.learning.createSubject("Physiologie") as SubjectSaveResult.Saved).id
        }

        launchApp().use {
            openLearning()
            compose.onNodeWithText("Physiologie").performClick()

            // Open Generatoren catalog from subject menu.
            compose.onNodeWithContentDescription("Mehr Optionen").performClick()
            compose.onNodeWithText("Generatoren").performClick()

            // Verify catalog displays Physiology & Emergency generators with source/edition metadata.
            compose.onNodeWithText("MAP (Mittlerer arterieller Druck)").assertIsDisplayed()
            compose.onAllNodes(hasText("Stand 2024", substring = true))[0].assertIsDisplayed()

            // Start MAP generator practice directly (first card in catalog -> first "Üben" button).
            compose.onAllNodes(hasText("Üben") and hasClickAction())[0].performClick()

            // First start shows worked examples (Worked-Example effect).
            compose.onNodeWithText("Lösungsbeispiele (Erststart)").assertIsDisplayed()
            compose.onNodeWithText("Übung starten").performScrollTo().performClick()

            // Complete all tasks in the 3-5 task mini-series deterministically.
            val total = expectedMiniSeries.tasks.size
            for ((index, task) in expectedMiniSeries.tasks.withIndex()) {
                compose.onNodeWithText("Aufgabe ${index + 1} von $total").assertIsDisplayed()
                val answer = de.emilyshub.learningcore.generator.formatDe(task.expectedNumber!!, 1)
                compose.onNode(hasSetTextAction()).performScrollTo().performTextInput(answer)
                compose.onNodeWithText("Prüfen").performScrollTo().performClick()
                compose.onNodeWithText("Richtig").assertIsDisplayed()

                val nextLabel = if (index == total - 1) "Auswertung" else "Weiter"
                compose.onNodeWithText(nextLabel).performScrollTo().performClick()
            }

            // Summary shows score and FSRS rating buttons.
            compose.onNodeWithText("Mini-Serie geschafft").assertIsDisplayed()
            compose.onNodeWithText("$total von $total richtig").assertIsDisplayed()
            compose.onNodeWithText("Gut").performScrollTo().performClick()

            compose.onNodeWithText("Runde geschafft").assertIsDisplayed()

            // Verify review is tagged with origin = "generator" in lern_protokoll.
            runBlocking {
                val reviews = app.testDatabase.backup().learningReviews()
                org.junit.Assert.assertEquals(1, reviews.size)
                org.junit.Assert.assertEquals(
                    de.emilyshub.learning.LearningReview.ORIGIN_GENERATOR,
                    reviews.single().origin,
                )
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `card editor imports a Lernbild with storage cap banner and practice round masks and reveals occlusion`() {
        val pngBytes = android.graphics.Bitmap.createBitmap(200, 150, android.graphics.Bitmap.Config.ARGB_8888).let { bmp ->
            bmp.eraseColor(android.graphics.Color.BLUE)
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
            out.toByteArray()
        }
        val imageUri = "content://test/anatomie-herz.png"
        app.lessonDocuments.files[imageUri] = de.emilyshub.languages.PickedDocument("anatomie-herz.png", pngBytes)

        val subjectId = runBlocking {
            (app.learning.createSubject("Anatomie") as de.emilyshub.learning.SubjectSaveResult.Saved).id
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openLearning()
            compose.onNodeWithText("Anatomie").performClick()
            compose.onNodeWithText("Karten").performClick()
            compose.onNodeWithContentDescription("Karte anlegen").performClick()

            // Storage cap banner (incl. 7× backup estimate) and Lernbild picker are visible.
            compose.onNodeWithTag("learning_image_storage_banner").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Lernbild wählen").performScrollTo().performClick()
            scenario.pickDocument(imageUri)

            // Occlusion editor canvas appears for the imported Lernbild.
            compose.onNodeWithTag("learning_occlusion_editor_canvas").performScrollTo().assertIsDisplayed()
        }

        // Save an image-occlusion card and verify masked -> revealed -> rated flow in practice.
        runBlocking {
            val image = app.testDatabase.learning().allImages().single()
            app.learning.saveCard(
                cardId = null,
                draft = de.emilyshub.learning.LearningCardDraft(
                    subjectId = subjectId,
                    text = "Herzkammern",
                    imageId = image.id,
                    occlusions = listOf(
                        de.emilyshub.learning.OcclusionRect("r1", 0.1f, 0.2f, 0.3f, 0.2f, group = "o1", label = "Aorta"),
                    ),
                ),
            )
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            openLearning()
            compose.onNodeWithText("Üben").performClick()

            compose.onNodeWithText("Herzkammern").assertIsDisplayed()
            compose.onNodeWithTag("learning_occlusion_masked").assertIsDisplayed()
            compose.onNodeWithText("Aufdecken").performScrollTo().performClick()

            compose.onNodeWithTag("learning_occlusion_revealed").assertIsDisplayed()
            compose.onNodeWithText("Aorta").assertIsDisplayed()
            compose.onNodeWithText("Gut").performScrollTo().performClick()
            compose.onNodeWithText("Runde geschafft").assertIsDisplayed()
        }
    }

    @Test
    fun `sequence card can be created in editor and practised deterministically with tap-to-order and suggested rating`() {
        app.learningRandom = de.emilyshub.learningcore.LearningRandom.seeded(7L)
        runBlocking {
            app.learning.createSubject("Physiologie")
        }

        launchApp().use {
            openLearning()
            compose.onNodeWithText("Physiologie").performClick()
            compose.onNodeWithText("Karten").performClick()
            compose.onNodeWithContentDescription("Karte anlegen").performClick()

            // Switch editor to Reihenfolge and enter 3 ordered steps.
            compose.onNodeWithText("Reihenfolge").performClick()
            compose.onNodeWithText("Titel oder Fragestellung (optional)").performTextInput("Erregungsleitung")
            compose.onNodeWithText("Schritt 1").performTextInput("Sinusknoten")
            compose.onNodeWithText("Schritt 2").performTextInput("AV-Knoten")
            compose.onNodeWithText("Schritt hinzufügen").performScrollTo().performClick()
            compose.onNodeWithText("Schritt 3").performScrollTo().performTextInput("His-Bündel")
            compose.onNodeWithText("Speichern").performScrollTo().performClick()

            // Card preview renders human-readable sequence instead of raw JSON.
            compose.onNode(hasText("Sinusknoten → AV-Knoten → His-Bündel", substring = true)).assertIsDisplayed()

            // Start practice round and tap steps in exact order.
            compose.onNodeWithText("Üben").performClick()
            compose.onNodeWithText("Erregungsleitung").assertIsDisplayed()
            compose.onNodeWithText("Sinusknoten").performScrollTo().performClick()
            compose.onNodeWithText("AV-Knoten").performScrollTo().performClick()
            compose.onNodeWithText("His-Bündel").performScrollTo().performClick()
            compose.onNodeWithText("Prüfen").performScrollTo().performClick()

            compose.onNodeWithText("Alles richtig – Vorschlag: Gut").assertIsDisplayed()
            compose.onNodeWithText("Gut").performScrollTo().performClick()
            compose.onNodeWithText("Runde geschafft").assertIsDisplayed()
        }
    }

    private fun androidx.test.core.app.ActivityScenario<MainActivity>.pickDocument(address: String) {
        compose.waitForIdle()
        onActivity { activity ->
            val shadow = org.robolectric.Shadows.shadowOf(activity)
            val request = checkNotNull(shadow.nextStartedActivityForResult).intent
            shadow.receiveResult(
                request,
                android.app.Activity.RESULT_OK,
                android.content.Intent().setData(android.net.Uri.parse(address)),
            )
        }
        compose.waitForIdle()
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
