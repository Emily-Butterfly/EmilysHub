# 183 – Heute: Energie je Routine und To-do, mit Tagesbudget

**Etappe:** 20 – Energie & schnelles Einsortieren  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §1 (Heute), §2 (Routinen), §5 (To-dos), §8 (Übergreifend)  
**GitHub-Issue:** #183  
**Blockiert durch:** –

## Was gebaut wird

Beim Planen spielt Energie bisher keine Rolle; Tracking (§17) kennt Anstrengung und Pacing-Schwelle erst hinterher. Jede Routine und jedes To-do kann eine **Energie** haben: leicht, mittel oder schwer. Heute zählt sie zusammen und zeigt ruhig, wie viel der Tag verlangt, auf Wunsch neben einem eigenen Tagesbudget. Keine Wertung, keine Warnung.

## Akzeptanzkriterien

- [x] Routinen- und To-do-Editor, unter „Mehr Optionen“: **„Energie“** mit „keine · leicht · mittel · schwer“ (zählt 0 · 1 · 2 · 3), Standard keine; die Zeile von „Mehr Optionen“ nennt sie, wenn gesetzt
- [x] Heute: unter der Kopfzeile **„Energie heute: 7“**, die Summe aller Einträge des Tages, Offenes und Erledigtes, ohne Übersprungenes, Ruhendes (§1, Schontag) und Weggelassenes („Heute nicht“, abgestimmt am 02.12.2026), jeder Eintrag nur für seinen eigenen Tag; ohne einen Eintrag mit Energie fehlt die Zeile
- [x] **Tagesbudget** in den Einstellungen: „Energie-Budget pro Tag“, aus (Standard) oder 1–30; mit Budget heißt die Zeile „Energie heute: 7 von 10“. Darüber keine Warnfarbe, kein Hinweis, keine Benachrichtigung: die Zahl sagt es („12 von 10“)
- [x] Ein Eintrag mit Energie nennt sie in Heute in seiner kleinen Zeile über dem Namen („13:00 · mittel“)
- [x] „Gestern nachtragen“ zeigt die Zeile für den Vortag ebenso
- [x] Ein wiederkehrendes To-do gibt seine Energie an das nächste weiter
- [x] Die Listen der Tabs Routinen und To-dos bleiben, wie sie sind
- [x] Die Energie steht im Backup; das Budget bleibt auf dem Gerät wie die Einstellung zum Gesamt-Streak (§8)
- [x] Schema-Version eins hoch, Migration mit Test, Backup einer Version davor ohne Energie (`docs/agents/schema-change.md`)
- [x] SPEC.md §1, §2 und §5 nennen die Energie; CONTEXT.md erklärt den Begriff

## Tests

- [x] Unit: Summe mit Erledigtem, ohne Übersprungenes, Ruhendes und Weggelassenes, jeder Eintrag nur an seinem Tag; ohne Energie keine Angabe; wiederkehrendes To-do behält seine Energie; Backup einer Version davor
- [x] UI: Energie im Editor setzen; Zeile in Heute ohne und mit Budget; „12 von 10“ ohne Warnfarbe

## Entscheidungen

Vorgeschlagen am 01.12.2026 in der Durchsicht von Code und App; die Nutzerin hat die Idee gewählt und die offenen Einzelheiten am selben Tag abgestimmt.

Abgestimmt am 01.12.2026:

- Heute zeigt die Summe, mit einem eigenen Budget, das man festlegen kann.
- Gezählt wird alles von heute, Offenes und Erledigtes, ohne Übersprungenes und Ruhendes.
- Energie wirkt auch im Schontag-Dialog, im Wochenrückblick und als Vorschlag in Tracking (eigene Slices).

Abgestimmt am 02.12.2026: Eine mit „Heute nicht“ weggelassene Routine zählt nicht zur Energie des Tages; Verpasstes zählt weiter, Übersprungenes und Ruhendes bleiben draußen.

Aus der Durchsicht des Codes am 02.12.2026 (Fehler behoben, wie oben gemeint): Jeder Eintrag zählt nur für seinen eigenen Tag: ein To-do für seinen Fälligkeitstag (ein überfälliges nicht jeden Tag neu, nicht in „Energie gestern“ und „Energie heute“ zugleich), eine Routine für den Tag ihrer Fälligkeit.

Nicht einzeln bestätigt: die Stufen leicht, mittel, schwer (1–3); ohne Angabe zählt ein Eintrag nicht; das Budget ist standardmäßig aus, reicht von 1 bis 30 und steht in den Einstellungen.
