# 189 – Heute: großer Knopf für Morgen- und Abendeintrag

**Etappe:** 20 – Energie & schnelles Einsortieren  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §1 (Heute), §17 (Tracking)  
**GitHub-Issue:** #189  
**Blockiert durch:** –

## Was gebaut wird

Morgen- und Abendeintrag in Tracking (§17) sollen ohne Umweg über Sonstiges erreichbar sein, genau dann, wenn sie dran sind. Heute bekommt dafür einen **großen Knopf** ganz oben: morgens „Morgeneintrag“, abends „Abendeintrag“. Er öffnet den Eintrag direkt, wie eine Routine mit „Öffnet in Tracking“ (#169). Heute zeigt dabei weiter nichts aus Tracking.

## Akzeptanzkriterien

- [x] Heute zeigt **von 6:00 bis 9:59** den Knopf **„Morgeneintrag“** und **von 20:00 bis 23:59** den Knopf **„Abendeintrag“**, sonst keinen
- [x] Platz: ganz oben, direkt unter der Kopfzeile mit Datum und Stand, noch vor der Zeile für Gedanken; groß, über die ganze Breite, gefüllt
- [x] Tippen öffnet Tracking (nach dessen Sperre, §17) direkt im Morgen- bzw. Abendeintrag des Tages, wie „Öffnet in Tracking“ einer Routine (§2, #169); Zurück führt nach Heute
- [x] Wird der Eintrag über diesen Knopf gespeichert, verschwindet der Knopf bis zum nächsten Zeitfenster; ebenso, wenn er über eine Routine mit „Öffnet in Tracking“ aus Heute gespeichert wird. Heute merkt sich dafür nur, dass der Morgen- bzw. Abendeintrag des Tages über die App gespeichert wurde, nichts aus Tracking; das bleibt auf dem Gerät, nicht im Backup
- [x] Ein Eintrag, der direkt in Tracking (über Sonstiges) gemacht wird, ist Heute nicht bekannt: Der Knopf bleibt im Zeitfenster stehen
- [x] Auch am Schontag; nicht in „Gestern nachtragen“
- [x] Wechselt die Uhrzeit über eine Grenze, während Heute offen ist, erscheint oder verschwindet der Knopf ohne neues Öffnen
- [x] SPEC.md §1 und §17 nennen den Knopf

## Tests

- [x] Unit: Zeitfenster an ihren Grenzen (5:59, 6:00, 9:59, 10:00, 19:59, 20:00, 23:59, 0:00); gespeichert über den Knopf oder eine Routine verbirgt ihn bis zum nächsten Fenster
- [x] UI: Knopf morgens und abends mit seinem Text, sonst keiner; Tippen öffnet den Eintrag; nach dem Speichern weg

## Entscheidungen

Am 01.12.2026 von der Nutzerin für Etappe 20 gewünscht.

Abgestimmt am 01.12.2026:

- Zeitfenster 6–10 Uhr („Morgeneintrag“) und 20–24 Uhr („Abendeintrag“).
- Ganz oben unter der Kopfzeile.
- Nach dem Speichern über die App verschwindet der Knopf bis zum nächsten Zeitfenster; Heute liest dafür nichts aus Tracking.

Nicht einzeln bestätigt: Auch ein über eine Routine aus Heute gespeicherter Eintrag verbirgt den Knopf; der Knopf erscheint auch am Schontag.
