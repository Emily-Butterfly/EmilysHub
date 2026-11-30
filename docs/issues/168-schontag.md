# 168 – Heute: Schontag

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §1 (Heute), §2 (Routinen), §8 (Statistik), §15 (Vokabeltrainer)  
**GitHub-Issue:** #168  
**Blockiert durch:** –

## Was gebaut wird

An einem schlechten Tag (Crash, PEM, krank) nimmt ein Tippen den Druck aus dem Tag. Bisher gibt es nur „Heute nicht“ je Routine, und das zählt wie verpasst: Serien brechen, Erinnerungen laufen bis dahin weiter. Ein **Schontag** lässt alle Routinen ruhen, außer denen, die auch dann sein müssen (etwa Medikamente), und bricht keine Serie.

## Akzeptanzkriterien

- [x] In der Kopfzeile von Heute „Schontag“; einmal tippen, mit kurzer Bestätigung („Heute ist ein Schontag. Routinen ruhen, keine Serie bricht.“); bis Mitternacht zurückzunehmen
- [x] Auch für gestern zu setzen, in „Gestern nachtragen“ (§1), denn an einem Crash-Tag öffnet man die App oft gar nicht
- [x] Am Schontag ruhen alle Routinen ohne den Haken **„Auch am Schontag“**: ihre offenen Fälligkeiten des Tages gelten wie pausierte Tage (§2), ohne Erinnerung und Vollbild-Alarm, nicht verpasst; schon Erledigtes bleibt erledigt und zählt
- [x] Routinen-Editor, unter „Mehr Optionen“: „Auch am Schontag“, Standard aus
- [x] Ein Schontag zählt für keine Serie und bricht keine: nicht den Streak je Routine, nicht die Routinen-Ziele (§2), nicht den Gesamt-Streak (Flamme, §8); die Statistik zeigt ihn im Kalender als „Schontag“, die Heatmap lässt ihn neutral
- [x] Wird der Schontag für heute gesetzt und es gibt To-dos von heute (ohne überfällige), fragt ein Dialog nach ihnen, je eins zum Ankreuzen: die angekreuzten wandern auf morgen (die Uhrzeit bleibt), der Rest bleibt; danach „Rückgängig“ wie beim Verschieben (§1). Ohne To-dos von heute und für gestern kein Dialog
- [x] Vokabeln: Das Tagespensum nimmt am Schontag keine neuen Karten; Fälliges bleibt übbar, muss aber nicht; eine Routine „Erledigt durch Vokabeln“ ruht wie die anderen
- [x] Zurückgenommen kommen die Routinen wieder, deren Zeitfenster noch läuft, mit ihren Erinnerungen
- [x] Im Backup; Schema-Version eins hoch, Migration mit Test (`docs/agents/schema-change.md`)
- [x] SPEC.md §1, §2 und §8 nennen den Schontag; CONTEXT.md erklärt den Begriff

## Tests

- [x] Unit: Routine ruht, „Auch am Schontag“ nicht; Streak je Routine, Routinen-Ziel und Gesamt-Streak über einen Schontag; zurücknehmen mit laufendem und abgelaufenem Zeitfenster; gestern als Schontag; Tagespensum ohne neue Karten
- [x] UI: Schontag setzen und zurücknehmen in Heute; Haken im Routinen-Editor; Dialog mit den To-dos: angekreuzte auf morgen, der Rest bleibt

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

Abgestimmt am 30.11.2026:

- Ein Schontag gilt für den ganzen Tag, nicht ab einer Uhrzeit; Erledigtes davor zählt weiter.
- To-dos wandern nicht von selbst: Beim Setzen fragt ein Dialog mit Ankreuzen, welche auf morgen gehen; der Rest bleibt.
- Fällige Vokabeln bleiben im Pensum; nur neue Karten fallen weg.
- Nicht einzeln bestätigt: Im Dialog ist keins vorab angekreuzt.
