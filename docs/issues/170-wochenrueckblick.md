# 170 – Heute: Wochenrückblick

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §1 (Heute), §8 (Statistik)  
**GitHub-Issue:** #170  
**Blockiert durch:** –

## Was gebaut wird

Am Ende der Woche ein ruhiger Blick zurück und nach vorn: was geschafft wurde und was nächste Woche kommt. Ohne Bewertung, eher „schau, was trotzdem ging“.

## Akzeptanzkriterien

- [ ] Von Sonntag 18:00 bis Montag Mitternacht steht in Heute eine Zeile **„Deine Woche“**; Antippen öffnet den Rückblick der Woche (Mo–So), die gerade endet bzw. endete
- [ ] Jederzeit in der Statistik unter „Wochenrückblick“, mit den Wochen davor zum Blättern
- [ ] **Diese Woche:** Routinen erledigt („34 von 40“), die längste laufende Serie, abgehakte To-dos (Zahl und bis zu fünf Titel), erreichte Ziele, Sprachen (Stunden Unterricht, Tage geübt, Karten neu sicher), Ausgaben im Haushaltsbuch
- [ ] **Nächste Woche:** fällige To-dos (Zahl und die ersten fünf), Abos mit letztem Kündigungstag in der Woche, Prüfungen in der Woche
- [ ] Schontage (falls gebaut) stehen neutral da („2 Schontage“)
- [ ] Nur Zahlen und Titel: keine Noten, kein Rot, kein Vergleich mit Vorwochen; was leer ist, fehlt statt „0“
- [ ] Nicht darin: Dokumentation, Tracking, Mein Warum
- [ ] Keine Benachrichtigung, keine Erinnerung
- [ ] SPEC.md §1 und §8 nennen den Rückblick

## Tests

- [ ] Unit: Woche Mo–So mit Wochenwechsel und Zeitumstellung, Zählung je Bereich, „Nächste Woche“, leere Bereiche
- [ ] UI: Zeile erscheint Sonntag 18:00 und verschwindet Dienstag; Rückblick öffnen; Blättern in der Statistik

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die Einzelheiten sind nicht in einem Interview abgestimmt.

- Nicht einzeln bestätigt: Sonntag 18:00 bis Montag als Zeitraum der Zeile in Heute.
- Nicht einzeln bestätigt: kein Vergleich mit Vorwochen, damit der Rückblick nicht zum Zeugnis wird.
