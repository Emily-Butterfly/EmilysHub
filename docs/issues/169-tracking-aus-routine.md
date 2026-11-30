# 169 – Routinen: Tracking-Eintrag direkt aus der Routine öffnen

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §2 (Routinen), §3 (Erinnerungen), §17 (Tracking: Erinnern)  
**GitHub-Issue:** #169  
**Blockiert durch:** –

## Was gebaut wird

Tracking erinnert bewusst nicht; dafür legt man eine Routine an („Abendeintrag“). Von ihrer Erinnerung bis zum Eintrag sind es viele Schritte: Sonstiges, Tracking, entsperren, Abendeintrag. Die Routine bekommt einen direkten Weg dorthin. Tracking bleibt eine Insel: Die Routine erfährt keine Werte.

## Akzeptanzkriterien

- [ ] Routinen-Editor, unter „Mehr Optionen“: **„Öffnet in Tracking“**: nichts (Standard) · Morgeneintrag · Abendeintrag
- [ ] Gesetzt, öffnen den Eintrag des Tages (bis 04:00 der Vortag, wie in Tracking): das Antippen der Benachrichtigung, „Eintragen“ im Vollbild-Alarm und „Eintragen“ im Menü der Routine in Heute; immer erst nach App-Sperre und Tracking-Sperre
- [ ] Ist Tracking noch nicht eingerichtet, öffnet sich dessen Einrichtung
- [ ] Gespeichert, hakt der Eintrag die Fälligkeit der Routine ab, über die er geöffnet wurde, und führt zurück, woher man kam; abgebrochen bleibt sie offen
- [ ] Tracking speichert nichts über die Routine, die Routine nichts aus Tracking; über den Weg geht nur „gespeichert“
- [ ] Auf dem Sperrbildschirm steht weiter nur, was die Routine dort zeigen darf (§3); das Wort „Tracking“ nie
- [ ] Schema-Version eins hoch, Migration mit Test, im Backup (`docs/agents/schema-change.md`)
- [ ] SPEC.md §2 und §17 (Erinnern) nennen den Weg

## Tests

- [ ] Unit: Ziel je Einstellung, Vortag bis 04:00, gespeichert hakt ab, abgebrochen nicht
- [ ] UI: aus Heute „Eintragen“ → Tracking-Sperre → Abendeintrag → speichern → Routine erledigt; Editor-Option

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

- Abgestimmt am 30.11.2026: Speichern hakt die Routine ab, wenn der Eintrag über sie geöffnet wurde. Ein Eintrag, der auf anderem Weg entsteht, tut das nicht, damit Tracking nichts nach außen meldet.
