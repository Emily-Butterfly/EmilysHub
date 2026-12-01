# 186 – Eingang: erkannten Termin in einem Tippen als To-do anlegen

**Etappe:** 20 – Energie & schnelles Einsortieren  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §16 (Eingang)  
**GitHub-Issue:** #186  
**Blockiert durch:** –

## Was gebaut wird

Seit #171 erkennt die App beim Einsortieren als To-do Datum und Uhrzeit in der ersten Zeile; angelegt wird aber immer über den Editor. Steht der Termin schon im Gedanken, soll **ein Tippen** im Eingang reichen.

## Akzeptanzkriterien

- [ ] Erkennt die App in der ersten Zeile eines Eintrags Datum oder Uhrzeit wie beim Einsortieren als To-do (§16, #171), zeigt der Eintrag zusätzlich den Knopf **„To-do · Sa., 24. Okt., 15:00“** (wie „Erkannt: …“ im Editor)
- [ ] Ein Tippen legt das To-do sofort an, ohne Editor: Titel wie beim Einsortieren ohne das Erkannte, der Rest des Textes als Beschreibung, Fälligkeit und Uhrzeit wie erkannt, alles Übrige wie bei einem neuen To-do; der Eintrag verschwindet aus dem Eingang
- [ ] Danach eine Leiste mit „Rückgängig“: löscht das To-do und bringt den Eintrag zurück
- [ ] „To-do“ öffnet weiter den Editor wie bisher
- [ ] Ohne Erkanntes, bei Zweifel (nichts erkannt) oder wenn ohne das Erkannte kein Titel bliebe, kein zusätzlicher Knopf
- [ ] SPEC.md §16 nennt den Knopf

## Tests

- [ ] Unit: Titel ohne das Erkannte, Beschreibung, Fälligkeit; Rückgängig stellt den Eintrag wieder her; kein Knopf ohne Titel
- [ ] UI: Knopf nur bei Erkanntem; ein Tippen legt das To-do an; Rückgängig

## Entscheidungen

Vorgeschlagen am 01.12.2026 in der Durchsicht von Code und App; die Nutzerin hat die Idee gewählt und die offenen Einzelheiten am selben Tag abgestimmt.

- Abgestimmt am 01.12.2026: Ein Tippen legt das To-do sofort an, ohne Editor, mit „Rückgängig“; „To-do“ öffnet weiter den Editor.
