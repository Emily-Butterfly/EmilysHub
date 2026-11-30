# 174 – Vokabeltrainer: Vokalzeichen bei sicheren Karten weglassen

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §15 (Vokabeltrainer: Abfrage)  
**GitHub-Issue:** #174  
**Blockiert durch:** –

## Was gebaut wird

Bisher blendet #154 die Vokalzeichen für die ganze Sprache aus oder gar nicht. Wie ein Tutor, der bekannte Wörter unvokalisiert schreibt, lässt die App sie je Karte weg, sobald die Karte sitzt.

## Akzeptanzkriterien

- [ ] Die Einstellung je Sprache „Vokalzeichen in der Frage ausblenden“ (#154) wird eine Wahl: **nie** (Standard) · **bei sicheren Karten** · **immer**
- [ ] „Bei sicheren Karten“: Die Frage der Hinrichtung steht ohne Vokalzeichen, wenn diese Richtung sicher ist; sonst mit ihnen
- [ ] Aufgedeckt immer mit Vokalzeichen; die Rückrichtung ändert sich nicht (#154)
- [ ] Bisher eingeschaltet wird „immer“, ausgeschaltet „nie“
- [ ] Schema-Version eins hoch, Migration mit Test, im Backup (`docs/agents/schema-change.md`)
- [ ] SPEC.md §15 nennt die Wahl

## Tests

- [ ] Unit: je Wahl sichere und unsichere Karte, Grenze von 21 Tagen
- [ ] UI: Wahl im Menü; Frage einer sicheren Karte ohne, einer neuen mit Vokalzeichen

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.
