# 176 – Mein Warum: ruhige Diashow (niedrige Priorität)

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §18 (Mein Warum: Board)  
**GitHub-Issue:** #176  
**Blockiert durch:** –

## Was gebaut wird

In einem schweren Moment nichts entscheiden müssen: Die Gründe laufen einer nach dem anderen bildschirmfüllend durch, langsam und ohne Knöpfe. **Niedrige Priorität.**

## Akzeptanzkriterien

- [x] Im Menü (⋮) der Ansicht „Diashow“, solange das Board einen Grund hat; beim Bearbeiten nicht
- [x] Ein Grund nach dem anderen, groß wie beim Öffnen eines Grundes (§18), in der eigenen Reihenfolge, endlos; alle 8 Sekunden weich zum nächsten
- [x] Antippen hält an und läuft weiter; Wischen blättert; Zurück beendet die Diashow
- [x] Keine Knöpfe sichtbar, außer kurz nach dem Antippen; der Bildschirm bleibt an, solange sie läuft
- [x] Ist auf dem Handy „Animationen entfernen“ eingeschaltet, wechselt sie ohne Übergang
- [x] Nichts hält fest, dass sie lief (§18)
- [x] SPEC.md §18 nennt die Diashow

## Tests

- [x] UI: starten, weiter nach der Zeit (Testuhr), anhalten, wischen, beenden; ohne Gründe kein Menüpunkt

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

- Abgestimmt am 30.11.2026: niedrige Priorität.
- Abgestimmt am 30.11.2026: 8 Sekunden je Grund, die eigene Reihenfolge statt zufällig.
