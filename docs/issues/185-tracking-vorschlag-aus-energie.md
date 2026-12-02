# 185 – Tracking: schwere Einträge als Vorschlag einer Anstrengung

**Etappe:** 20 – Energie & schnelles Einsortieren  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §17 (Tracking: Anstrengungen)  
**GitHub-Issue:** #185  
**Blockiert durch:** [183 – Heute: Energie je Routine und To-do, mit Tagesbudget](183-energie-je-eintrag.md)

## Was gebaut wird

Wer an einem Tag Schweres erledigt hat, soll das in Tracking nicht noch einmal eintippen müssen. Erledigte Routinen und To-dos mit Energie „schwer“ (#183) werden in Tracking zu einem **Vorschlag einer Anstrengung**, wie die Vorschläge aus Schritten und Herzfrequenz (§17). Tracking bleibt sonst eine Insel.

## Akzeptanzkriterien

- [x] Wurden an einem Tag Routinen oder To-dos mit Energie „schwer“ erledigt, steht im Abendeintrag dieses Tages und auf der Startseite von Tracking ein Vorschlag „Erledigt, schwer: Wäsche, Einkaufen“ (bis drei Namen, sonst „und 2 weitere“)
- [x] Wie die anderen Vorschläge: bestätigt wird er eine Anstrengung, verworfen kommt er für den Tag nicht wieder; höchstens ein solcher Vorschlag je Tag
- [x] Beim Bestätigen wählt sie die Art (körperlich, kognitiv, emotional, sozial, Stehen/Wärme); die Stärke ist mit 2 vorbelegt und änderbar, die Dauer leer; die Herkunft heißt „aus Heute“
- [x] Ein Eintrag, der in „Gestern nachtragen“ abgehakt wird, zählt für seinen Tag; ein To-do, das nach Mitternacht vor 4:00 abgehakt wird, für den Vortag, wie der Tag in Tracking (§17; aus der Durchsicht vom 02.12.2026)
- [x] Gelesen wird nur bei entsperrtem Tracking; die Namen der Einträge kommen nicht in die Tracking-Datenbank, nur die bestätigte Anstrengung und die Entscheidung
- [x] Heute zeigt nichts aus Tracking
- [x] Ändert sich das Schema der Tracking-Datenbank: Version eins hoch, Migration mit Test (`docs/agents/schema-change.md`) – nicht nötig: Herkunft und Quelle sind Text, „today“ kommt als neuer Wert ohne Schemaänderung hinzu
- [x] SPEC.md §17 nennt die Quelle

## Tests

- [x] Unit: Vorschlag nur mit Erledigtem der Energie „schwer“; einmal je Tag; verworfen kommt er nicht wieder; nachgetragen zählt für den Vortag
- [x] UI: Vorschlag im Abendeintrag bestätigen, mit gewählter Art

## Entscheidungen

Vorgeschlagen am 01.12.2026 in der Durchsicht von Code und App; die Nutzerin hat die Idee gewählt und die offenen Einzelheiten am selben Tag abgestimmt.

- Abgestimmt am 01.12.2026: Erledigte Einträge der Energie „schwer“ erscheinen als Vorschlag einer Anstrengung; Tracking bleibt sonst getrennt.

Nicht einzeln bestätigt: die Art wird beim Bestätigen gewählt, die Stärke mit 2 vorbelegt; die Namen bleiben außerhalb der Tracking-Datenbank.
