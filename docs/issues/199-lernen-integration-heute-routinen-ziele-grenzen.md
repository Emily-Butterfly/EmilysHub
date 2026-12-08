# 199 – Lernen: Einbindung in Heute, Routinen, Ziele, Wochenrückblick & eigene Pausen-Grenzen

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #199  
**Blockiert durch:** #198

## Was gebaut wird

Verbindet Lernen nahtlos mit dem restlichen Alltag in EmilysHub – genau so ruhig und wertungsfrei wie Sprachen, aber mit eigenen Grenzen nach einer Pause, damit ein Rückstand in medizinischen Fächern nie das Sprach-Pensum verdrängt.

## Akzeptanzkriterien

- [x] In der oberen Leiste von Heute erscheint links neben dem Sprach-Üben-Symbol ein eigenes kompaktes Lern-Symbol, sobald mindestens ein aktives Fach heute offene Teilfragen hat (bei einem Fach direkter Start, bei mehreren kleines Menü nach meistem Offenen sortiert; nicht in „Gestern“).
- [x] Routinen erhalten neben dem unveränderten „Erledigt durch Vokabeln“ (Sprachen) die Option „Erledigt durch Lernen“ für ein gewähltes Fach, die einmal am Tag automatisch erledigt, sobald dessen Tagespensum geschafft ist.
- [x] Ziele können optional eine Prüfung eines Fachs oder „N sichere Teilfragen“ eines Fachs als Fortschrittsbestandteil tragen (analog zu Sprachen).
- [x] Der Wochenrückblick zeigt neben der bestehenden Sprachen-Zeile eine eigene ruhige Zeile für Lernen (geübte Tage und neu sichere Teilfragen, ohne Wertung und ohne Rot; fehlt, wenn leer).
- [x] Lernen besitzt eigene Grenzen nach einer Pause (je Fach 20–500 und übergreifend für alle Fächer in Lernen 20–1 000 in Zehnerschritten, Standard ohne Grenze), vollständig getrennt von den Grenzen in Sprachen; Wartendes wird angezeigt („… warten“) und die übergreifende Grenze steht im Backup.
- [x] Modul- und UI-Tests decken Heute-Symbol, Routine-Erledigung, Ziele, Wochenrückblick und proportionale Rückstandsverteilung ab.
