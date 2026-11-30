# 175 – Vokabeltrainer: Hör-Abfrage (optional)

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §15 (Vokabeltrainer: Abfrage, Vorlesen)  
**GitHub-Issue:** #175  
**Blockiert durch:** –

## Was gebaut wird

Hörverstehen üben: In der Hör-Abfrage wird die Vorderseite nur vorgelesen und nicht gezeigt. Sie nutzt die Sprachausgabe des Handys (#157) und ist je Sprache optional. Sie muss mit **Arabisch und Thai** funktionieren.

## Akzeptanzkriterien

- [ ] Menü des Reiters Karten: **„Abfrage: lesen / hören“**, Standard lesen; „hören“ nur angeboten, solange für die Sprache eine Stimme ohne Netz gewählt ist (#157)
- [ ] Hören, Hinrichtung: Die Vorderseite wird beim Erscheinen vorgelesen und nicht gezeigt; „Nochmal hören“ und „Langsamer“ (eine feste Stufe, je Sprache einstellbar im Menü des Reiters Karten bei den anderen Einstellungen der Abfrage: 50–90 % in Zehnerschritten, Standard 70 %); „Aufdecken“ zeigt Vorderseite, Rückseite, Umschrift und Notiz; die vier Antworten wie sonst
- [ ] Hören, Rückrichtung: gefragt wie sonst; aufgedeckt wird die Vorderseite vorgelesen
- [ ] Mit „eintippen“ (#153) kombinierbar: getippt wird die Bedeutung
- [ ] Die Vokalzeichen-Einstellung (#154) spielt beim Hören keine Rolle
- [ ] Fällt die Stimme weg (deinstalliert), fragt die Abfrage wieder lesend und sagt es einmal
- [ ] **Thai:** Der Name einer Sprache wird für Tastatur und Stimmen auch auf Englisch erkannt, sodass „Thai“ wie „Thailändisch“ gilt (bisher nur der deutsche Name)
- [ ] Schema-Version eins hoch, Migration mit Test, im Backup (`docs/agents/schema-change.md`)
- [ ] SPEC.md §15 nennt die Hör-Abfrage

## Tests

- [ ] Unit: Angebot nur mit Stimme; Tempo für „Langsamer“ je Sprache in seinen Grenzen; Sprachname „Thai“, „Thailändisch“, „Arabisch“, „Arabic“; Rückfall ohne Stimme
- [ ] UI: Hör-Abfrage mit einer Test-Stimme: Text verborgen, „Nochmal hören“, Aufdecken; Rückrichtung liest aufgedeckt vor
- [ ] Von Hand auf dem Handy: eine arabische und eine thailändische Stimme ohne Netz

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

- Abgestimmt am 30.11.2026: nur optional; muss mit Arabisch und Thai gehen.
- Abgestimmt am 30.11.2026: „Langsamer“ als feste Stufe statt eines Reglers in der Abfrage; die Stufe je Sprache in ihren Einstellungen änderbar.
