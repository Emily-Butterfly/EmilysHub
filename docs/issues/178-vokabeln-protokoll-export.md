# 178 – Vokabeltrainer: Protokoll der Antworten als Datei exportieren

**Etappe:** – (Einzelticket)  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §15 (Vokabeltrainer)  
**GitHub-Issue:** #178  
**Blockiert durch:** –

## Was gebaut wird

Seit #104 hält die App jede Antwort im Protokoll fest, zeigt es aber nirgends. Je Sprache lässt es sich jetzt als Datei speichern, in einem Format, das der Optimierer der Referenz von FSRS (`py-fsrs`) direkt liest. So lassen sich die Parameter später aus dem eigenen Lernen anpassen. In der Datei steht nur, was zu den Karten dieser einen Sprache gehört.

## Akzeptanzkriterien

- [x] Menü des Reiters Karten: **„Protokoll exportieren“**; vorher der Hinweis „Die Datei ist nicht verschlüsselt. Sie enthält nur die Antworten zu den Karten dieser Sprache, ohne die Texte der Karten.“, dann der Speicherdialog mit dem Vorschlag „Protokoll Arabisch 2026-11-30.json“
- [x] Hat die Sprache noch keine Antwort, sagt die App das statt zu speichern
- [x] Inhalt, JSON: `format` („py-fsrs ReviewLog“), `sprache` (Name), `exportiert` (Zeitpunkt), `zeitzone` des Handys und `abfragen`, je Antwort in der Reihenfolge ihrer Zeit: `card_id`, `rating` (1 Nochmal · 2 Schwer · 3 Gut · 4 Leicht), `review_datetime` (UTC, ISO 8601 mit `+00:00`), `review_duration` (`null`, die App misst keine Dauer), dazu `karte`, `rueckrichtung`, `faellig` und `im_tagespensum`
- [x] `card_id` steht für eine Richtung einer Karte, wie FSRS sie plant (#141): Karte × 2 für die Hinrichtung, Karte × 2 + 1 für die Rückrichtung
- [x] Nichts von außerhalb von Sprachen und nichts über andere Sprachen: keine Texte der Karten, keine Themen, Sessions, Lehrer, Prüfungen und nichts aus anderen Bereichen
- [x] Ein Fehler beim Schreiben wird gesagt; die Datei wird nicht behalten
- [x] SPEC.md §15 nennt den Export (bisher „Das Protokoll wird nirgends angezeigt“)

## Tests

- [x] Unit: Felder und Reihenfolge, `card_id` je Richtung, UTC mit `+00:00`, nur die Sprache, leeres Protokoll
- [x] UI: Menüpunkt, Hinweis, Speicherdialog mit Vorschlag, gespeicherte Datei

## Entscheidungen

Am 30.11.2026 von der Nutzerin gewünscht: das Protokoll als Datei, ohne Infos von außerhalb von Sprachen.

- Nicht einzeln bestätigt: JSON im Format von `ReviewLog.to_dict()` aus `py-fsrs` 6.3.4 (`card_id`, `rating`, `review_datetime` in UTC, `review_duration`), damit der Optimierer es ohne Umbau liest; zusätzliche Felder stören ihn nicht.
- Nicht einzeln bestätigt: ohne die Texte der Karten, weil der Optimierer sie nicht braucht.
- Der Optimierer von `py-fsrs` gibt unter 512 Antworten die Standardparameter zurück (`optimizer.py`, `mini_batch_size`); er rechnet Abstände in 24 Stunden, die App in Kalendertagen (`docs/research/spaced-repetition.md` §5).
