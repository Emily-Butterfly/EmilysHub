# 211 – Beide: Vertiefungs-Kartentypen (Erklärkarten, Fehler finden, Fallbeispiele) & Tageslimit für Anspruch = schwer

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #211  
**Blockiert durch:** #200, #202

## Was gebaut wird

Ergänzt Lernen und Sprachen um tiefgehendes Verständnis- und Anwendungstraining – Erklärkarten mit 3–5 Kernpunkten, Fehler-finden-Karten und mehrstufige Fallbeispiele – geschützt durch den Anspruch-Filter und ein eigenes Tageslimit für schwere Formen (am Schontag automatisch 0).

## Akzeptanzkriterien

- [ ] Erklärkarten („Erkläre in eigenen Worten, warum …“) und mehrstufige Fallbeispiele (Clinical Reasoning an ausgedachten Lehrfällen) bieten ein optionales Freitextfeld, dessen Eingabe nie gespeichert wird, sowie 3–5 abhakbare Kernpunkte für einen realistischen Bewertungsvorschlag bei manueller FSRS-Wahl.
- [ ] Fehler-finden-Karten lassen die fehlerhafte Stelle in einem Satz, einer medizinischen Aussage oder einer Medikationssituation antippen und verbessern.
- [ ] Vor jeder Runde steht der Filter „Nur leicht“ (nach Anspruch) bereit; zusätzlich gibt es je Bereich eine einstellbare Tagesgrenze für Anspruch = schwer (Standard 3, Bereich 0–20), die an einem Schontag automatisch 0 beträgt.
- [ ] Alle drei Kartentypen werden im Editor, im Lerndatei-Abgleich, in der Suche und im Backup unterstützt und durch Modul- und UI-Tests geprüft.
