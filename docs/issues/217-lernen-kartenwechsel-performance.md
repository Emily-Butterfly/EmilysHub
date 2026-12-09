# 217 – Lernen: Schneller Kartenwechsel nach dem Bewerten in der Runde

**Typ:** Technik / Performance  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Bezug:** [ADR 0005](../adr/0005-lernen-beside-sprachen-shared-engine.md), #196, #197, #199  
**GitHub-Issue:** #217  

## Befund & Ursache

Beim Üben in **Lernen** dauert der Wechsel zur nächsten Karte nach dem Tippen auf einen der vier Bewertungsknöpfe (*Nochmal*, *Schwer*, *Gut*, *Leicht*) vor allem bei großen Decks spürbar zu lange. Dafür summieren sich drei Ursachen:

1. **Kompletter Neuaufbau des Room-Flows nach jeder Antwort (`LearningPracticeScreen.kt`):**
   - `session.round.asked` steht als Key in `remember(learning, day, subjectId, selection, session.round.asked)`.
   - Bei jeder bewerteten Teilfrage ändert sich `session.round.asked`, wodurch Compose den laufenden Room-Flow abbricht und 8–10 SQLite-Abfragen komplett neu von vorn startet (inkl. `SELECT * FROM lern_karten` über alle Fächer samt Kartentexten, Notizen und `search_text`).
   - Zusätzlich abonniert `Learning.observeRound` bei Tagespensum-Runden (`selection == null`) neben `observeHomeWorkloads(today)` noch einmal redundant `dao.observeCards(sid)` und `dao.observeReviewsSince(since)`.

2. **Synchrone Vollabfrage aller Fächer und Kartentexte am Ende von `Learning.answer(...)` (`Learning.kt`):**
   - Bevor `learning.answer(...)` an die UI zurückkehrt, ruft es synchron `currentWorkloads(today)` auf, um zu prüfen, ob das Tagespensum des Fachs für verknüpfte Routinen (*„Erledigt durch Lernen“*) fertig geworden ist.
   - `currentWorkloads(today)` lädt bei jeder einzelnen Antwort `dao.allCards()` (`SELECT * FROM lern_karten` mit bis zu 10.000 Zeichen Text/Notiz/Suchtext pro Karte) und `dao.allSubquestions()` über alle Fächer.
   - Ebenso prüft `GoalWatch` (`watch.learningCards`) bei jeder Antwort die Ziel-Zählung `sureSubquestionCount`, selbst wenn sich der *„sicher“*-Status (Intervall ≥ 21 Tage) der Teilfrage gar nicht geändert hat.

3. **Warten auf Room-Re-Emission vor dem Weiterschalten (`RoundEngine.kt`):**
   - Nach `session.answered(...)` wird `step` erhöht (`revealed = false`), aber `RoundCore.applyOptions` überführt bei normalen Runden (`maxItems == null`) bereits in dieser Runde beantwortete Teilfragen (`asked`) nicht lokal von `remaining` nach `doneToday`.
   - Solange der neue Room-Stand noch nicht emittiert ist, steht die gerade bewertete Karte weiterhin an `remaining[0]` und klappt kurz auf ihre Vorderseite zurück, bevor die nächste Karte erscheint.

## Was gebaut wird

- **Stabiler Room-Flow in `LearningPracticeScreen`:**
  - `session.round.asked` aus dem `remember(...)`-Key des Datenbank-Flows herausnehmen, sodass Room während der gesamten Runde nur inkrementell die geänderten Tabellen (`lern_teilfragen`, `lern_protokoll`) aktualisiert.
  - `LearningRoundData.forAsked(askedInRound)` verrechnet die in der Runde beantworteten Teilfragen und die Runden-Bilanz (`RoundBalance`) rein im Speicher; redundante Beobachtungen in `observeRound` entfallen.
- **Sofortiger, flackerfreier Übergang in `RoundCore`:**
  - `RoundCore.applyOptions` verschiebt Teilfragen aus `remaining`, deren Schlüssel bereits in `asked` liegt, lokal nach `doneToday` (sofern dort noch nicht vorhanden).
  - Dadurch erscheint direkt nach `session.answered(...)` die nächste Karte (ohne kurzes Zuklappen der alten Karte und ohne kurzes Aufblitzen von *„Für heute geschafft“*, wenn die letzte Karte mit *Nochmal* bewertet wird).
- **Schlanke Tagespensum- und Ziel-Prüfung in `Learning.answer(...)`:**
  - Ohne fachübergreifende Gesamtgrenze (`overall == null`) prüft `isSubjectWorkloadDone` nur die aktiven Teilfragen und heutigen Antworten des betroffenen Fachs (`activeSubquestionsOfSubject`, `reviewsOfSubjectSince`).
  - Mit aktivierter Gesamtgrenze lädt `allCardSubjectRefs()` nur die schlanke Projektion `(id, subject_id, archived)` statt der vollen `LearningCard`-Zeilen.
  - `watch.learningCards` läuft in `answer` und `undoAnswer` nur, wenn sich `plan.isSure` (Intervall ≥ 21 Tage) tatsächlich geändert hat.

## Akzeptanzkriterien

- [x] Am fachlichen Verhalten (Tagespensum, Thema/Prüfung/Schlagwort/Nicht gewusste üben, kleine Runde, Anspruch-Filter, *Nochmal* am Rundenende, 1-Schritt-Rückgängig, verknüpfte Routinen und Ziele) ändert sich nichts.
- [x] `LearningPracticeScreen` hält den `observeRound`-Flow über Kartenwechsel hinweg stabil und wendet `session.round.asked` im Speicher über `LearningRoundData.forAsked(...)` an.
- [x] `RoundCore.applyOptions` überführt bereits beantwortete Teilfragen (`asked`) sofort von `remaining` nach `doneToday`, auch bevor Room den neuen Stand emittiert (kein Zurückklappen der alten Karte, kein kurzes `null` bei *Nochmal* auf der letzten Karte).
- [x] `Learning.answer(...)` lädt keine Kartentexte/Notizen mehr für die Tagespensum-Prüfung und triggert `watch.learningCards` nur bei Wechsel von `isSure`.
- [x] Unit-Tests in `RoundEngineTest` und `LearningTest` sichern den sofortigen Übergang und `forAsked` ab.
