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

- [x] Menü des Reiters Karten: **„Abfrage: lesen / hören“**, Standard lesen; „hören“ nur angeboten, solange für die Sprache eine Stimme ohne Netz gewählt ist (#157)
- [x] Hören, Hinrichtung: Die Vorderseite wird beim Erscheinen vorgelesen und nicht gezeigt; „Nochmal hören“ und „Langsamer“ (eine feste Stufe, je Sprache einstellbar im Menü des Reiters Karten bei den anderen Einstellungen der Abfrage: 50–90 % in Zehnerschritten, Standard 70 %); „Aufdecken“ zeigt Vorderseite, Rückseite, Umschrift und Notiz; die vier Antworten wie sonst
- [x] Hören, Rückrichtung: gefragt wie sonst; aufgedeckt wird die Vorderseite vorgelesen
- [x] Mit „eintippen“ (#153) kombinierbar: getippt wird die Bedeutung
- [x] Die Vokalzeichen-Einstellung (#154) spielt beim Hören keine Rolle
- [x] Fällt die Stimme weg (deinstalliert), fragt die Abfrage wieder lesend und sagt es einmal
- [x] **Thai:** Der Name einer Sprache wird für Tastatur und Stimmen auch auf Englisch erkannt, sodass „Thai“ wie „Thailändisch“ gilt (bisher nur der deutsche Name)
- [x] Schema-Version eins hoch, Migration mit Test, im Backup (`docs/agents/schema-change.md`)
- [x] SPEC.md §15 nennt die Hör-Abfrage

## Tests

- [x] Unit: Angebot nur mit Stimme; Tempo für „Langsamer“ je Sprache in seinen Grenzen; Sprachname „Thai“, „Thailändisch“, „Arabisch“, „Arabic“; Rückfall ohne Stimme
- [x] UI: Hör-Abfrage mit einer Test-Stimme: Text verborgen, „Nochmal hören“, Aufdecken; Rückrichtung liest aufgedeckt vor
- [ ] Von Hand auf dem Handy: eine arabische und eine thailändische Stimme ohne Netz

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

- Abgestimmt am 30.11.2026: nur optional; muss mit Arabisch und Thai gehen.
- Abgestimmt am 30.11.2026: „Langsamer“ als feste Stufe statt eines Reglers in der Abfrage; die Stufe je Sprache in ihren Einstellungen änderbar.
- Bei der Umsetzung: Fällt die Stimme weg, stellt die Abfrage die Sprache auf „lesen“ zurück; so sagt sie es nur einmal, und das Menü zeigt danach „Abfrage: lesen“. Wird die Stimme in der Verwaltung auf „Keine“ gestellt, ebenso, ohne Hinweis. „Langsamer: 70 %“ steht im Menü neben „Abfrage: lesen / hören“, angeboten wie dieses.
