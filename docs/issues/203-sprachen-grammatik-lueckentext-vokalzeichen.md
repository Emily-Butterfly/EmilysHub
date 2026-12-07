# 203 – Sprachen: Grammatik-Lückentext (strenge Vokalzeichen & Endungs-Chips) & Zielsprache in der Hör-Abfrage

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #203  
**Blockiert durch:** #202

## Was gebaut wird

Macht arabische (und andere) Grammatik direkt im Reiter Karten von Sprachen sinnvoll übbar: Lückentexte werten auf Wunsch streng Vokalzeichen und Shadda mit, bieten daumenfreundliche Endungs-/Muster-Chips als Tastatur-Eingabehilfe (FSRS-wirksam), und die Hör-Abfrage kann gehörte Sätze optional in der Zielsprache eintippen lassen.

## Akzeptanzkriterien

- [ ] Im Reiter Karten von Sprachen lassen sich Lückentext-Karten (1..n Lücken, z. B. Kasusendungen/Iʿrāb oder Partikeln, mit Regelbegründung auf der Rückseite) anlegen, bearbeiten, über Lerndatei abgleichen und üben.
- [ ] Grammatik-Lücken bieten die Vergleichsoption „Vokalzeichen & Shadda zählen“ (Standard an bei Grammatik-Lücken), sodass fehlende oder falsche Harakāt/Shadda beim Prüfen klar als Fehler markiert werden; das bestehende Vokabel-Eintippen bleibt unverändert fehlertolerant.
- [ ] Für Kasus- und Muster-Lücken lassen sich feste Endungs- bzw. Muster-Chips (z. B. -u / -a / -i / -un / -an / -in) als Tastatur-Eingabehilfe konfigurieren; Antworten darüber zählen normal in FSRS.
- [ ] Die Hör-Abfrage erhält eine optionale Einstellung, statt der deutschen Bedeutung die gehörte Zielsprache einzutippen (inkl. Vokalzeichen-Option, ohne den vermiedenen Begriff „Diktat“).
- [ ] Reine JVM-Tests für strengen Vokalzeichen-/Shadda-Vergleich sowie UI-Tests für Lücken, Chips und Hör-Abfrage decken alle Fälle ab.
