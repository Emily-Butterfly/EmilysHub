# 184 – Heute: Energie im Schontag-Dialog und im Wochenrückblick

**Etappe:** 20 – Energie & schnelles Einsortieren  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §1 (Heute), §8 (Wochenrückblick)  
**GitHub-Issue:** #184  
**Blockiert durch:** [183 – Heute: Energie je Routine und To-do, mit Tagesbudget](183-energie-je-eintrag.md)

## Was gebaut wird

Die Energie aus #183 hilft auch an den beiden Stellen, an denen der Tag oder die Woche überblickt wird: beim Setzen eines Schontags, um zu sehen, was am meisten Kraft kostet, und im Wochenrückblick als neutrale Zahl.

## Akzeptanzkriterien

- [x] **Schontag-Dialog** (§1): jedes To-do nennt seine Energie („Rezept abholen · mittel“); die mit Energie stehen zuerst, die schwersten oben, dann die ohne; weiterhin keins vorab angekreuzt
- [x] **Wochenrückblick** (§8), „Diese Woche“: „Energie erledigt: 34“, die Summe der Energie der in der Woche erledigten Routinen und abgehakten To-dos; neutral wie die übrigen Zahlen, ohne Vergleich mit dem Budget oder mit Vorwochen; ohne Energie in der Woche fehlt die Zeile
- [x] Eine erledigte Fälligkeit behält die Energie, mit der sie erledigt wurde; eine spätere Änderung an der Routine rechnet vergangene Wochen nicht neu (abgestimmt am 02.12.2026; Schema-Version 73, `docs/agents/schema-change.md`)
- [x] SPEC.md §1 und §8 nennen beides

## Tests

- [x] Unit: Reihenfolge im Schontag-Dialog; Summe im Wochenrückblick ohne Übersprungenes und Ruhendes, Woche ohne Energie; eine erledigte Fälligkeit behält ihre Energie, wenn sich die der Routine ändert; Migration 72 → 73 mit Test, Backup der Version 72
- [x] UI: Schontag-Dialog mit Energie; Wochenrückblick mit und ohne Zeile

## Entscheidungen

Vorgeschlagen am 01.12.2026 in der Durchsicht von Code und App; die Nutzerin hat die Idee gewählt und die offenen Einzelheiten am selben Tag abgestimmt.

- Abgestimmt am 01.12.2026: Energie wirkt im Schontag-Dialog und im Wochenrückblick.
- Abgestimmt am 02.12.2026: Jede erledigte Fälligkeit behält die Energie, mit der sie erledigt wurde; ändert sich die Energie einer Routine, bleiben vergangene Wochen, wie sie waren. Der Wochenrückblick zählt die Energie der Fälligkeiten, nicht die heutige der Routine. Dafür Schema-Version 73: Die Migration gibt den schon erledigten Fälligkeiten die Energie ihrer Routine zum Zeitpunkt des Updates; ein Backup einer Version davor ebenso.
