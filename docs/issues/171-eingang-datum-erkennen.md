# 171 – Eingang: Datum und Uhrzeit im Text erkennen

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §16 (Eingang), §5 (To-dos)  
**GitHub-Issue:** #171  
**Blockiert durch:** –

## Was gebaut wird

„Zahnarzt Do 15 Uhr“ landet im Eingang. Beim Einsortieren als To-do erkennt die App Datum und Uhrzeit und füllt sie im Editor vor; nichts muss nachgetippt werden.

## Akzeptanzkriterien

- [ ] Beim Einsortieren als **To-do** sucht die App in der ersten Zeile nach Datum und Uhrzeit
- [ ] Erkannt werden: heute, morgen, übermorgen; Wochentage ausgeschrieben und kurz („Donnerstag“, „Do“, „nächsten Montag“); „am 3.12.“, „3.12.2026“, „3. Dezember“; „in 3 Tagen“, „in 2 Wochen“; „nächste Woche“ (Montag) und „am Wochenende“ wie im Menü (§1); Uhrzeiten „um 15 Uhr“, „15:30“, „15.30 Uhr“ (nicht „halb 4“)
- [ ] Ein Wochentag ist der nächste solche Tag, heute ausgenommen; ein Datum ohne Jahr, das schon vorbei ist, liegt im nächsten Jahr
- [ ] Erkanntes wird Fälligkeit und Uhrzeit im Editor und fällt aus dem Titel; der Editor sagt, was erkannt wurde („Erkannt: Do., 3. Dez., 15:00“), alles bleibt änderbar; gespeichert wird erst mit „Speichern“
- [ ] Nicht Erkanntes bleibt wie bisher; bei Zweifel (zwei Daten) wird nichts erkannt
- [ ] Reine Logik ohne Android, in einem eigenen Modul
- [ ] SPEC.md §16 nennt es

## Tests

- [ ] Unit: jede Form oben, Groß- und Kleinschreibung, Monatswechsel, Jahreswechsel, Wochentag heute, zwei Daten, Uhrzeit ohne Datum (heute), nichts erkannt
- [ ] UI: Eingang → To-do mit vorbelegter Fälligkeit und gekürztem Titel

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die Einzelheiten sind nicht in einem Interview abgestimmt.

- Nicht einzeln bestätigt: nur beim Einsortieren als To-do, nicht als Routine; nur die erste Zeile.
- Nicht einzeln bestätigt: „halb 4“ und andere Umgangsformen der Uhrzeit nicht, weil sie mehrdeutig sind.
